import { 
  BarChart3, 
  ShieldAlert, 
  GitMerge, 
  Network, 
  Building2, 
  Activity, 
  Bell, 
  LogOut, 
  User, 
  Settings, 
  Sparkles,
  Terminal
} from "lucide-react";
import { UserRole } from "../types.js";

interface SidebarProps {
  currentTab: string;
  setCurrentTab: (tab: string) => void;
  user: { email: string; role: UserRole } | null;
  onLogout: () => void;
  alertsCount: number;
}

export default function Sidebar({ currentTab, setCurrentTab, user, onLogout, alertsCount }: SidebarProps) {
  const menuItems = [
    { id: "dashboard", label: "Dashboard", icon: BarChart3 },
    { id: "gateway", label: "AI Gateway Proxy", icon: Terminal, highlight: true },
    { id: "security", label: "Security Console", icon: ShieldAlert },
    { id: "policies", label: "Policies", icon: GitMerge },
    { id: "departments", label: "Departments", icon: Building2 },
    { id: "analytics", label: "Cost Analytics", icon: Network },
    { id: "alerts", label: "Budget Alerts", icon: Bell, badge: alertsCount }
  ];

  return (
    <aside className="w-64 bg-slate-900 border-r border-slate-800 flex flex-col h-screen shrink-0 text-slate-300">
      {/* Platform Title */}
      <div className="p-6 border-b border-slate-800">
        <div className="flex items-center gap-3">
          <div className="bg-gradient-to-tr from-cyan-500 to-indigo-600 p-2 rounded-lg text-white font-bold ring-2 ring-indigo-500/30">
            🛡️
          </div>
          <div>
            <h1 className="text-xl font-bold tracking-tight text-white flex items-center gap-1">
              Aegis<span className="text-cyan-400">AI</span>
            </h1>
            <p className="text-[10px] text-slate-500 uppercase tracking-widest font-mono font-medium">Gateway Shield MVP</p>
          </div>
        </div>
      </div>

      {/* Navigation Menu */}
      <nav className="flex-1 p-4 space-y-1 overflow-y-auto">
        <p className="text-[10px] uppercase tracking-widest font-mono text-slate-600 px-3 mb-2">Workspace</p>
        {menuItems.map((item) => {
          const Icon = item.icon;
          const isActive = currentTab === item.id;
          return (
            <button
              key={item.id}
              id={`nav-tab-${item.id}`}
              onClick={() => setCurrentTab(item.id)}
              className={`w-full flex items-center justify-between px-3 py-2.5 rounded-lg text-sm font-medium transition-all duration-150 ${
                isActive
                  ? "bg-slate-800 text-white border-l-4 border-cyan-400 shadow-sm shadow-cyan-900/10"
                  : item.highlight 
                    ? "text-cyan-400 hover:bg-slate-800/50 hover:text-cyan-300"
                    : "text-slate-400 hover:bg-slate-850 hover:text-slate-200"
              }`}
            >
              <div className="flex items-center gap-3">
                <Icon className={`w-4 h-4 ${isActive ? "text-cyan-400" : "text-slate-400"}`} />
                <span>{item.label}</span>
              </div>
              {item.badge !== undefined && item.badge > 0 && (
                <span className="bg-rose-500 text-white text-[10px] px-2 py-0.5 rounded-full font-bold animate-pulse">
                  {item.badge}
                </span>
              )}
            </button>
          );
        })}
      </nav>

      {/* Bottom User Profile Section */}
      <div className="p-4 border-t border-slate-800 bg-slate-950/40">
        {user && (
          <div className="flex items-center gap-3 mb-4 p-2 bg-slate-900/60 rounded-lg">
            <div className="w-8 h-8 rounded-full bg-slate-700 border border-slate-600/50 flex items-center justify-center font-bold text-xs text-white uppercase font-mono">
              {user.email.charAt(0)}
            </div>
            <div className="min-w-0 flex-1">
              <p className="text-xs font-semibold text-slate-200 truncate">{user.email}</p>
              <div className="flex items-center gap-1.5 mt-0.5">
                <span className="inline-block w-1.5 h-1.5 bg-emerald-500 rounded-full animate-ping"></span>
                <span className="text-[9px] font-bold text-cyan-400/90 font-mono uppercase tracking-wider">{user.role}</span>
              </div>
            </div>
          </div>
        )}
        
        <button
          onClick={onLogout}
          id="btn-logout"
          className="w-full flex items-center justify-center gap-2 px-3 py-2 bg-slate-800/40 hover:bg-rose-950/30 hover:text-rose-400 text-slate-400 rounded-lg text-xs font-semibold border border-transparent hover:border-rose-900/30 transition-all duration-150"
        >
          <LogOut className="w-3.5 h-3.5" />
          <span>Sign Out</span>
        </button>
      </div>
    </aside>
  );
}
