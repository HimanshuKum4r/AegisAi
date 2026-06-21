import { useState } from "react";
import { 
  BarChart, 
  Bar, 
  XAxis, 
  YAxis, 
  Tooltip, 
  ResponsiveContainer, 
  PieChart, 
  Pie, 
  Cell,
  Legend,
  AreaChart,
  Area
} from "recharts";
import { SpendByModel, SpendByDepartment, SpendByUser, DashboardOverview } from "../types.js";
import { Network, HelpCircle, DollarSign, Cpu, Building2, Flame } from "lucide-react";

interface AnalyticsViewProps {
  overview: DashboardOverview;
  spendByModel: SpendByModel[];
  spendByDept: SpendByDepartment[];
  spendByUser: SpendByUser[];
}

const COLORS = ["#06b6d4", "#6366f1", "#a855f7", "#ec4899", "#f43f5e", "#eab308"];

export default function AnalyticsView({ overview, spendByModel, spendByDept, spendByUser }: AnalyticsViewProps) {
  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center bg-slate-900 p-6 rounded-xl border border-slate-800 shadow-lg">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <Network className="text-cyan-400 w-5 h-5" />
            Consolidated AI Billing Intelligence
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Aggregated tokens processing, cost allocations, and pricing projections indexed by business compartments.
          </p>
        </div>
      </div>

      {/* Grid of charts */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        
        {/* Trend Area Chart */}
        <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl shadow-md min-h-[340px] flex flex-col justify-between">
          <div className="mb-4">
            <h4 className="text-xs font-bold text-slate-400 uppercase tracking-wider font-mono">Daily Billing Allocation</h4>
            <p className="text-xs text-slate-500 mt-0.5">Proxy spend index recorded per calendar date day</p>
          </div>
          <div className="h-60 w-full flex-1">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={overview.spendTrend} margin={{ top: 10, right: 10, left: -25, bottom: 0 }}>
                <defs>
                  <linearGradient id="colorSpendArea" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#6366f1" stopOpacity={0.25}/>
                    <stop offset="95%" stopColor="#6366f1" stopOpacity={0}/>
                  </linearGradient>
                </defs>
                <XAxis dataKey="date" stroke="#475569" fontSize={10} tickLine={false} fontFamily="monospace" />
                <YAxis stroke="#475569" fontSize={10} tickLine={false} axisLine={false} tickFormatter={(v) => `$${v}`} fontFamily="monospace" />
                <Tooltip 
                  contentStyle={{ backgroundColor: "#0f172a", border: "1px solid #1e293b", borderRadius: "8px" }}
                  labelStyle={{ color: "#94a3b8", fontFamily: "monospace", fontSize: "11px" }}
                  itemStyle={{ color: "#6366f1", fontFamily: "monospace", fontSize: "12px", fontWeight: "bold" }}
                  formatter={(value) => [`$${parseFloat(value as string).toFixed(5)}`, "Cost"]} 
                />
                <Area type="monotone" dataKey="spend" stroke="#6366f1" strokeWidth={2.5} fillOpacity={1} fill="url(#colorSpendArea)" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        {/* Spend By Department Bar Chart */}
        <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl shadow-md min-h-[340px] flex flex-col justify-between">
          <div className="mb-4 flex justify-between items-center">
            <div>
              <h4 className="text-xs font-bold text-slate-400 uppercase tracking-wider font-mono">Spend Allocation By Department</h4>
              <p className="text-xs text-slate-500 mt-0.5">Budget utilization metrics across corporate centers</p>
            </div>
            <Building2 className="w-4 h-4 text-emerald-400" />
          </div>
          <div className="h-60 w-full flex-1">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={spendByDept} margin={{ top: 10, right: 10, left: -25, bottom: 0 }}>
                <XAxis dataKey="departmentName" stroke="#475569" fontSize={10} tickLine={false} fontFamily="monospace" />
                <YAxis stroke="#475569" fontSize={10} tickLine={false} axisLine={false} tickFormatter={(v) => `$${v}`} fontFamily="monospace" />
                <Tooltip 
                  contentStyle={{ backgroundColor: "#0f172a", border: "1px solid #1e293b", borderRadius: "8px" }}
                  itemStyle={{ fontFamily: "monospace", fontSize: "12px", fontWeight: "bold" }}
                  formatter={(value) => [`$${parseFloat(value as string).toFixed(4)}`, "Spend"]}
                />
                <Bar dataKey="spend" radius={[4, 4, 0, 0]}>
                  {spendByDept.map((entry, index) => (
                    <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>

        {/* Spend By Model Pie Chart */}
        <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl shadow-md min-h-[340px] flex flex-col justify-between">
          <div className="mb-4 flex justify-between items-center">
            <div>
              <h4 className="text-xs font-bold text-slate-400 uppercase tracking-wider font-mono">Spend By Language Model</h4>
              <p className="text-xs text-slate-500 mt-0.5">Cost breakdown categorized by configured LLM providers</p>
            </div>
            <Cpu className="w-4 h-4 text-cyan-400" />
          </div>

          <div className="h-60 w-full flex-1 flex flex-col sm:flex-row items-center justify-around">
            <div className="w-44 h-44">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={spendByModel}
                    dataKey="spend"
                    nameKey="model"
                    cx="50%"
                    cy="50%"
                    innerRadius={45}
                    outerRadius={65}
                    paddingAngle={3}
                  >
                    {spendByModel.map((entry, index) => (
                      <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip 
                    contentStyle={{ backgroundColor: "#0f172a", border: "1px solid #1e293b", borderRadius: "8px" }}
                    formatter={(value) => [`$${parseFloat(value as string).toFixed(4)}`, "Spend"]}
                  />
                </PieChart>
              </ResponsiveContainer>
            </div>

            <div className="space-y-1.5 text-xs font-mono">
              {spendByModel.map((entry, index) => (
                <div key={index} className="flex items-center gap-2">
                  <div className="w-2.5 h-2.5 rounded-full" style={{ backgroundColor: COLORS[index % COLORS.length] }}></div>
                  <span className="text-slate-400 text-[11px]">{entry.model}</span>
                  <span className="text-slate-200 font-bold ml-1">${entry.spend.toFixed(2)}</span>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Spend By Developer User Bar Chart */}
        <div className="bg-slate-900 border border-slate-800 p-5 rounded-xl shadow-md min-h-[340px] flex flex-col justify-between">
          <div className="mb-4">
            <h4 className="text-xs font-bold text-slate-400 uppercase tracking-wider font-mono">Top Developer Budgets</h4>
            <p className="text-xs text-slate-500 mt-0.5">Spend tracked aggregated against specific developer identities</p>
          </div>
          <div className="h-60 w-full flex-1">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={spendByUser} layout="vertical" margin={{ top: 10, right: 10, left: 10, bottom: 0 }}>
                <XAxis type="number" stroke="#475569" fontSize={10} tickLine={false} tickFormatter={(v) => `$${v}`} fontFamily="monospace" />
                <YAxis dataKey="userEmail" type="category" stroke="#475569" fontSize={10} tickLine={false} width={120} fontFamily="monospace" />
                <Tooltip 
                  contentStyle={{ backgroundColor: "#0f172a", border: "1px solid #1e293b", borderRadius: "8px" }}
                  formatter={(value) => [`$${parseFloat(value as string).toFixed(4)}`, "Cost"]}
                />
                <Bar dataKey="spend" fill="#a855f7" radius={[0, 4, 4, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>

      </div>
    </div>
  );
}
