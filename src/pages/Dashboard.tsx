import { useState, useEffect } from "react";
import {
  ShieldAlert,
  Activity,
  DollarSign,
  Clock,
  AlertTriangle,
  Fingerprint,
  FileCode2,
  Users,
} from "lucide-react";
import { useAuthStore } from "../store/useAuthStore";
import { api } from "../lib/axios";
import { cn } from "../lib/utils";

interface AnalyticsOverview {
  totalSpend: number;
  activeUsers: number;
  blockedRequests: number;
  piiEvents: number;
  spendTrend: { date: string; spend: number }[];
}

interface TelemetryLog {
  actionTaken: string;
  hasPii: boolean;
  hasSecrets: boolean;
  latencyMs: number;
}

export function Dashboard() {
  const user = useAuthStore((state) => state.user);
  const [overview, setOverview] = useState<AnalyticsOverview | null>(null);
  const [totalRequests, setTotalRequests] = useState(0);
  const [avgLatency, setAvgLatency] = useState(0);
  const [piiCount, setPiiCount] = useState(0);
  const [secretsCount, setSecretsCount] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [alerts, setAlerts] = useState<any[]>([]);

  useEffect(() => {
    const fetchData = async () => {
      try {
        const [overviewRes, telemetryRes, alertsRes] = await Promise.all([
          api.get("/analytics/overview"),
          api.get("/telemetry/logs?size=100"),
          api.get("/alerts"),
        ]);

        const ov: AnalyticsOverview = overviewRes.data.data || overviewRes.data;
        setOverview(ov);

        const logs: TelemetryLog[] = telemetryRes.data.data?.content || telemetryRes.data?.content || [];
        setTotalRequests(ov.activeUsers ? ov.activeUsers : logs.length);
        if (logs.length > 0) {
          const avg = logs.reduce((acc, l) => acc + (l.latencyMs || 0), 0) / logs.length;
          setAvgLatency(Math.round(avg));
        }
        setPiiCount(logs.filter((l) => l.hasPii).length);
        setSecretsCount(logs.filter((l) => l.hasSecrets).length);
        setAlerts(alertsRes.data.data || alertsRes.data || []);
      } catch (error) {
        console.error("Failed to fetch dashboard data", error);
      } finally {
        setIsLoading(false);
      }
    };

    fetchData();
  }, []);

  const statCards = [
    {
      title: "Requests",
      value: totalRequests.toLocaleString(),
      icon: Activity,
      color: "text-[var(--color-accent)]",
      bg: "bg-[var(--color-accent-subtle)]",
    },
    {
      title: "Blocked",
      value: (overview?.blockedRequests || 0).toLocaleString(),
      icon: ShieldAlert,
      color: "text-[var(--color-danger)]",
      bg: "bg-[var(--color-danger-subtle)]",
    },
    {
      title: "Spend",
      value: `$${(overview?.totalSpend || 0).toFixed(2)}`,
      icon: DollarSign,
      color: "text-[var(--color-warning)]",
      bg: "bg-[var(--color-warning-subtle)]",
    },
    {
      title: "Avg Latency",
      value: `${avgLatency}ms`,
      icon: Clock,
      color: "text-[var(--color-info)]",
      bg: "bg-[var(--color-info-subtle)]",
    },
  ];

  return (
    <div className="space-y-5">
      <div className="page-header">
        <h1>Overview</h1>
        <p>
          Welcome back, <span className="text-[var(--color-text-secondary)]">{user?.email}</span>
        </p>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
        {statCards.map((card) => {
          const Icon = card.icon;
          return (
            <div key={card.title} className="card p-4">
              <div className="flex items-center justify-between mb-3">
                <span className="text-[0.75rem] font-medium text-[var(--color-text-muted)]">
                  {card.title}
                </span>
                <div className={cn("w-7 h-7 rounded flex items-center justify-center", card.bg)}>
                  <Icon className={cn("w-3.5 h-3.5", card.color)} />
                </div>
              </div>
              {isLoading ? (
                <div className="h-7 w-20 bg-[var(--color-surface-raised)] rounded animate-pulse" />
              ) : (
                <span className="text-xl font-semibold text-[var(--color-text-primary)] tracking-tight">
                  {card.value}
                </span>
              )}
            </div>
          );
        })}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="card lg:col-span-2">
          <div className="card-header">
            <h3 className="text-[0.8125rem] font-semibold text-[var(--color-text-primary)]">
              Security Events
            </h3>
          </div>
          <div className="p-5">
            {isLoading ? (
              <div className="h-32 flex items-center justify-center">
                <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
              </div>
            ) : (
              <div className="grid grid-cols-3 gap-3">
                <div className="p-3 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
                  <div className="flex items-center gap-2 mb-2">
                    <Fingerprint className="w-3.5 h-3.5 text-[var(--color-danger)]" />
                    <span className="text-[0.6875rem] text-[var(--color-text-muted)]">PII Detected</span>
                  </div>
                  <span className="text-lg font-semibold text-[var(--color-text-primary)]">{piiCount}</span>
                </div>

                <div className="p-3 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
                  <div className="flex items-center gap-2 mb-2">
                    <FileCode2 className="w-3.5 h-3.5 text-[var(--color-warning)]" />
                    <span className="text-[0.6875rem] text-[var(--color-text-muted)]">Secrets Blocked</span>
                  </div>
                  <span className="text-lg font-semibold text-[var(--color-text-primary)]">{secretsCount}</span>
                </div>

                <div className="p-3 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
                  <div className="flex items-center gap-2 mb-2">
                    <Users className="w-3.5 h-3.5 text-[var(--color-info)]" />
                    <span className="text-[0.6875rem] text-[var(--color-text-muted)]">Active Users</span>
                  </div>
                  <span className="text-lg font-semibold text-[var(--color-text-primary)]">
                    {overview?.activeUsers || 0}
                  </span>
                </div>
              </div>
            )}
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="text-[0.8125rem] font-semibold text-[var(--color-text-primary)] flex items-center gap-1.5">
              <AlertTriangle className="w-3.5 h-3.5 text-[var(--color-warning)]" />
              Budget Alerts
            </h3>
          </div>
          <div className="p-5">
            {isLoading ? (
              <div className="h-32 flex items-center justify-center">
                <div className="w-5 h-5 border-2 border-[var(--color-warning)] border-t-transparent rounded-full animate-spin" />
              </div>
            ) : alerts.length === 0 ? (
              <div className="flex flex-col items-center justify-center h-32 text-center">
                <ShieldAlert className="w-8 h-8 mb-2 text-[var(--color-success)] opacity-40" />
                <p className="text-[0.75rem] text-[var(--color-text-muted)]">No alerts</p>
              </div>
            ) : (
              <div className="space-y-2 max-h-32 overflow-y-auto">
                {alerts.map((alert: any) => (
                  <div
                    key={alert.id}
                    className={cn(
                      "p-2.5 rounded border text-[0.75rem]",
                      alert.threshold >= 100
                        ? "bg-[var(--color-danger-subtle)] border-[var(--color-danger)]/20 text-[var(--color-danger)]"
                        : "bg-[var(--color-warning-subtle)] border-[var(--color-warning)]/20 text-[var(--color-warning)]"
                    )}
                  >
                    <p className="font-medium">{alert.departmentName}</p>
                    <p className="mt-0.5 text-[var(--color-text-muted)] text-[0.6875rem]">{alert.message}</p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
