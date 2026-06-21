import { 
  Bell, 
  AlertTriangle, 
  Ban, 
  ShieldAlert, 
  DollarSign, 
  Calendar,
  Layers,
  Sparkles
} from "lucide-react";
import { BudgetAlert } from "../types.js";

interface BudgetAlertsViewProps {
  alerts: BudgetAlert[];
  onRefresh: () => void;
}

export default function BudgetAlertsView({ alerts, onRefresh }: BudgetAlertsViewProps) {
  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center bg-slate-900 p-6 rounded-xl border border-slate-800 shadow-lg">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <Bell className="text-cyan-400 w-5 h-5 animate-pulse" />
            Budget Policy Alerts
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Historical list of financial policy event alarms triggered when department cumulative usage crosses 80% or 100%.
          </p>
        </div>
      </div>

      <div className="space-y-4">
        {alerts.map((al) => {
          const dateStr = new Date(al.createdAt).toLocaleString("en-US", {
            mouse: "numeric",
            month: "short",
            day: "2-digit",
            hour: "2-digit",
            minute: "2-digit"
          } as any);

          const isCritical = al.threshold === 100;

          return (
            <div 
              key={al.id} 
              className={`p-5 rounded-xl border flex flex-col sm:flex-row gap-4 items-start sm:items-center justify-between shadow relative overflow-hidden ${
                isCritical 
                  ? "bg-rose-500/10 border-rose-500/20 text-rose-300" 
                  : "bg-amber-500/5 border-amber-500/20 text-amber-200"
              }`}
            >
              {/* Highlight ribbon indicator */}
              <div className={`absolute top-0 left-0 w-1 h-full ${isCritical ? "bg-rose-500" : "bg-amber-400"}`}></div>

              <div className="flex items-start gap-3 w-full sm:w-auto">
                <div className={`p-2.5 rounded-lg shrink-0 mt-0.5 ${
                  isCritical 
                    ? "bg-rose-950/50 text-rose-400 border border-rose-900/40" 
                    : "bg-amber-950/50 text-amber-400 border border-amber-900/40"
                }`}>
                  {isCritical ? <Ban className="w-5 h-5" /> : <AlertTriangle className="w-5 h-5" />}
                </div>

                <div className="space-y-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="font-mono text-[10px] font-bold text-slate-500 uppercase">Alert Event ID: {al.id}</span>
                    <span className="text-slate-500">•</span>
                    <span className="font-mono text-slate-400 text-xs flex items-center gap-1">
                      <Calendar className="w-3 h-3" /> {dateStr}
                    </span>
                  </div>

                  <p className="font-semibold text-slate-200 text-sm leading-relaxed">{al.message}</p>
                </div>
              </div>

              {/* Status breakdown box */}
              <div className="p-3 bg-slate-950 rounded-lg border border-slate-850/60 font-mono text-center shrink-0 min-w-[150px] space-y-1">
                <span className="text-[9px] text-slate-500 font-bold uppercase tracking-wider block">Allocation Threshold</span>
                <span className={`text-sm font-black block ${isCritical ? "text-rose-400 animate-pulse" : "text-amber-400"}`}>
                  {al.threshold}% REACHED
                </span>
                <span className="text-[10px] text-slate-400 block pb-0.5">
                  Spend: ${al.currentSpend.toFixed(2)} / ${al.budgetLimit}
                </span>
              </div>
            </div>
          );
        })}

        {alerts.length === 0 && (
          <div className="bg-slate-900 border border-slate-800 p-10 rounded-xl text-center space-y-3 font-mono">
            <Layers className="mx-auto w-8 h-8 text-slate-600" />
            <div>
              <p className="text-sm font-semibold text-slate-300">All spending levels stable</p>
              <p className="text-xs text-slate-500 mt-1">No budget limit incidents or 80%+ threshold notifications generated yet.</p>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
