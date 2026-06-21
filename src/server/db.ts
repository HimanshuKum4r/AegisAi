import fs from "fs";
import path from "path";

export interface Tenant {
  id: string;
  name: string;
  domain: string;
  createdAt: string;
}

export enum UserRole {
  ADMIN = "ADMIN",
  SECURITY_AUDITOR = "SECURITY_AUDITOR",
  FINANCE = "FINANCE",
  VIEWER = "VIEWER"
}

export interface User {
  id: string;
  email: string;
  passwordHash: string; // BCrypt hash
  role: UserRole;
  tenantId: string;
}

export interface Department {
  id: string;
  name: string;
  budgetLimit: number;
  tenantId: string;
}

export enum PolicyType {
  SECRET_SCAN = "SECRET_SCAN",
  PII_SCAN = "PII_SCAN",
  MODEL_BLOCKLIST = "MODEL_BLOCKLIST"
}

export enum PolicyAction {
  ALLOW = "ALLOW",
  MASK = "MASK",
  BLOCK = "BLOCK"
}

export interface Policy {
  id: string;
  name: string;
  type: PolicyType;
  action: PolicyAction;
  active: boolean;
  rules: string[]; // e.g., secret names, PII types, or blocked models list
  tenantId: string;
}

export interface TelemetryLog {
  id: string;
  tenantId: string;
  userId: string;
  userEmail: string; // convenient
  departmentId: string;
  departmentName: string; // convenient
  provider: string;
  model: string;
  promptText: string;
  responseText: string;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  costUsd: number;
  latencyMs: number;
  hasPii: boolean;
  hasSecrets: boolean;
  actionTaken: PolicyAction;
  issuesTriggered: string[]; // item types found e.g., ["aws-key", "email-pii"]
  timestamp: string;
}

export interface BudgetAlert {
  id: string;
  departmentId: string;
  departmentName: string;
  threshold: number; // e.0., 80 or 100
  message: string;
  createdAt: string;
  tenantId: string;
  currentSpend: number;
  budgetLimit: number;
}

const DB_FILE = path.join(process.cwd(), "data", "db.json");

export interface DatabaseState {
  tenants: Tenant[];
  users: User[];
  departments: Department[];
  policies: Policy[];
  telemetryLogs: TelemetryLog[];
  budgetAlerts: BudgetAlert[];
}

// Ensure database directory exists
function ensureDir() {
  const dir = path.dirname(DB_FILE);
  if (!fs.existsSync(dir)) {
    fs.mkdirSync(dir, { recursive: true });
  }
}

// Initial default state
export function getInitialState(): DatabaseState {
  const tenantId = "tenant-acme";
  const nowStr = new Date().toISOString();

  // Mock telemetry data spanning the last 7 days
  const baseTime = new Date();
  const telemetryLogs: TelemetryLog[] = [];

  const providers = ["openai", "gemini", "anthropic"];
  const models = [
    { name: "gpt-4o", provider: "openai" },
    { name: "gpt-3.5-turbo", provider: "openai" },
    { name: "gemini-3.5-flash", provider: "gemini" },
    { name: "claude-3-sonnet", provider: "anthropic" }
  ];

  const depts = [
    { id: "dept-eng", name: "Engineering", budget: 1500 },
    { id: "dept-mktg", name: "Marketing", budget: 500 },
    { id: "dept-prod", name: "Product Development", budget: 1000 }
  ];

  const userEmails = ["eng-lead@acme.com", "mktg-lead@acme.com", "prod-lead@acme.com"];
  const userIds = ["user-eng", "user-mktg", "user-prod"];

  // Generate 45 realistic historical telemetry records
  for (let i = 0; i < 45; i++) {
    const d = new Date();
    d.setDate(baseTime.getDate() - Math.floor(i / 6));
    d.setHours(d.getHours() - (i % 6) * 3);

    const deptIndex = i % depts.length;
    const modelObj = models[i % models.length];
    const devEmail = userEmails[deptIndex];
    const devId = userIds[deptIndex];

    const pTokens = Math.floor(100 + Math.random() * 500);
    const cTokens = Math.floor(50 + Math.random() * 300);
    const total = pTokens + cTokens;
    // rough costs
    const rate = modelObj.name.includes("gpt-4o") ? 0.00001 : 0.0000015;
    const cost = parseFloat((total * rate).toFixed(5));

    telemetryLogs.push({
      id: `tel-${1000 + i}`,
      tenantId,
      userId: devId,
      userEmail: devEmail,
      departmentId: depts[deptIndex].id,
      departmentName: depts[deptIndex].name,
      provider: modelObj.provider,
      model: modelObj.name,
      promptText: "Standard application prompt query.",
      responseText: "Sure! Let me address your technical requirements...",
      promptTokens: pTokens,
      completionTokens: cTokens,
      totalTokens: total,
      costUsd: cost,
      latencyMs: Math.floor(180 + Math.random() * 350),
      hasPii: i % 11 === 0,
      hasSecrets: i % 15 === 0,
      actionTaken: i % 11 === 0 ? PolicyAction.MASK : i % 15 === 0 ? PolicyAction.BLOCK : PolicyAction.ALLOW,
      issuesTriggered: i % 11 === 0 ? ["email-pii"] : i % 15 === 0 ? ["aws-key"] : [],
      timestamp: d.toISOString()
    });
  }

  // Pre-seed some budget warnings
  const budgetAlerts: BudgetAlert[] = [
    {
      id: "al-1",
      departmentId: "dept-eng",
      departmentName: "Engineering",
      threshold: 80,
      message: "Engineering department has reached 80% of its budget limit ($1500). Current spend: $1202.40.",
      createdAt: new Date(baseTime.getTime() - 2 * 24 * 3600 * 1000).toISOString(),
      tenantId,
      currentSpend: 1202.40,
      budgetLimit: 1500
    },
    {
      id: "al-2",
      departmentId: "dept-prod",
      departmentName: "Product Development",
      threshold: 80,
      message: "Product Development department has reached 80% of its budget limit ($1000). Current spend: $814.95.",
      createdAt: new Date(baseTime.getTime() - 1 * 24 * 3600 * 1000).toISOString(),
      tenantId,
      currentSpend: 814.95,
      budgetLimit: 1000
    }
  ];

  return {
    tenants: [
      {
        id: tenantId,
        name: "Acme Enterprise",
        domain: "acme.com",
        createdAt: nowStr
      }
    ],
    users: [
      {
        id: "usr-admin",
        email: "admin@acme.com",
        // BCrypt hash of "admin123"
        passwordHash: "$2a$10$T8Z6mP1e/S.uH/C5eD9CkuREiP9e0/AWeGZ2ZkWG7Kj6pL29.qveK",
        role: UserRole.ADMIN,
        tenantId
      },
      {
        id: "usr-auditor",
        email: "auditor@acme.com",
        // BCrypt hash of "auditor123"
        passwordHash: "$2a$10$wE.L5bFp9QG.tJmKzJ/qQO2w7N71QHe1jF1HmsbQzWCHz.pMyjPae",
        role: UserRole.SECURITY_AUDITOR,
        tenantId
      },
      {
        id: "usr-finance",
        email: "finance@acme.com",
        // BCrypt hash of "finance123"
        passwordHash: "$2a$10$fVunH6B1eK1s0K6XgNpeIe7YWeE6vC1UqU8WvCH8z.pMyjPae999.", // simulated
        role: UserRole.FINANCE,
        tenantId
      },
      {
        id: "usr-viewer",
        email: "viewer@acme.com",
        // BCrypt hash of "viewer123"
        passwordHash: "$2a$10$SimulatedHashForViewer1234567890", // fallback handled in login check
        role: UserRole.VIEWER,
        tenantId
      }
    ],
    departments: depts.map(d => ({ ...d, tenantId, budgetLimit: d.budget })),
    policies: [
      {
        id: "pol-secret",
        name: "Shield Secret Scanner",
        type: PolicyType.SECRET_SCAN,
        action: PolicyAction.BLOCK,
        active: true,
        rules: ["AWS Keys", "Stripe Keys", "OpenAI Keys", "GitHub Tokens", "Private Keys"],
        tenantId
      },
      {
        id: "pol-pii",
        name: "Corporate PII Masker",
        type: PolicyType.PII_SCAN,
        action: PolicyAction.MASK,
        active: true,
        rules: ["Email", "Phone", "Credit Card", "PAN", "Aadhar"],
        tenantId
      },
      {
        id: "pol-block",
        name: "Restricted Model Blocker",
        type: PolicyType.MODEL_BLOCKLIST,
        action: PolicyAction.BLOCK,
        active: true,
        rules: ["deepseek-r1", "claude-2"],
        tenantId
      }
    ],
    telemetryLogs,
    budgetAlerts
  };
}

// Read database
export function loadDB(): DatabaseState {
  ensureDir();
  if (!fs.existsSync(DB_FILE)) {
    const initial = getInitialState();
    saveDB(initial);
    return initial;
  }
  try {
    const raw = fs.readFileSync(DB_FILE, "utf-8");
    return JSON.parse(raw);
  } catch (e) {
    console.error("Failed to read database, resetting to default seed", e);
    const initial = getInitialState();
    saveDB(initial);
    return initial;
  }
}

// Write database
export function saveDB(state: DatabaseState): void {
  ensureDir();
  fs.writeFileSync(DB_FILE, JSON.stringify(state, null, 2), "utf-8");
}
