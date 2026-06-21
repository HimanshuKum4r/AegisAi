import { 
  Building2, 
  TrendingUp, 
  Users, 
  ShieldAlert, 
  AlertTriangle,
  Flame, 
  DollarSign, 
  Layers, 
  Activity,
  ArrowUpRight
} from "lucide-react";
import { ResponsiveContainer, AreaChart, Area, XAxis, YAxis, Tooltip } from "recharts";
import { DashboardOverview, SpendByModel, SpendByDepartment } from "../types.js";

interface DashboardViewProps {
  overview: DashboardOverview;
  topModels: SpendByModel[];
  topDepartments: SpendByDepartment[];
  onNavigate: (tab: string) => void;
}

export default function DashboardView({ overview, topModels, topDepartments, onNavigate }: DashboardViewProps) {
  const cards = [
    {
      label: "Total AI spend",
      value: `$${overview.totalSpend.toFixed(2)}`,
      icon: DollarSign,
      color: "from-cyan-500 to-blue-600",
      description: "Aggregated model integration costs"
    },
    {
      label: "Active Users",
      value: overview.activeUsers,
      icon: Users,
      color: "from-indigo-500 to-purple-600",
      description: "Unique employee proxy clients"
    },
    {
      label: "Blocked Requests",
      value: overview.blockedRequests,
      icon: ShieldAlert,
      color: "from-rose-500 to-red-600",
      description: "Policy breaches blockaded"
    },
    {
      label: "PII & Leak Events",
      value: overview.piiEvents,
      icon: Flame,
      color: "from-amber-500 to-orange-600",
      description: "Flagged and sanitized incidents"
    }
  ];

  return (
    <div className="space-y-6">
      {/* Metric Grid cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
        {cards.map((card, index) => {
          const Icon = card.icon;
          return (
            <div 
              key={index} 
              className="bg-slate-900 border border-slate-850 p-5 rounded-xl flex items-center justify-between shadow-md relative overflow-hidden group hover:border-slate-800 transition-all duration-200"
            >
              {/* Colored background blob indicator */}
              <div className="absolute top-0 left-0 w-1.5 h-full bg-gradient-to-b from-cyan-400 to-indigo-500 opacity-60"></div>
              
              <div className="space-y-1">
                <p className="text-xs text-slate-500 font-semibold uppercase tracking-wider font-mono">{card.label}</p>
                <p className="text-2xl font-black font-mono text-white tracking-tight">{card.value}</p>
                <p className="text-[10px] text-slate-400 font-medium leading-relaxed mt-1">{card.description}</p>
              </div>
              <div className="p-3 bg-slate-950/60 text-slate-400 rounded-lg group-hover:scale-105 transition-transform duration-200">
                <Icon className="w-5 h-5 text-cyan-400" />
              </div>
            </div>
          );
        })}
      </div>

      {/* Spend Trend Chart Graph & Top Usage Widgets row */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Trend area chart */}
        <div className="lg:col-span-8 bg-slate-900 border border-slate-800 p-6 rounded-xl flex flex-col shadow-lg">
          <div className="flex justify-between items-center mb-5">
            <div>
              <h3 className="text-sm font-bold text-slate-200 uppercase tracking-widest font-mono">Consolidated Spend Trend</h3>
              <p className="text-xs text-slate-500 mt-1">SaaS proxy billing trajectory across trailing seven active days</p>
            </div>
            <span className="flex items-center gap-1.5 bg-cyan-950 border border-cyan-850 px-2 py-1 rounded text-[10px] font-mono text-cyan-400 font-semibold uppercase">
              <Activity className="w-3 h-3 animate-pulse" /> Real-time tracking
            </span>
          </div>

          <div className="h-72 w-full flex-1">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={overview.spendTrend} margin={{ top: 10, right: 10, left: -25, bottom: 0 }}>
                <defs>
                  <linearGradient id="colorSpend" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#22d3ee" stopOpacity={0.2}/>
                    <stop offset="95%" stopColor="#22d3ee" stopOpacity={0}/>
                  </linearGradient>
                </defs>
                <XAxis 
                  dataKey="date" 
                  stroke="#475569" 
                  fontSize={10} 
                  fontFamily="monospace"
                  tickLine={false}
                />
                <YAxis 
                  stroke="#475569" 
                  fontSize={10} 
                  fontFamily="monospace"
                  tickLine={false} 
                  axisLine={false}
                  tickFormatter={(val) => `$${val}`}
                />
                <Tooltip 
                  contentStyle={{ backgroundColor: "#0f172a", border: "1px solid #1e293b", borderRadius: "8px" }}
                  labelStyle={{ color: "#94a3b8", fontFamily: "monospace", fontSize: "11px" }}
                  itemStyle={{ color: "#22d3ee", fontFamily: "monospace", fontSize: "12px", fontWeight: "bold" }}
                  formatter={(value) => [`$${parseFloat(value as string).toFixed(4)}`, "Cost"]}
                />
                <Area 
                  type="monotone" 
                  dataKey="spend" 
                  stroke="#22d3ee" 
                  strokeWidth={2}
                  fillOpacity={1} 
                  fill="url(#colorSpend)" 
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        {/* Top items stats list column */}
        <div className="lg:col-span-4 flex flex-col gap-6">
          {/* Top Models breakdown */}
          <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl flex-1 flex flex-col shadow-lg">
            <div className="flex justify-between items-center mb-4">
              <h4 className="text-xs font-bold text-slate-300 uppercase tracking-wider font-mono">Popular AI Models</h4>
              <button 
                onClick={() => onNavigate("analytics")} 
                className="text-[10px] text-cyan-400 font-bold hover:underline flex items-center gap-0.5 font-mono"
              >
                Inspect <ArrowUpRight className="w-3 h-3" />
              </button>
            </div>

            <div className="space-y-3.5 flex-1 flex flex-col justify-center">
              {topModels.slice(0, 3).map((item, index) => (
                <div key={index} className="flex items-center justify-between p-2.5 bg-slate-950/50 rounded-lg border border-slate-850/60 font-mono">
                  <div className="flex items-center gap-2">
                    <span className="text-[10px] font-bold bg-slate-800 text-slate-300 w-5 h-5 rounded flex items-center justify-center">
                      # {index + 1}
                    </span>
                    <span className="text-xs font-bold text-slate-200">{item.model}</span>
                  </div>
                  <div className="text-right">
                    <p className="text-xs font-semibold text-cyan-400">${item.spend.toFixed(3)}</p>
                    <p className="text-[9px] text-slate-500 font-medium">{item.requests} calls</p>
                  </div>
                </div>
              ))}
              {topModels.length === 0 && (
                <p className="text-slate-500 font-mono text-[11px] text-center my-6">No usage statistics recorded yet.</p>
              )}
            </div>
          </div>

          {/* Top Departments spend */}
          <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl flex-1 flex flex-col shadow-lg">
            <div className="flex justify-between items-center mb-4">
              <h4 className="text-xs font-bold text-slate-300 uppercase tracking-wider font-mono">Top Departments</h4>
              <button 
                onClick={() => onNavigate("analytics")} 
                className="text-[10px] text-cyan-400 font-bold hover:underline flex items-center gap-0.5 font-mono"
              >
                Detailed <ArrowUpRight className="w-3 h-3" />
              </button>
            </div>

            <div className="space-y-3.5 flex-1 flex flex-col justify-center">
              {topDepartments.slice(0, 3).map((item, index) => (
                <div key={index} className="flex items-center justify-between p-2.5 bg-slate-950/50 rounded-lg border border-slate-850/60 font-mono">
                  <div className="flex items-center gap-2">
                    <span className="text-[10px] font-bold bg-slate-800 text-slate-300 w-5 h-5 rounded flex items-center justify-center">
                      # {index + 1}
                    </span>
                    <span className="text-xs font-bold text-slate-200">{item.departmentName}</span>
                  </div>
                  <span className="text-xs font-extrabold text-indigo-400">${item.spend.toFixed(2)}</span>
                </div>
              ))}
              {topDepartments.length === 0 && (
                <p className="text-slate-500 font-mono text-[11px] text-center my-6">No departments registered are spending.</p>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
