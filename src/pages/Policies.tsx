import React, { useState, useEffect } from "react";
import { Shield, ShieldAlert, FileCode2, MessagesSquare, CheckCircle2, Power, Trash2 } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";
import { cn } from "../lib/utils";

interface Policy {
  id: string;
  name: string;
  category: "SECRET_SCAN" | "PII_SCAN" | "PROMPT_INJECTION" | "TOXICITY" | "KEYWORD_FILTER" | "MODEL_BLOCKLIST" | "CUSTOM";
  action: "ALLOW" | "BLOCK" | "MASK" | "WARN" | "AUDIT";
  severity: "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";
  isActive: boolean;
  rules: string[];
  tenantId: string;
  description?: string;
}

const TYPE_ICONS: Record<string, React.ReactNode> = {
  SECRET_SCAN: <FileCode2 className="w-3.5 h-3.5 text-[var(--color-warning)]" />,
  PII_SCAN: <ShieldAlert className="w-3.5 h-3.5 text-[var(--color-success)]" />,
  PROMPT_INJECTION: <ShieldAlert className="w-3.5 h-3.5 text-[var(--color-danger)]" />,
  TOXICITY: <ShieldAlert className="w-3.5 h-3.5 text-[var(--color-info)]" />,
  KEYWORD_FILTER: <FileCode2 className="w-3.5 h-3.5 text-[var(--color-info)]" />,
  MODEL_BLOCKLIST: <MessagesSquare className="w-3.5 h-3.5 text-[var(--color-info)]" />,
  CUSTOM: <FileCode2 className="w-3.5 h-3.5 text-[var(--color-text-muted)]" />,
};

const TYPE_LABELS: Record<string, string> = {
  SECRET_SCAN: "Secret Scan",
  PII_SCAN: "PII Scan",
  PROMPT_INJECTION: "Prompt Injection",
  TOXICITY: "Toxicity",
  KEYWORD_FILTER: "Keyword Filter",
  MODEL_BLOCKLIST: "Model Blocklist",
  CUSTOM: "Custom",
};

const TYPE_DESCRIPTIONS: Record<string, string> = {
  SECRET_SCAN: "Detects API keys, tokens, and credentials",
  PII_SCAN: "Detects personally identifiable information",
  PROMPT_INJECTION: "Detects prompt injection attempts",
  TOXICITY: "Detects toxic or harmful content",
  KEYWORD_FILTER: "Filters specific keywords",
  MODEL_BLOCKLIST: "Blocks restricted AI models",
  CUSTOM: "Custom security rule",
};

export function Policies() {
  const [policies, setPolicies] = useState<Policy[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  const fetchPolicies = async () => {
    try {
      const response = await api.get("/policies");
      setPolicies(
        response.data.success
          ? response.data.data
          : Array.isArray(response.data)
          ? response.data
          : []
      );
    } catch (error) {
      toast.error("Failed to load policies");
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchPolicies();
  }, []);

  const togglePolicy = async (policy: Policy) => {
    try {
      const response = await api.patch(`/policies/${policy.id}/toggle`);
      if (!response.data.success) {
        throw new Error(response.data.error?.message || "Failed to toggle policy");
      }
      setPolicies(policies.map((p) => (p.id === policy.id ? response.data.data : p)));
      toast.success(`Policy ${policy.isActive ? "disabled" : "enabled"}`);
    } catch (error) {
      toast.error("Failed to toggle policy");
    }
  };

  const deletePolicy = async (id: string) => {
    if (!confirm("Are you sure you want to delete this policy?")) return;
    try {
      const response = await api.delete(`/policies/${id}`);
      if (response.data && response.data.success === false) {
        throw new Error(response.data.error?.message || "Failed to delete policy");
      }
      setPolicies(policies.filter((p) => p.id !== id));
      toast.success("Policy deleted");
    } catch (error: any) {
      toast.error(error.message || error.response?.data?.error?.message || "Failed to delete policy");
    }
  };

  return (
    <div className="space-y-5">
      <div className="page-header">
        <h1>Policies</h1>
        <p>Manage rules for PII redaction, secret scanning, and model restrictions.</p>
      </div>

      <div className="card">
        {isLoading ? (
          <div className="h-48 flex items-center justify-center">
            <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
          </div>
        ) : policies.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-16">
            <Shield className="w-8 h-8 mb-3 text-[var(--color-text-muted)] opacity-30" />
            <h3 className="text-[0.875rem] font-medium text-[var(--color-text-secondary)]">
              No policies
            </h3>
            <p className="text-[0.75rem] text-[var(--color-text-muted)] mt-1">
              Configure security rules to get started
            </p>
          </div>
        ) : (
          <div className="table-wrapper">
            <table className="table">
              <thead>
                <tr>
                  <th>Status</th>
                  <th>Policy</th>
                  <th>Type</th>
                  <th>Action</th>
                  <th>Rules</th>
                  <th className="text-right">Manage</th>
                </tr>
              </thead>
              <tbody>
                {policies.map((policy) => (
                  <tr key={policy.id}>
                    <td>
                      <button
                        onClick={() => togglePolicy(policy)}
                        className={cn(
                          "flex items-center gap-1.5 px-2 py-0.5 rounded-full text-[0.6875rem] font-medium transition-colors border",
                          policy.isActive
                            ? "bg-[var(--color-success-subtle)] text-[var(--color-success)] border-transparent"
                            : "bg-[var(--color-surface-raised)] text-[var(--color-text-muted)] border-[var(--color-border-subtle)]"
                        )}
                      >
                        {policy.isActive ? (
                          <CheckCircle2 className="w-2.5 h-2.5" />
                        ) : (
                          <Power className="w-2.5 h-2.5" />
                        )}
                        {policy.isActive ? "Active" : "Off"}
                      </button>
                    </td>
                    <td>
                      <div className="font-medium text-[var(--color-text-primary)] text-[0.8125rem]">
                        {policy.name}
                      </div>
                      <div className="text-[0.6875rem] text-[var(--color-text-muted)] mt-0.5">
                        {TYPE_DESCRIPTIONS[policy.category]}
                      </div>
                    </td>
                    <td>
                      <div className="flex items-center gap-1.5 text-[0.75rem] text-[var(--color-text-secondary)]">
                        {TYPE_ICONS[policy.category] || <Shield className="w-3.5 h-3.5 text-[var(--color-text-muted)]" />}
                        {TYPE_LABELS[policy.category] || policy.category}
                      </div>
                    </td>
                    <td>
                      <span
                        className={cn(
                          "text-[0.6875rem] font-medium px-1.5 py-0.5 rounded",
                          policy.action === "BLOCK"
                            ? "bg-[var(--color-danger-subtle)] text-[var(--color-danger)]"
                            : policy.action === "MASK"
                            ? "bg-[var(--color-accent-subtle)] text-[var(--color-accent)]"
                            : "bg-[var(--color-success-subtle)] text-[var(--color-success)]"
                        )}
                      >
                        {policy.action}
                      </span>
                    </td>
                    <td>
                      <div className="flex flex-wrap gap-1 max-w-[200px]">
                        {(Array.isArray(policy.rules) ? policy.rules.slice(0, 3) : []).map((rule: any, idx: number) => (
                          <span
                            key={idx}
                            className="text-[0.625rem] bg-[var(--color-surface-raised)] text-[var(--color-text-muted)] px-1.5 py-0.5 rounded border border-[var(--color-border-subtle)] mono"
                          >
                            {typeof rule === "string" ? rule : JSON.stringify(rule)}
                          </span>
                        ))}
                        {Array.isArray(policy.rules) && policy.rules.length > 3 && (
                          <span className="text-[0.625rem] text-[var(--color-text-muted)]">
                            +{policy.rules.length - 3}
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="text-right">
                      <button
                        onClick={() => deletePolicy(policy.id)}
                        className="p-1.5 text-[var(--color-text-muted)] hover:text-[var(--color-danger)] hover:bg-[var(--color-surface-raised)] rounded transition-colors"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
