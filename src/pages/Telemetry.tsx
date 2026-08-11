import { useState, useEffect } from "react";
import { Activity, Clock, DollarSign, RefreshCw } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";
import { cn } from "../lib/utils";
import { format } from "date-fns";

interface Log {
  id: string;
  provider: string;
  model: string;
  promptText: string;
  responseText: string;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  costUsd: number;
  latencyMs: number;
  actionTaken: "ALLOW" | "BLOCK" | "MASK";
  hasPii: boolean;
  hasSecrets: boolean;
  issuesTriggered: string[];
  timestamp: string;
  userEmail: string;
  departmentName: string;
}

const PAGE_SIZE = 20;

export function Telemetry() {
  const [allLogs, setAllLogs] = useState<Log[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [page, setPage] = useState(0);

  const fetchLogs = async () => {
    setIsLoading(true);
    try {
      const response = await api.get("/telemetry/logs?size=200");
      const logs: Log[] = response.data.data?.content || response.data?.content || [];
      setAllLogs(logs);
      setPage(0);
    } catch (error) {
      toast.error("Failed to load telemetry logs");
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchLogs();
  }, []);

  const totalPages = Math.ceil(allLogs.length / PAGE_SIZE);
  const logs = allLogs.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div className="page-header mb-0">
          <h1>Telemetry</h1>
          <p>Gateway traffic and security intervention log.</p>
        </div>
        <button onClick={fetchLogs} className="btn-secondary">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
        <div className="card p-3">
          <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider mb-1">Total</p>
          <p className="text-lg font-semibold text-[var(--color-text-primary)] mono">{allLogs.length}</p>
        </div>
        <div className="card p-3">
          <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider mb-1">Blocked</p>
          <p className="text-lg font-semibold text-[var(--color-danger)] mono">
            {allLogs.filter((l) => l.actionTaken === "BLOCK").length}
          </p>
        </div>
        <div className="card p-3">
          <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider mb-1">PII Events</p>
          <p className="text-lg font-semibold text-[var(--color-warning)] mono">
            {allLogs.filter((l) => l.hasPii).length}
          </p>
        </div>
        <div className="card p-3">
          <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider mb-1">Cost</p>
          <p className="text-lg font-semibold text-[var(--color-success)] mono">
            ${allLogs.reduce((acc, l) => acc + l.costUsd, 0).toFixed(4)}
          </p>
        </div>
      </div>

      <div className="card">
        {isLoading && allLogs.length === 0 ? (
          <div className="h-48 flex items-center justify-center">
            <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
          </div>
        ) : allLogs.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-16">
            <Activity className="w-8 h-8 mb-3 text-[var(--color-text-muted)] opacity-30" />
            <h3 className="text-[0.875rem] font-medium text-[var(--color-text-secondary)]">No data</h3>
            <p className="text-[0.75rem] text-[var(--color-text-muted)] mt-1">No requests routed yet</p>
          </div>
        ) : (
          <>
            <div className="table-wrapper">
              <table className="table">
                <thead>
                  <tr>
                    <th>Timestamp</th>
                    <th>Model</th>
                    <th>Department</th>
                    <th>Action</th>
                    <th>Security</th>
                    <th>Performance</th>
                    <th className="text-right">Cost</th>
                  </tr>
                </thead>
                <tbody>
                  {logs.map((log) => (
                    <tr key={log.id}>
                      <td className="whitespace-nowrap">
                        {format(new Date(log.timestamp), "MMM d, HH:mm:ss")}
                      </td>
                      <td>
                        <div className="font-medium text-[var(--color-text-primary)] text-[0.8125rem]">{log.model}</div>
                        <div className="text-[0.625rem] text-[var(--color-text-muted)] uppercase">{log.provider}</div>
                      </td>
                      <td className="text-[0.75rem]">{log.departmentName}</td>
                      <td>
                        <span className={cn(
                          "text-[0.6875rem] font-medium px-1.5 py-0.5 rounded",
                          log.actionTaken === "BLOCK" ? "bg-[var(--color-danger-subtle)] text-[var(--color-danger)]" :
                          log.actionTaken === "MASK" ? "bg-[var(--color-accent-subtle)] text-[var(--color-accent)]" :
                          "bg-[var(--color-success-subtle)] text-[var(--color-success)]"
                        )}>
                          {log.actionTaken}
                        </span>
                      </td>
                      <td>
                        <div className="flex flex-wrap gap-1">
                          {log.hasPii && <span className="bg-[var(--color-success-subtle)] text-[var(--color-success)] text-[0.625rem] px-1.5 py-0.5 rounded">PII</span>}
                          {log.hasSecrets && <span className="bg-[var(--color-warning-subtle)] text-[var(--color-warning)] text-[0.625rem] px-1.5 py-0.5 rounded">SECRET</span>}
                          {!log.hasPii && !log.hasSecrets && <span className="text-[var(--color-text-muted)] text-[0.75rem]">-</span>}
                        </div>
                        {log.issuesTriggered.length > 0 && (
                          <div className="text-[0.625rem] text-[var(--color-text-muted)] mt-0.5 max-w-[180px] truncate" title={log.issuesTriggered.join(", ")}>
                            {log.issuesTriggered[0]} {log.issuesTriggered.length > 1 && `+${log.issuesTriggered.length - 1}`}
                          </div>
                        )}
                      </td>
                      <td>
                        <div className="flex items-center gap-1 text-[0.75rem] text-[var(--color-text-secondary)] mono">
                          <Clock className="w-2.5 h-2.5 text-[var(--color-text-muted)]" /> {log.latencyMs}ms
                        </div>
                        <div className="text-[0.625rem] text-[var(--color-text-muted)] mt-0.5 mono">{log.totalTokens} tok</div>
                      </td>
                      <td className="text-right">
                        <span className="text-[0.75rem] text-[var(--color-warning)] mono">${log.costUsd.toFixed(6)}</span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {totalPages > 1 && (
              <div className="px-4 py-3 border-t border-[var(--color-border-subtle)] flex items-center justify-between">
                <p className="text-[0.75rem] text-[var(--color-text-muted)]">
                  Page {page + 1} of {totalPages} ({allLogs.length} records)
                </p>
                <div className="flex gap-1.5">
                  <button onClick={() => setPage(Math.max(0, page - 1))} disabled={page === 0} className="btn-secondary btn-xs">
                    Previous
                  </button>
                  <button onClick={() => setPage(Math.min(totalPages - 1, page + 1))} disabled={page === totalPages - 1} className="btn-secondary btn-xs">
                    Next
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
