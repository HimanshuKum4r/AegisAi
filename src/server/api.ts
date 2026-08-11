import express, { Request, Response, Router } from "express";
import bcrypt from "bcryptjs";
import jwt from "jsonwebtoken";
import crypto from "crypto";
import { GoogleGenAI } from "@google/genai";
import { loadDB, saveDB, User, UserRole, Department, Policy, TelemetryLog, BudgetAlert, PolicyType, PolicyAction } from "./db.js";
import { scanSecrets, scanPii } from "./scanners.js";
import { authenticateToken, requireRole, AuthenticatedRequest, generateAccessToken, generateRefreshToken } from "./auth.js";

const router = Router();

// Retrieve Gemini API Key from process environment
const getGeminiClient = () => {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey || apiKey === "MY_GEMINI_API_KEY") {
    return null;
  }
  return new GoogleGenAI({
    apiKey: apiKey,
    httpOptions: {
      headers: {
        "User-Agent": "aistudio-build"
      }
    }
  });
};

/* ==========================================================
   FEATURE 1: AUTHENTICATION
   ========================================================== */

router.post("/auth/register", (req: Request, res: Response) => {
  const { email, password, tenantName, domain } = req.body;

  if (!email || !password) {
    return res.status(400).json({ message: "Email and password are required" });
  }

  const db = loadDB();
  const existingUser = db.users.find(u => u.email.toLowerCase() === email.toLowerCase());
  if (existingUser) {
    return res.status(400).json({ message: "User with this email already exists" });
  }

  // Create new tenant if not existing, or append to default
  let tenantId = "tenant-acme";
  if (tenantName) {
    tenantId = `tenant-${Date.now()}`;
    db.tenants.push({
      id: tenantId,
      name: tenantName,
      domain: domain || "custom-domain.com",
      createdAt: new Date().toISOString()
    });
  }

  const salt = bcrypt.genSaltSync(10);
  const passwordHash = bcrypt.hashSync(password, salt);

  const newUser: User = {
    id: `usr-${Date.now()}`,
    email,
    passwordHash,
    role: UserRole.VIEWER,
    tenantId
  };

  db.users.push(newUser);
  saveDB(db);

  const accessToken = generateAccessToken(newUser);
  const refreshToken = generateRefreshToken(newUser);

  res.status(201).json({
    message: "Registration successful",
    accessToken,
    refreshToken,
    user: {
      id: newUser.id,
      email: newUser.email,
      role: newUser.role,
      tenantId: newUser.tenantId
    }
  });
});

router.post("/auth/login", (req: Request, res: Response) => {
  const { email, password } = req.body;

  if (!email || !password) {
    return res.status(400).json({ message: "Email and password are required" });
  }

  const db = loadDB();
  const user = db.users.find(u => u.email.toLowerCase() === email.toLowerCase());

  if (!user) {
    return res.status(401).json({ message: "Invalid email or password" });
  }

  const isValid = bcrypt.compareSync(password, user.passwordHash);

  if (!isValid) {
    return res.status(401).json({ message: "Invalid email or password" });
  }

  const accessToken = generateAccessToken(user);
  const refreshToken = generateRefreshToken(user);

  res.json({
    accessToken,
    refreshToken,
    user: {
      id: user.id,
      email: user.email,
      role: user.role,
      tenantId: user.tenantId
    }
  });
});

router.post("/auth/refresh", (req: Request, res: Response) => {
  const { refreshToken } = req.body;
  if (!refreshToken) {
    return res.status(400).json({ message: "Refresh token is required" });
  }

  try {
    const decoded = jwt.verify(refreshToken, process.env.JWT_REFRESH_SECRET!) as { userId: string };

    const db = loadDB();
    const user = db.users.find(u => u.id === decoded.userId);
    if (!user) {
      return res.status(401).json({ message: "User not found" });
    }

    const accessToken = generateAccessToken(user);
    res.json({ accessToken });
  } catch (err) {
    res.status(403).json({ message: "Invalid or expired refresh token" });
  }
});


/* ==========================================================
   FEATURE 3: DEPARTMENT MANAGEMENT
   ========================================================== */

router.get("/departments", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const list = db.departments.filter(d => d.tenantId === tenantId);
  res.json(list);
});

router.post("/departments", authenticateToken, requireRole([UserRole.ADMIN]), (req: AuthenticatedRequest, res: Response) => {
  const { name, budgetLimit } = req.body;
  if (!name || budgetLimit === undefined) {
    return res.status(400).json({ message: "Name and budgetLimit are required" });
  }

  const db = loadDB();
  const tenantId = req.user!.tenantId;

  const newDept: Department = {
    id: `dept-${Date.now()}`,
    name,
    budgetLimit: Number(budgetLimit),
    tenantId
  };

  db.departments.push(newDept);
  saveDB(db);
  res.status(201).json(newDept);
});

router.put("/departments/:id", authenticateToken, requireRole([UserRole.ADMIN, UserRole.FINANCE]), (req: AuthenticatedRequest, res: Response) => {
  const { name, budgetLimit } = req.body;
  const { id } = req.params;

  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const deptIndex = db.departments.findIndex(d => d.id === id && d.tenantId === tenantId);

  if (deptIndex === -1) {
    return res.status(404).json({ message: "Department not found" });
  }

  if (name !== undefined) db.departments[deptIndex].name = name;
  if (budgetLimit !== undefined) db.departments[deptIndex].budgetLimit = Number(budgetLimit);

  saveDB(db);
  res.json(db.departments[deptIndex]);
});

router.delete("/departments/:id", authenticateToken, requireRole([UserRole.ADMIN]), (req: AuthenticatedRequest, res: Response) => {
  const { id } = req.params;
  const db = loadDB();
  const tenantId = req.user!.tenantId;

  const initialCount = db.departments.length;
  db.departments = db.departments.filter(d => !(d.id === id && d.tenantId === tenantId));

  if (db.departments.length === initialCount) {
    return res.status(404).json({ message: "Department not found" });
  }

  saveDB(db);
  res.json({ message: "Department deleted successfully" });
});


/* ==========================================================
   FEATURE 4: GOVERNANCE POLICIES
   ========================================================== */

router.get("/policies", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const list = db.policies.filter(p => p.tenantId === tenantId);
  res.json(list);
});

router.post("/policies", authenticateToken, requireRole([UserRole.ADMIN, UserRole.SECURITY_AUDITOR]), (req: AuthenticatedRequest, res: Response) => {
  const { name, type, action, active, rules } = req.body;

  if (!name || !type || !action || active === undefined || !Array.isArray(rules)) {
    return res.status(400).json({ message: "name, type, action, active and rules are mandatory fields" });
  }

  const db = loadDB();
  const tenantId = req.user!.tenantId;

  const newPolicy: Policy = {
    id: `pol-${Date.now()}`,
    name,
    type,
    action,
    active: Boolean(active),
    rules,
    tenantId
  };

  db.policies.push(newPolicy);
  saveDB(db);
  res.status(201).json(newPolicy);
});

router.put("/policies/:id", authenticateToken, requireRole([UserRole.ADMIN, UserRole.SECURITY_AUDITOR]), (req: AuthenticatedRequest, res: Response) => {
  const { id } = req.params;
  const { name, action, active, rules } = req.body;

  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const polIndex = db.policies.findIndex(p => p.id === id && p.tenantId === tenantId);

  if (polIndex === -1) {
    return res.status(404).json({ message: "Policy not found" });
  }

  if (name !== undefined) db.policies[polIndex].name = name;
  if (action !== undefined) db.policies[polIndex].action = action;
  if (active !== undefined) db.policies[polIndex].active = Boolean(active);
  if (rules !== undefined) db.policies[polIndex].rules = rules;

  saveDB(db);
  res.json(db.policies[polIndex]);
});

router.delete("/policies/:id", authenticateToken, requireRole([UserRole.ADMIN, UserRole.SECURITY_AUDITOR]), (req: AuthenticatedRequest, res: Response) => {
  const { id } = req.params;
  const db = loadDB();
  const tenantId = req.user!.tenantId;

  const initialCount = db.policies.length;
  db.policies = db.policies.filter(p => !(p.id === id && p.tenantId === tenantId));

  if (db.policies.length === initialCount) {
    return res.status(404).json({ message: "Policy not found" });
  }

  saveDB(db);
  res.json({ message: "Policy deleted successfully" });
});


/* ==========================================================
   FEATURE 5, 6, 7, 8, 10: AI GATEWAY PROXY, BUDGET CHECKS
   ========================================================== */

router.post("/gateway/chat", authenticateToken, async (req: AuthenticatedRequest, res: Response) => {
  const { provider, model, prompt, departmentId } = req.body;
  const authUser = req.user!; // Identified via JWT token

  if (!provider || !model || !prompt || !departmentId) {
    return res.status(400).json({ message: "Missing required fields: provider, model, prompt, and departmentId are required." });
  }

  const startTime = Date.now();
  const db = loadDB();

  // Find department & check budgets
  const dept = db.departments.find(d => d.id === departmentId && d.tenantId === authUser.tenantId);
  if (!dept) {
    return res.status(400).json({ message: "Department not found." });
  }

  // Calculate current department spend
  const logsForDept = db.telemetryLogs.filter(log => log.departmentId === departmentId);
  const totalSpend = logsForDept.reduce((acc, log) => acc + log.costUsd, 0);

  // FEATURE 10: Budget checks
  // If spend is already >= 100% of budget limit, Block further requests
  if (totalSpend >= dept.budgetLimit) {
    // Generate alert if not already logged for 100%
    const threshold100Exists = db.budgetAlerts.find(a => a.departmentId === departmentId && a.threshold === 100);
    if (!threshold100Exists) {
      db.budgetAlerts.unshift({
        id: `al-${Date.now()}`,
        departmentId: dept.id,
        departmentName: dept.name,
        threshold: 100,
        message: `CRITICAL ALERT: Department ${dept.name} budget fully exceeded ($${totalSpend.toFixed(2)} / $${dept.budgetLimit}). AI gateway services are blocked.`,
        createdAt: new Date().toISOString(),
        tenantId: authUser.tenantId,
        currentSpend: totalSpend,
        budgetLimit: dept.budgetLimit
      });
      saveDB(db);
    }

    // Still record a blocked telemetry log for visibility
    const blockedLog: TelemetryLog = {
      id: `tel-${Date.now()}`,
      tenantId: authUser.tenantId,
      userId: authUser.userId,
      userEmail: authUser.email,
      departmentId: dept.id,
      departmentName: dept.name,
      provider,
      model,
      promptText: prompt,
      responseText: "BLOCK: Request denied. Department budget limit reached.",
      promptTokens: 0,
      completionTokens: 0,
      totalTokens: 0,
      costUsd: 0,
      latencyMs: 5,
      hasPii: false,
      hasSecrets: false,
      actionTaken: PolicyAction.BLOCK,
      issuesTriggered: ["BUDGET_LIMIT_EXCEEDED"],
      timestamp: new Date().toISOString()
    };
    db.telemetryLogs.unshift(blockedLog);
    saveDB(db);

    return res.status(403).json({
      error: {
        message: `Request blocked: Department ${dept.name} has exhausted its budget limit ($${dept.budgetLimit}).`,
        code: "BUDGET_EXCEEDED",
        type: "governance_policy_violation"
      }
    });
  }

  // Retrieve policies for scanning
  const activePolicies = db.policies.filter(p => p.active && p.tenantId === authUser.tenantId);

  // Scan for secrets
  const secretIssues = scanSecrets(prompt);
  const hasSecrets = secretIssues.length > 0;

  // Scan PII
  const { issues: piiIssues, maskedText } = scanPii(prompt);
  const hasPii = piiIssues.length > 0;

  const issuesTriggered: string[] = [];
  let finalPrompt = prompt;
  let actionTaken: PolicyAction = PolicyAction.ALLOW;

  // Process Secret Policies
  const secretPol = activePolicies.find(p => p.type === PolicyType.SECRET_SCAN);
  if (hasSecrets && secretPol) {
    secretIssues.forEach(s => issuesTriggered.push(`SECRET:${s.type}`));
    if (secretPol.action === PolicyAction.BLOCK) {
      actionTaken = PolicyAction.BLOCK;
    } else if (secretPol.action === PolicyAction.MASK) {
      // Secret is sensitive, redacting is standard behaviour
      actionTaken = PolicyAction.MASK;
      secretIssues.forEach(s => {
        finalPrompt = finalPrompt.replace(s.matchedValue, `[REDACTED_SECRET_${s.type.toUpperCase().replace(/\s+/g, '_')}]`);
      });
    }
  }

  // Process PII Policies
  const piiPol = activePolicies.find(p => p.type === PolicyType.PII_SCAN);
  if (hasPii && piiPol && actionTaken !== PolicyAction.BLOCK) {
    piiIssues.forEach(pii => {
      // Check if this particular PII rule is configured
      if (piiPol.rules.some(r => r.toLowerCase() === pii.type.toLowerCase() || pii.type.toLowerCase().includes(r.toLowerCase()))) {
        issuesTriggered.push(`PII:${pii.type}`);
        if (piiPol.action === PolicyAction.BLOCK) {
          actionTaken = PolicyAction.BLOCK;
        } else if (piiPol.action === PolicyAction.MASK) {
          actionTaken = PolicyAction.MASK;
          finalPrompt = maskedText; // Use the regex-masked text
        }
      }
    });
  }

  // Process Model Blocklist Policies
  const modelPol = activePolicies.find(p => p.type === PolicyType.MODEL_BLOCKLIST);
  if (modelPol) {
    const isModelBlocked = modelPol.rules.some(rule => model.toLowerCase().includes(rule.toLowerCase()));
    if (isModelBlocked) {
      actionTaken = PolicyAction.BLOCK;
      issuesTriggered.push(`BLOCKLIST_MODEL:${model}`);
    }
  }

  // Re-verify if action is BLOCK
  if (actionTaken === PolicyAction.BLOCK) {
    const deniedLog: TelemetryLog = {
      id: `tel-${Date.now()}`,
      tenantId: authUser.tenantId,
      userId: authUser.userId,
      userEmail: authUser.email,
      departmentId: dept.id,
      departmentName: dept.name,
      provider,
      model,
      promptText: prompt,
      responseText: "BLOCK: Request blocked by security governance policies.",
      promptTokens: 0,
      completionTokens: 0,
      totalTokens: 0,
      costUsd: 0,
      latencyMs: Date.now() - startTime,
      hasPii,
      hasSecrets,
      actionTaken: PolicyAction.BLOCK,
      issuesTriggered,
      timestamp: new Date().toISOString()
    };
    db.telemetryLogs.unshift(deniedLog);
    saveDB(db);

    return res.status(403).json({
      error: {
        message: "Policy Violation: Security scanned content triggered a blockade block rule.",
        code: "GOVERNANCE_BLOCK",
        issues: issuesTriggered,
        type: "governance_policy_violation"
      }
    });
  }

  // IF ALLOWED OR MASKED -> Forward to LLM
  let responseText = "";
  let promptTokens = 0;
  let completionTokens = 0;

  const geminiAI = getGeminiClient();
  if (geminiAI) {
    try {
      // real LLM execution via Gemini
      const geminiRes = await geminiAI.models.generateContent({
        model: "gemini-1.5-flash",
        contents: finalPrompt,
        config: {
          systemInstruction: "You are an AI proxy responding to a user prompt. Be helpful and direct."
        }
      });
      responseText = geminiRes.text || "No text parsed from proxy.";
      promptTokens = Math.ceil(finalPrompt.length / 4);
      completionTokens = Math.ceil(responseText.length / 4);
    } catch (e: any) {
      console.error("Gemini live execution error, using fallback stream simulation", e);
      // Fallback response simulation
      responseText = `[AegisAI Proxy Fallback] Heard your prompt: "${finalPrompt}". The live Gemini provider returned an connection update, so Aegis security engine simulated this sandbox response for you safely.`;
      promptTokens = Math.ceil(finalPrompt.length / 4);
      completionTokens = responseText.length / 4;
    }
  } else {
    // high quality simulated helper agent when NO API key is supplied
    const fallbackAnswers: Record<string, string> = {
      hello: "Hello there! I am the chat assistant proxying through AegisAI. How can I protect and enhance your LLM integrations today?",
      code: "Certainly! To secure your keys, you should never paste raw sk_live Stripe keys into your code prompts. Instead use vault managers.",
      budget: "AegisAI supports budget policies starting at 80% with warnings, capping strictly at 100% spend blocks per department.",
      secret: "I can safely redact your secrets. For example, AWS and Stripe keys will trigger a block or mask depending on your policies."
    };

    const promptWord = finalPrompt.toLowerCase();
    let foundAnswer = "";
    for (const key of Object.keys(fallbackAnswers)) {
      if (promptWord.includes(key)) {
        foundAnswer = fallbackAnswers[key];
        break;
      }
    }

    responseText = foundAnswer || `AegisAI Gateway Sandbox:\n\nSuccessfully scanned and approved your message. Your prompt contains no critical leaks. Your final prompt presented to LLM was:\n"${finalPrompt}"\n\nConfigure your own GEMINI_API_KEY inside the secrets menu to stream raw custom model answers in real-time.`;
    promptTokens = Math.ceil(finalPrompt.length / 4);
    completionTokens = Math.ceil(responseText.length / 4);
  }

  const duration = Date.now() - startTime;
  const total = promptTokens + completionTokens;

  // Cost calculations: standard OpenAI gpt-4o approx values
  const ratePrompt = model.includes("gpt-4o") ? 0.000005 : 0.0000015;
  const rateCompletion = model.includes("gpt-4o") ? 0.000015 : 0.000002;
  const promptCost = promptTokens * ratePrompt;
  const completionCost = completionTokens * rateCompletion;
  const cost = parseFloat((promptCost + completionCost).toFixed(5));

  // Save Telemetry
  const newLog: TelemetryLog = {
    id: `tel-${Date.now()}`,
    tenantId: authUser.tenantId,
    userId: authUser.userId,
    userEmail: authUser.email,
    departmentId: dept.id,
    departmentName: dept.name,
    provider,
    model,
    promptText: prompt,
    responseText,
    promptTokens,
    completionTokens,
    totalTokens: total,
    costUsd: cost,
    latencyMs: duration,
    hasPii,
    hasSecrets,
    actionTaken,
    issuesTriggered,
    timestamp: new Date().toISOString()
  };

  db.telemetryLogs.unshift(newLog);

  // Check 80% warning alerts
  const updatedLogsForDept = db.telemetryLogs.filter(log => log.departmentId === departmentId);
  const updatedSpend = updatedLogsForDept.reduce((acc, log) => acc + log.costUsd, 0);

  if (updatedSpend >= dept.budgetLimit * 0.8 && updatedSpend < dept.budgetLimit) {
    const warningExists = db.budgetAlerts.find(a => a.departmentId === departmentId && a.threshold === 80);
    if (!warningExists) {
      db.budgetAlerts.unshift({
        id: `al-${Date.now()}`,
        departmentId: dept.id,
        departmentName: dept.name,
        threshold: 80,
        message: `Warning: Department ${dept.name} has hit 80% usage threshold. Current spend: $${updatedSpend.toFixed(2)} / Limit: $${dept.budgetLimit}.`,
        createdAt: new Date().toISOString(),
        tenantId: authUser.tenantId,
        currentSpend: updatedSpend,
        budgetLimit: dept.budgetLimit
      });
    }
  }
  // Check 100% threshold
  if (updatedSpend >= dept.budgetLimit) {
    const criticalExists = db.budgetAlerts.find(a => a.departmentId === departmentId && a.threshold === 100);
    if (!criticalExists) {
      db.budgetAlerts.unshift({
        id: `al-${Date.now()}`,
        departmentId: dept.id,
        departmentName: dept.name,
        threshold: 100,
        message: `CRITICAL EXCEEDED: Department ${dept.name} budget hit 100%. Spend is index-blocked at $${updatedSpend.toFixed(2)} / Budget: $${dept.budgetLimit}.`,
        createdAt: new Date().toISOString(),
        tenantId: authUser.tenantId,
        currentSpend: updatedSpend,
        budgetLimit: dept.budgetLimit
      });
    }
  }

  saveDB(db);

  // OpenAI compatible chat completion format response
  res.json({
    id: `chatcmpl-${newLog.id}`,
    object: "chat.completion",
    created: Math.floor(startTime / 1000),
    model,
    choices: [
      {
        index: 0,
        message: {
          role: "assistant",
          content: responseText
        },
        finish_reason: "stop"
      }
    ],
    usage: {
      prompt_tokens: promptTokens,
      completion_tokens: completionTokens,
      total_tokens: total
    },
    aegis_metadata: {
      hasSecrets,
      hasPii,
      actionTaken,
      costUsd: cost,
      latencyMs: duration,
      issuesTriggered
    }
  });
});


/* ==========================================================
   FEATURE 9: ANALYTICS ENDPOINTS
   ========================================================== */

router.get("/analytics/overview", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;

  const logs = db.telemetryLogs.filter(log => log.tenantId === tenantId);

  const totalSpend = logs.reduce((acc, log) => acc + log.costUsd, 0);
  const activeUsers = new Set(logs.map(log => log.userId)).size;
  const blockedRequests = logs.filter(log => log.actionTaken === PolicyAction.BLOCK).length;
  // Count distinct PII incidents detected
  const piiEvents = logs.filter(log => log.hasPii).length;

  // Daily spend trend data grouping
  const dailySpendMap: Record<string, number> = {};
  
  // Initialize last 7 days to guarantee charts look gorgeous even with sparse logs
  for (let d = 6; d >= 0; d--) {
    const dateObj = new Date();
    dateObj.setDate(dateObj.getDate() - d);
    const dayKey = dateObj.toISOString().split("T")[0];
    dailySpendMap[dayKey] = 0;
  }

  logs.forEach(log => {
    const dateStr = log.timestamp.split("T")[0];
    if (dailySpendMap[dateStr] !== undefined) {
      dailySpendMap[dateStr] += log.costUsd;
    } else {
      dailySpendMap[dateStr] = log.costUsd;
    }
  });

  const spendTrend = Object.keys(dailySpendMap).sort().map(key => ({
    date: key,
    spend: parseFloat(dailySpendMap[key].toFixed(4))
  }));

  res.json({
    totalSpend: parseFloat(totalSpend.toFixed(2)),
    activeUsers,
    blockedRequests,
    piiEvents,
    spendTrend
  });
});

router.get("/analytics/spend-by-model", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const logs = db.telemetryLogs.filter(log => log.tenantId === tenantId);

  const stats: Record<string, { model: string; spend: number; requests: number }> = {};
  logs.forEach(log => {
    if (!stats[log.model]) {
      stats[log.model] = { model: log.model, spend: 0, requests: 0 };
    }
    stats[log.model].spend += log.costUsd;
    stats[log.model].requests += 1;
  });

  const result = Object.values(stats).map(s => ({
    ...s,
    spend: parseFloat(s.spend.toFixed(4))
  })).sort((a, b) => b.spend - a.spend);

  res.json(result);
});

router.get("/analytics/spend-by-department", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const logs = db.telemetryLogs.filter(log => log.tenantId === tenantId);

  const stats: Record<string, { departmentId: string; departmentName: string; spend: number }> = {};
  logs.forEach(log => {
    if (!stats[log.departmentId]) {
      stats[log.departmentId] = { departmentId: log.departmentId, departmentName: log.departmentName, spend: 0 };
    }
    stats[log.departmentId].spend += log.costUsd;
  });

  const result = Object.values(stats).map(s => ({
    ...s,
    spend: parseFloat(s.spend.toFixed(4))
  })).sort((a, b) => b.spend - a.spend);

  res.json(result);
});

router.get("/analytics/spend-by-user", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  const logs = db.telemetryLogs.filter(log => log.tenantId === tenantId);

  const stats: Record<string, { userId: string; userEmail: string; spend: number }> = {};
  logs.forEach(log => {
    if (!stats[log.userId]) {
      stats[log.userId] = { userId: log.userId, userEmail: log.userEmail, spend: 0 };
    }
    stats[log.userId].spend += log.costUsd;
  });

  const result = Object.values(stats).map(s => ({
    ...s,
    spend: parseFloat(s.spend.toFixed(4))
  })).sort((a, b) => b.spend - a.spend);

  res.json(result);
});

/* ==========================================================
   FEATURE 10: ALERTS LOGS
   ========================================================== */

router.get("/alerts", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  res.json(db.budgetAlerts.filter(a => a.tenantId === tenantId));
});

router.get("/telemetry", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  res.json(db.telemetryLogs.filter(t => t.tenantId === tenantId));
});


/* ==========================================================
   FEATURE: USERS MANAGEMENT
   ========================================================== */

router.get("/users", authenticateToken, requireRole([UserRole.ADMIN, UserRole.SECURITY_AUDITOR]), (req: AuthenticatedRequest, res: Response) => {
  const db = loadDB();
  const tenantId = req.user!.tenantId;
  // Return users without their password hashes
  const users = db.users
    .filter(u => u.tenantId === tenantId)
    .map(u => ({
      id: u.id,
      email: u.email,
      role: u.role,
      tenantId: u.tenantId,
    }));
  res.json(users);
});


/* ==========================================================
   FEATURE: API KEY MANAGEMENT
   ========================================================== */

interface ApiKey {
  id: string;
  name: string;
  keyPrefix: string;
  keyHash: string;  // bcrypt hash of the raw key
  rateLimitRpm: number;
  createdAt: string;
  tenantId: string;
  userId: string;
}

// Simple in-memory store for API keys (extend DB if needed)
let apiKeyStore: ApiKey[] = [];

router.get("/api-keys", authenticateToken, (req: AuthenticatedRequest, res: Response) => {
  const tenantId = req.user!.tenantId;
  const keys = apiKeyStore
    .filter(k => k.tenantId === tenantId)
    .map(({ keyHash, ...rest }) => rest);  // Never expose hash
  res.json(keys);
});

router.post("/api-keys", authenticateToken, requireRole([UserRole.ADMIN]), (req: AuthenticatedRequest, res: Response) => {
  const { name, rateLimitRpm } = req.body;
  if (!name) {
    return res.status(400).json({ message: "Name is required" });
  }

  const authUser = req.user!;
  // Generate a cryptographically secure random key
  const rawKey = `aegis_${crypto.randomBytes(32).toString("hex")}`;
  const keyPrefix = rawKey.substring(6, 14);  // Show a safe prefix
  const keyHash = bcrypt.hashSync(rawKey, 10);

  const newKey: ApiKey = {
    id: `key-${Date.now()}`,
    name,
    keyPrefix,
    keyHash,
    rateLimitRpm: rateLimitRpm || 60,
    createdAt: new Date().toISOString(),
    tenantId: authUser.tenantId,
    userId: authUser.userId,
  };

  apiKeyStore.push(newKey);

  // Return the key without hash, plus the raw key once
  const { keyHash: _, ...safeKey } = newKey;
  res.status(201).json({ apiKey: safeKey, rawKey });
});

router.delete("/api-keys/:id", authenticateToken, requireRole([UserRole.ADMIN]), (req: AuthenticatedRequest, res: Response) => {
  const { id } = req.params;
  const tenantId = req.user!.tenantId;
  const initialCount = apiKeyStore.length;
  apiKeyStore = apiKeyStore.filter(k => !(k.id === id && k.tenantId === tenantId));

  if (apiKeyStore.length === initialCount) {
    return res.status(404).json({ message: "API key not found" });
  }

  res.json({ message: "API key revoked successfully" });
});

export default router;

