import { useState } from "react";
import { 
  ShieldAlert, 
  Search, 
  Eye, 
  Calendar, 
  User, 
  Building2, 
  Filter, 
  X, 
  Maximize2,
  FileSpreadsheet,
  AlertOctagon,
  CheckCircle,
  Clock,
  ExternalLink
} from "lucide-react";
import { TelemetryLog, PolicyAction } from "../types.js";

interface SecurityConsoleViewProps {
  telemetryLogs: TelemetryLog[];
}

export default function SecurityConsoleView({ telemetryLogs }: SecurityConsoleViewProps) {
  const [filterDept, setFilterDept] = useState("all");
  const [filterAction, setFilterAction] = useState("all");
  const [filterIssue, setFilterIssue] = useState("all");
  const [selectedInspect, setSelectedInspect] = useState<TelemetryLog | null>(null);

  // Extract unique departments and issues from logs for filter options
  const departments = [...new Set(telemetryLogs.map((log) => log.departmentName))];
  
  const allIssues = telemetryLogs.reduce((acc: string[], log) => {
    log.issuesTriggered.forEach((issue) => {
      // Split on : if they are formatted like PII:Credit Card
      const clean = issue.includes(":") ? issue.split(":")[1] : issue;
      if (!acc.includes(clean)) acc.push(clean);
    });
    return acc;
  }, []);

  const filteredLogs = telemetryLogs.filter((log) => {
    const matchDept = filterDept === "all" || log.departmentName === filterDept;
    const matchAction = filterAction === "all" || log.actionTaken === filterAction;
    
    let matchIssue = true;
    if (filterIssue !== "all") {
      matchIssue = log.issuesTriggered.some(issue => 
        issue.toLowerCase().includes(filterIssue.toLowerCase())
      ) || (filterIssue === "BUDGET" && log.issuesTriggered.includes("BUDGET_LIMIT_EXCEEDED"));
    }

    return matchDept && matchAction && matchIssue;
  });

  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center bg-slate-900 p-6 rounded-xl border border-slate-800 shadow-lg">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <ShieldAlert className="text-cyan-400 w-5 h-5 animate-pulse" />
            Security Intercept Audit Console
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Real-time audit telemetry capturing sanitised prompts, redacted credentials, and blocked model endpoints.
          </p>
        </div>
      </div>

      {/* Filter and search bar */}
      <div className="bg-slate-900 border border-slate-800 p-4 rounded-xl shadow flex flex-col md:flex-row gap-4 items-center justify-between text-xs">
        <div className="flex flex-wrap items-center gap-3 w-full">
          <span className="text-slate-500 font-bold uppercase font-mono tracking-widest flex items-center gap-1">
            <Filter className="w-3.5 h-3.5" /> Filters:
          </span>

          {/* Department Filter */}
          <div className="flex flex-col">
            <select
              value={filterDept}
              onChange={(e) => setFilterDept(e.target.value)}
              className="bg-slate-950 border border-slate-800 text-slate-300 rounded px-2.5 py-1.5 font-medium min-w-[120px] focus:outline-none"
            >
              <option value="all">All Departments</option>
              {departments.map((d, index) => (
                <option key={index} value={d}>{d}</option>
              ))}
            </select>
          </div>

          {/* Action Filter */}
          <div className="flex flex-col">
            <select
              value={filterAction}
              onChange={(e) => setFilterAction(e.target.value)}
              className="bg-slate-950 border border-slate-800 text-slate-300 rounded px-2.5 py-1.5 font-medium min-w-[120px] focus:outline-none"
            >
              <option value="all">All Actions</option>
              <option value={PolicyAction.ALLOW}>ALLOW</option>
              <option value={PolicyAction.MASK}>MASK</option>
              <option value={PolicyAction.BLOCK}>BLOCK</option>
            </select>
          </div>

          {/* Issue Type Filter */}
          <div className="flex flex-col">
            <select
              value={filterIssue}
              onChange={(e) => setFilterIssue(e.target.value)}
              className="bg-slate-950 border border-slate-800 text-slate-300 rounded px-2.5 py-1.5 font-medium min-w-[140px] focus:outline-none"
            >
              <option value="all">All Issue Types</option>
              {allIssues.map((issue, index) => (
                <option key={index} value={issue}>{issue}</option>
              ))}
              <option value="BUDGET">Budget Blocks</option>
            </select>
          </div>
        </div>

        {/* Counter total logs */}
        <span className="font-mono text-slate-400 shrink-0 font-semibold bg-slate-950 px-3 py-1.5 rounded border border-slate-850">
          Scans Matching: <span className="text-cyan-400 font-black">{filteredLogs.length}</span>
        </span>
      </div>

      {/* Audit Log Table */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs border-collapse">
            <thead>
              <tr className="bg-slate-950/70 border-b border-slate-850 font-mono text-slate-400 uppercase tracking-wider font-semibold">
                <th className="p-4">Timestamp</th>
                <th className="p-4">Developer</th>
                <th className="p-4">Department</th>
                <th className="p-4">Provider / Model</th>
                <th className="p-4">Scanned Flag</th>
                <th className="p-4">Action Taken</th>
                <th className="p-4 text-center">Inspect</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-850/60 font-medium">
              {filteredLogs.map((log) => {
                const dateClean = new Date(log.timestamp).toLocaleString("en-US", {
                  month: "short",
                  day: "2-digit",
                  hour: "2-digit",
                  minute: "2-digit",
                  second: "2-digit"
                });

                return (
                  <tr key={log.id} className="hover:bg-slate-850/30 transition-colors">
                    {/* Timestamp */}
                    <td className="p-4 font-mono text-slate-400 flex items-center gap-1.5">
                      <Clock className="w-3.5 h-3.5 text-slate-500" />
                      <span>{dateClean}</span>
                    </td>
                    
                    {/* Developer */}
                    <td className="p-4">
                      <div className="flex items-center gap-2">
                        <div className="w-6 h-6 rounded-full bg-slate-800/80 border border-slate-700 font-mono text-[9px] font-bold text-center flex items-center justify-center text-slate-300">
                          {log.userEmail.charAt(0).toUpperCase()}
                        </div>
                        <span className="text-slate-300 font-semibold">{log.userEmail}</span>
                      </div>
                    </td>

                    {/* Department */}
                    <td className="p-4 text-slate-300">{log.departmentName}</td>

                    {/* Provider/Model */}
                    <td className="p-4">
                      <span className="text-[11px] font-mono font-bold bg-slate-950 px-2 py-0.5 rounded border border-slate-850 text-slate-400">
                        {log.provider} / {log.model}
                      </span>
                    </td>

                    {/* Scanned Flag */}
                    <td className="p-4">
                      {log.issuesTriggered.length > 0 ? (
                        <div className="flex flex-wrap gap-1">
                          {log.issuesTriggered.map((issue, idx) => {
                            const trimmed = issue.includes(":") ? issue.split(":")[1] : issue;
                            return (
                              <span key={idx} className="bg-rose-950/20 text-rose-400 border border-rose-900/30 font-mono text-[10px] px-2 py-0.5 rounded">
                                {trimmed}
                              </span>
                            );
                          })}
                        </div>
                      ) : (
                        <span className="text-emerald-400 font-mono text-[11px]">✓ No Leaks</span>
                      )}
                    </td>

                    {/* Action Taken */}
                    <td className="p-4">
                      <span className={`inline-block px-2.5 py-0.5 rounded text-[10px] font-mono font-black border ${
                        log.actionTaken === PolicyAction.BLOCK 
                          ? "bg-rose-950/40 text-rose-400 border-rose-900/40" 
                          : log.actionTaken === PolicyAction.MASK
                            ? "bg-amber-950/40 text-amber-400 border-amber-900/40"
                            : "bg-emerald-950/30 text-emerald-400 border-emerald-900/30"
                      } uppercase`}>
                        {log.actionTaken}
                      </span>
                    </td>

                    {/* Inspector button */}
                    <td className="p-4 text-center">
                      <button
                        onClick={() => setSelectedInspect(log)}
                        className="p-1 px-2 bg-slate-950 hover:bg-slate-800 text-cyan-400 hover:text-white rounded border border-slate-800 transition-colors inline-flex items-center gap-1 font-mono text-[10px]"
                      >
                        <Maximize2 className="w-3 h-3" /> Inspect
                      </button>
                    </td>
                  </tr>
                );
              })}

              {filteredLogs.length === 0 && (
                <tr>
                  <td colSpan={7} className="p-10 text-center text-slate-500 font-mono text-xs">
                    No intercepted telemetry logs matching current active filters.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Inspection Modal overlay */}
      {selectedInspect && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/90 backdrop-blur-md p-4 animate-fadeIn">
          <div className="bg-slate-900 border border-slate-800 rounded-xl max-w-2xl w-full shadow-2xl overflow-hidden animate-slideUp">
            <div className="p-5 bg-slate-950 border-b border-slate-850 flex justify-between items-center">
              <div className="space-y-1">
                <h3 className="font-bold text-slate-200 text-sm uppercase tracking-wider font-mono flex items-center gap-1.5 text-cyan-400">
                  🛡️ Telemetry Scan Details
                </h3>
                <p className="text-[10px] text-slate-500 font-mono">LOG REFERENCE ID: {selectedInspect.id}</p>
              </div>
              <button onClick={() => setSelectedInspect(null)} className="text-slate-400 hover:text-white transition-colors">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-6 space-y-4">
              {/* Metadata columns */}
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 text-xs font-mono">
                <div className="p-2.5 bg-slate-950 rounded border border-slate-850">
                  <span className="text-[9px] text-slate-500 block uppercase font-bold text-slate-400">Developer</span>
                  <span className="text-slate-300 font-semibold truncate block mt-0.5">{selectedInspect.userEmail}</span>
                </div>
                <div className="p-2.5 bg-slate-950 rounded border border-slate-850">
                  <span className="text-[9px] text-slate-500 block uppercase font-bold text-slate-400">Department</span>
                  <span className="text-slate-300 font-semibold truncate block mt-0.5">{selectedInspect.departmentName}</span>
                </div>
                <div className="p-2.5 bg-slate-950 rounded border border-slate-850">
                  <span className="text-[9px] text-slate-500 block uppercase font-bold text-slate-400">Cost USD</span>
                  <span className="text-emerald-400 font-black truncate block mt-0.5">${selectedInspect.costUsd.toFixed(5)}</span>
                </div>
                <div className="p-2.5 bg-slate-950 rounded border border-slate-850">
                  <span className="text-[9px] text-slate-500 block uppercase font-bold text-slate-400">Latency</span>
                  <span className="text-indigo-400 font-black truncate block mt-0.5">{selectedInspect.latencyMs} ms</span>
                </div>
              </div>

              {/* Scanned results */}
              {selectedInspect.issuesTriggered.length > 0 && (
                <div className="p-3 bg-rose-950/20 border border-rose-900/30 rounded-lg flex items-center justify-between text-xs font-mono text-rose-400">
                  <span className="font-bold uppercase tracking-wider flex items-center gap-1.5">
                    <AlertOctagon className="w-4 h-4 animate-bounce" /> Leaks Mitigated:
                  </span>
                  <div className="flex gap-1">
                    {selectedInspect.issuesTriggered.map((issue, idx) => (
                      <span key={idx} className="bg-rose-950/60 text-rose-300 text-[10px] px-2 py-0.5 border border-rose-800/40 rounded">
                        {issue}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {/* Prompt Text details */}
              <div className="space-y-1.5">
                <span className="text-[10px] font-mono text-slate-500 font-bold uppercase block">Original Prompt Upload:</span>
                <div className="p-4 bg-slate-950/70 border border-slate-850 text-slate-300 rounded text-sm font-mono whitespace-pre-wrap max-h-40 overflow-y-auto">
                  {selectedInspect.promptText}
                </div>
              </div>

              {/* Response Text details */}
              <div className="space-y-1.5">
                <span className="text-[10px] font-mono text-slate-500 font-bold uppercase block">LLM Response / Refusal text:</span>
                <div className="p-4 bg-slate-950/70 border border-slate-850 text-slate-300 rounded text-sm font-mono whitespace-pre-wrap max-h-40 overflow-y-auto">
                  {selectedInspect.responseText}
                </div>
              </div>
            </div>

            <div className="p-4 bg-slate-950 border-t border-slate-850 text-right">
              <button
                onClick={() => setSelectedInspect(null)}
                className="px-4 py-2 bg-slate-800 text-slate-300 font-bold text-xs uppercase tracking-wider hover:bg-slate-700 rounded-lg transition-colors font-mono"
              >
                Close Audit Details
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
