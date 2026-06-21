import React, { useState, useEffect } from "react";
import axios from "axios";
import { 
  Building2, 
  ShieldAlert, 
  Lock, 
  User, 
  Mail, 
  Sparkles,
  Info,
  Layers,
  Activity,
  ArrowRight
} from "lucide-react";

import { 
  UserRole, 
  Department, 
  Policy, 
  TelemetryLog, 
  BudgetAlert, 
  DashboardOverview, 
  SpendByModel, 
  SpendByDepartment, 
  SpendByUser 
} from "./types.js";

import Sidebar from "./components/Sidebar.js";
import DashboardView from "./components/DashboardView.js";
import GatewayView from "./components/GatewayView.js";
import SecurityConsoleView from "./components/SecurityConsoleView.js";
import PoliciesView from "./components/PoliciesView.js";
import DepartmentsView from "./components/DepartmentsView.js";
import AnalyticsView from "./components/AnalyticsView.js";
import BudgetAlertsView from "./components/BudgetAlertsView.js";

export default function App() {
  const [token, setToken] = useState<string | null>(localStorage.getItem("aegis_token"));
  const [user, setUser] = useState<{ email: string; role: UserRole } | null>(
    localStorage.getItem("aegis_user") ? JSON.parse(localStorage.getItem("aegis_user")!) : null
  );

  const [currentTab, setCurrentTab] = useState("dashboard");

  // Auth local inputs
  const [isRegisterMode, setIsRegisterMode] = useState(false);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [roleInput, setRoleInput] = useState<UserRole>(UserRole.ADMIN);
  const [authError, setAuthError] = useState<string | null>(null);
  const [authLoading, setAuthLoading] = useState(false);

  // Core metrics & state lists
  const [departments, setDepartments] = useState<Department[]>([]);
  const [policies, setPolicies] = useState<Policy[]>([]);
  const [alerts, setAlerts] = useState<BudgetAlert[]>([]);
  const [telemetryLogs, setTelemetryLogs] = useState<TelemetryLog[]>([]);

  // Analytics datasets
  const [overview, setOverview] = useState<DashboardOverview>({
    totalSpend: 0,
    activeUsers: 0,
    blockedRequests: 0,
    piiEvents: 0,
    spendTrend: []
  });
  const [spendByModel, setSpendByModel] = useState<SpendByModel[]>([]);
  const [spendByDept, setSpendByDept] = useState<SpendByDepartment[]>([]);
  const [spendByUser, setSpendByUser] = useState<SpendByUser[]>([]);

  // Department calculated spent lookups
  const [departmentSpends, setDepartmentSpends] = useState<Record<string, number>>({});

  // Trigger token state persistence
  useEffect(() => {
    if (token) {
      localStorage.setItem("aegis_token", token);
    } else {
      localStorage.removeItem("aegis_token");
    }
  }, [token]);

  useEffect(() => {
    if (user) {
      localStorage.setItem("aegis_user", JSON.stringify(user));
    } else {
      localStorage.removeItem("aegis_user");
    }
  }, [user]);

  // Load all platform datasets once token is present
  const loadWorkspaceData = async () => {
    if (!token) return;

    try {
      const headers = { Authorization: `Bearer ${token}` };

      const [
        deptsRes,
        policiesRes,
        alertsRes,
        telemetryRes,
        overviewRes,
        modelRes,
        deptRes,
        userRes
      ] = await Promise.all([
        axios.get("/api/departments", { headers }),
        axios.get("/api/policies", { headers }),
        axios.get("/api/alerts", { headers }),
        axios.get("/api/telemetry", { headers }),
        axios.get("/api/analytics/overview", { headers }),
        axios.get("/api/analytics/spend-by-model", { headers }),
        axios.get("/api/analytics/spend-by-department", { headers }),
        axios.get("/api/analytics/spend-by-user", { headers })
      ]);

      setDepartments(deptsRes.data);
      setPolicies(policiesRes.data);
      setAlerts(alertsRes.data);
      setTelemetryLogs(telemetryRes.data);
      setOverview(overviewRes.data);
      setSpendByModel(modelRes.data);
      setSpendByDept(deptRes.data);
      setSpendByUser(userRes.data);

      // Map calculated spent indexes
      const spendsMap: Record<string, number> = {};
      deptsRes.data.forEach((d: Department) => {
        const matchingLogList = telemetryRes.data.filter((log: TelemetryLog) => log.departmentId === d.id);
        spendsMap[d.id] = matchingLogList.reduce((acc: number, item: TelemetryLog) => acc + item.costUsd, 0);
      });
      setDepartmentSpends(spendsMap);

    } catch (err: any) {
      console.error("Workspace payload fetch error", err);
      if (err.response?.status === 401 || err.response?.status === 403) {
        // Access token likely expired, logout safely
        handleLogout();
      }
    }
  };

  useEffect(() => {
    if (token) {
      loadWorkspaceData();
    }
  }, [token]);

  const handleAuthSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim() || !password) return;

    setAuthLoading(true);
    setAuthError(null);

    const endpoint = isRegisterMode ? "/api/auth/register" : "/api/auth/login";
    const payload = isRegisterMode 
      ? { email: email.trim(), password, role: roleInput }
      : { email: email.trim(), password };

    try {
      const response = await axios.post(endpoint, payload);
      const data = response.data;

      setToken(data.accessToken);
      setUser(data.user);
      
      // Reset inputs
      setEmail("");
      setPassword("");
      setAuthError(null);
    } catch (err: any) {
      console.error(err);
      setAuthError(err.response?.data?.message || "Invalid authentication parameters");
    } finally {
      setAuthLoading(false);
    }
  };

  const handleLogout = () => {
    setToken(null);
    setUser(null);
    localStorage.removeItem("aegis_token");
    localStorage.removeItem("aegis_user");
    setCurrentTab("dashboard");
  };

  const handleQuickAutofill = (autofillEmail: string, pass: string, chosenRole = UserRole.ADMIN) => {
    setEmail(autofillEmail);
    setPassword(pass);
    setRoleInput(chosenRole);
    setIsRegisterMode(false);
    setAuthError(null);
  };

  // Render view templates based on active tab
  const renderTabContent = () => {
    switch (currentTab) {
      case "dashboard":
        return (
          <DashboardView 
            overview={overview}
            topModels={spendByModel}
            topDepartments={spendByDept}
            onNavigate={(tab) => setCurrentTab(tab)}
          />
        );
      case "gateway":
        return (
          <GatewayView 
            departments={departments}
            token={token}
            onRefreshTelemetry={loadWorkspaceData}
            onRefreshAlerts={loadWorkspaceData}
          />
        );
      case "security":
        return <SecurityConsoleView telemetryLogs={telemetryLogs} />;
      case "policies":
        return (
          <PoliciesView 
            policies={policies}
            token={token}
            role={user!.role}
            onRefresh={loadWorkspaceData}
          />
        );
      case "departments":
        return (
          <DepartmentsView 
            departments={departments}
            token={token}
            role={user!.role}
            onRefresh={loadWorkspaceData}
            departmentSpends={departmentSpends}
          />
        );
      case "analytics":
        return (
          <AnalyticsView 
            overview={overview}
            spendByModel={spendByModel}
            spendByDept={spendByDept}
            spendByUser={spendByUser}
          />
        );
      case "alerts":
        return (
          <BudgetAlertsView 
            alerts={alerts}
            onRefresh={loadWorkspaceData}
          />
        );
      default:
        return <div>Not found</div>;
    }
  };

  // Authentication Flow Panel View
  if (!token || !user) {
    return (
      <div className="min-h-screen bg-slate-950 flex flex-col md:flex-row font-sans text-slate-100 antialiased selection:bg-cyan-500/30">
        
        {/* Banner Card Left side */}
        <div className="flex-1 bg-gradient-to-tr from-slate-950 via-slate-900 to-indigo-950 flex flex-col justify-between p-8 md:p-14 border-b md:border-b-0 md:border-r border-slate-900/60 font-sans">
          <div className="flex items-center gap-3">
            <div className="bg-gradient-to-tr from-cyan-500 to-indigo-500 p-2.5 rounded-xl text-white font-black text-lg shadow-lg shadow-cyan-500/15">
              🛡️
            </div>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-white">
                Aegis<span className="text-cyan-400">AI</span>
              </h1>
              <p className="text-[10px] text-slate-500 font-mono tracking-widest font-bold uppercase">Enterprise Gateway Proxy</p>
            </div>
          </div>

          <div className="my-auto py-10 space-y-6 max-w-lg">
            <span className="inline-block bg-cyan-950/40 text-cyan-400 text-xs px-3 py-1 rounded-full border border-cyan-850 font-bold tracking-wide uppercase">
              ✨ Compliance Suite MVP
            </span>
            <h2 className="text-3xl md:text-4xl font-extrabold tracking-tight text-white leading-tight">
              An AI proxy safeguarding and tracking every LLM request.
            </h2>
            <p className="text-slate-400 text-sm leading-relaxed">
              Enable active deep pattern regex scopes on prompt contexts. Flag secrets, redact PII credit indicators, block custom blacklisted models, and manage department quotas.
            </p>
          </div>

          <div className="flex items-center gap-2 text-slate-600 text-xs font-mono">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse"></span>
            <span>Secure Active (Port 3000 Ingress Routing)</span>
          </div>
        </div>

        {/* Access Forms Right side */}
        <div className="flex-1 flex flex-col justify-center items-center p-6 sm:p-12 md:p-16 bg-slate-950/60">
          <div className="w-full max-w-sm space-y-7">
            <div className="text-center sm:text-left">
              <h3 className="text-2xl font-black text-white">
                {isRegisterMode ? "Create Shield Account" : "Access Console"}
              </h3>
              <p className="text-xs text-slate-500 mt-1.5 font-medium">
                {isRegisterMode 
                  ? "Assign role attributes to establish administrative security constraints." 
                  : "Sign in with pre-seeded demo users or register a custom profile."}
              </p>
            </div>

            {/* Autofill Demo Quick Buttons Box */}
            {!isRegisterMode && (
              <div className="bg-slate-900 border border-slate-850 p-4 rounded-xl space-y-2.5">
                <span className="block text-[10px] font-bold text-slate-500 font-mono uppercase tracking-wider">
                  ⚡ Pre-seeded Demo Autoplayer Accounts:
                </span>
                
                <div className="grid grid-cols-2 gap-2 text-[11px] font-mono">
                  <button
                    onClick={() => handleQuickAutofill("admin@acme.com", "admin123", UserRole.ADMIN)}
                    className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-cyan-400/90 hover:text-white rounded text-left transition-colors font-semibold"
                  >
                    👑 ADMIN
                  </button>
                  <button
                    onClick={() => handleQuickAutofill("auditor@acme.com", "auditor123", UserRole.SECURITY_AUDITOR)}
                    className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-purple-400/90 hover:text-white rounded text-left transition-colors font-semibold"
                  >
                    🛡️ AUDITOR
                  </button>
                  <button
                    onClick={() => handleQuickAutofill("finance@acme.com", "finance123", UserRole.FINANCE)}
                    className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-amber-400/90 hover:text-white rounded text-left transition-colors font-semibold"
                  >
                    💰 FINANCE
                  </button>
                  <button
                    onClick={() => handleQuickAutofill("viewer@acme.com", "viewer123", UserRole.VIEWER)}
                    className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-400 hover:text-white rounded text-left transition-colors font-semibold"
                  >
                    👁️ VIEWER
                  </button>
                </div>
              </div>
            )}

            <form onSubmit={handleAuthSubmit} className="space-y-4">
              {authError && (
                <div className="p-3 bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs font-mono rounded">
                  {authError}
                </div>
              )}

              {/* Email Address */}
              <div className="space-y-1.5">
                <label className="block text-xs font-semibold text-slate-400 uppercase tracking-wider font-mono">Email address</label>
                <div className="relative">
                  <Mail className="absolute left-3.5 top-3 w-4 h-4 text-slate-500" />
                  <input
                    type="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="e.g. dev-lead@acme.com"
                    required
                    className="w-full bg-slate-900 border border-slate-800 text-slate-100 rounded-lg pl-10 pr-4 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-medium"
                  />
                </div>
              </div>

              {/* Password */}
              <div className="space-y-1.5">
                <label className="block text-xs font-semibold text-slate-400 uppercase tracking-wider font-mono">Secret Password</label>
                <div className="relative">
                  <Lock className="absolute left-3.5 top-3 w-4 h-4 text-slate-500" />
                  <input
                    type="password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Passcode password"
                    required
                    className="w-full bg-slate-900 border border-slate-800 text-slate-100 rounded-lg pl-10 pr-4 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-medium"
                  />
                </div>
              </div>

              {/* Register Mode Specifics: role choices */}
              {isRegisterMode && (
                <div className="space-y-1.5">
                  <label className="block text-xs font-semibold text-slate-400 uppercase tracking-wider font-mono">Assigned Role</label>
                  <select
                    value={roleInput}
                    onChange={(e) => setRoleInput(e.target.value as UserRole)}
                    className="w-full bg-slate-900 border border-slate-800 text-slate-100 rounded-lg px-3 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500"
                  >
                    <option value={UserRole.ADMIN}>ADMIN (Full Control)</option>
                    <option value={UserRole.SECURITY_AUDITOR}>SECURITY_AUDITOR</option>
                    <option value={UserRole.FINANCE}>FINANCE (Budget Limit edit)</option>
                    <option value={UserRole.VIEWER}>VIEWER (Read-only)</option>
                  </select>
                </div>
              )}

              <button
                type="submit"
                disabled={authLoading}
                className="w-full py-2.5 bg-gradient-to-r from-cyan-500 to-indigo-600 text-white font-bold text-sm uppercase tracking-wider rounded-lg hover:from-cyan-400 hover:to-indigo-500 transition-all shadow-lg shadow-cyan-500/10 cursor-pointer flex items-center justify-center gap-2 mt-2"
              >
                <span>{isRegisterMode ? "Sign Up" : "Authorize Console"}</span>
                <ArrowRight className="w-4 h-4" />
              </button>
            </form>

            <button
              onClick={() => {
                setIsRegisterMode((prev) => !prev);
                setAuthError(null);
              }}
              className="w-full text-center text-xs text-slate-500 hover:text-cyan-400 transition-colors"
            >
              {isRegisterMode ? "Already signed? Let's authorize console access" : "Establish brand new Tenant Account"}
            </button>
          </div>
        </div>
      </div>
    );
  }

  // Dashboard Frame layout once logged-in
  return (
    <div className="min-h-screen bg-slate-950 flex font-sans text-slate-100 antialiased overflow-hidden">
      
      {/* Sidebar sidebar left */}
      <Sidebar 
        currentTab={currentTab} 
        setCurrentTab={(tab) => setCurrentTab(tab)} 
        user={user} 
        onLogout={handleLogout}
        alertsCount={alerts.length}
      />

      {/* Main Container Right */}
      <main className="flex-1 flex flex-col h-screen overflow-hidden">
        
        {/* Workspace Toolbar Header */}
        <header className="flex justify-between items-center px-8 h-16 bg-slate-900/40 border-b border-slate-900/60 shrink-0">
          <div className="flex items-center gap-3">
            <span className="inline-block w-2.5 h-2.5 bg-emerald-500 rounded-full animate-ping"></span>
            <p className="text-xs font-mono font-bold text-slate-500 uppercase tracking-widest leading-none">
              WORKSPACE ACTIVE: <span className="text-slate-300">Acme Enterprise</span>
            </p>
          </div>
          
          <div className="flex items-center gap-4">
            <button
              onClick={loadWorkspaceData}
              id="btn-sync-telemetry"
              className="px-2.5 py-1.5 bg-slate-900 hover:bg-slate-800 border border-slate-800 rounded font-bold text-[10px] font-mono tracking-widest text-cyan-400/90 uppercase transition-colors"
            >
              🔄 Refresh Analytics
            </button>
          </div>
        </header>

        {/* Dynamic Inner Tab View */}
        <div className="flex-1 overflow-y-auto p-8 max-w-7xl w-full mx-auto space-y-6">
          {renderTabContent()}
        </div>
      </main>

    </div>
  );
}
