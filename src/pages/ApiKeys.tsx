import React, { useState, useEffect } from "react";
import { Key, Plus, Copy, Trash2, ShieldAlert } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";

interface ApiKey {
  id: string;
  name: string;
  keyPrefix: string;
  rateLimitRpm: number;
  createdAt: string;
  tenantId: string;
}

export function ApiKeys() {
  const [keys, setKeys] = useState<ApiKey[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isCreating, setIsCreating] = useState(false);
  const [newKeyName, setNewKeyName] = useState("");
  const [createdRawKey, setCreatedRawKey] = useState<string | null>(null);

  const fetchKeys = async () => {
    try {
      const response = await api.get("/api-keys");
      setKeys(response.data.success ? response.data.data : Array.isArray(response.data) ? response.data : []);
    } catch (error) {
      toast.error("Failed to load API keys");
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchKeys();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newKeyName.trim()) return;
    setIsCreating(true);

    try {
      const response = await api.post("/api-keys", { name: newKeyName, rateLimitRpm: 60 });
      if (!response.data.success) {
        throw new Error(response.data.error?.message || "Failed to create API key");
      }
      const { apiKey, rawKey } = response.data.data;
      setCreatedRawKey(rawKey);
      setKeys([...keys, apiKey]);
      setNewKeyName("");
      toast.success("API key created");
    } catch (error) {
      toast.error("Failed to create API key");
    } finally {
      setIsCreating(false);
    }
  };

  const handleRevoke = async (id: string) => {
    if (!confirm("Revoke this key? Integrations using it will break immediately.")) return;
    try {
      const response = await api.delete(`/api-keys/${id}`);
      if (response.data && response.data.success === false) {
        throw new Error(response.data.error?.message || "Failed to revoke API key");
      }
      setKeys(keys.filter((k) => k.id !== id));
      toast.success("API key revoked");
    } catch (error: any) {
      toast.error(error.message || error.response?.data?.error?.message || "Failed to revoke API key");
    }
  };

  const copyToClipboard = (text: string) => {
    navigator.clipboard.writeText(text);
    toast.success("Copied to clipboard");
  };

  return (
    <div className="space-y-5">
      <div className="page-header">
        <h1>API Keys</h1>
        <p>Manage programmatic access to the gateway.</p>
      </div>

      {createdRawKey && (
        <div className="card p-4 border-[var(--color-success)]/20">
          <div className="flex items-start gap-2.5 mb-3">
            <ShieldAlert className="w-4 h-4 text-[var(--color-success)] mt-0.5" />
            <div>
              <h3 className="text-[0.8125rem] font-semibold text-[var(--color-success)]">Key created</h3>
              <p className="text-[0.75rem] text-[var(--color-text-muted)] mt-0.5">
                Copy this key now. It will not be shown again.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <code className="bg-[var(--color-surface-raised)] text-[var(--color-success)] px-3 py-1.5 rounded text-[0.75rem] border border-[var(--color-border-subtle)] flex-1 font-mono break-all">
              {createdRawKey}
            </code>
            <button onClick={() => copyToClipboard(createdRawKey)} className="btn-primary btn-sm whitespace-nowrap">
              <Copy className="w-3 h-3" /> Copy
            </button>
            <button onClick={() => setCreatedRawKey(null)} className="btn-secondary btn-sm whitespace-nowrap">
              Done
            </button>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="md:col-span-1">
          <form onSubmit={handleCreate} className="card p-4 sticky top-20">
            <h3 className="text-[0.8125rem] font-semibold text-[var(--color-text-primary)] mb-3">Create Key</h3>
            <div className="space-y-3">
              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">Name</label>
                <input
                  type="text"
                  required
                  value={newKeyName}
                  onChange={(e) => setNewKeyName(e.target.value)}
                  placeholder="e.g. Production Service"
                  className="input-field"
                />
              </div>
              <button type="submit" disabled={isCreating} className="btn-primary w-full">
                <Plus className="w-3.5 h-3.5" /> Generate
              </button>
            </div>
          </form>
        </div>

        <div className="md:col-span-2">
          <div className="card h-full">
            <div className="card-header">
              <h3 className="text-[0.8125rem] font-semibold text-[var(--color-text-primary)]">Active Keys</h3>
            </div>

            {isLoading ? (
              <div className="h-48 flex items-center justify-center">
                <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
              </div>
            ) : keys.length === 0 ? (
              <div className="flex flex-col items-center justify-center py-12">
                <Key className="w-8 h-8 mb-3 text-[var(--color-text-muted)] opacity-30" />
                <p className="text-[0.75rem] text-[var(--color-text-muted)]">No API keys</p>
                <p className="text-[0.6875rem] text-[var(--color-text-muted)] mt-0.5 opacity-60">Create one to get started</p>
              </div>
            ) : (
              <div>
                {keys.map((key) => (
                  <div key={key.id} className="flex items-center justify-between px-4 py-3 border-b border-[var(--color-border-subtle)] last:border-b-0 hover:bg-[var(--color-surface-raised)] transition-colors">
                    <div className="flex items-center gap-3">
                      <div className="w-8 h-8 rounded bg-[var(--color-accent-subtle)] flex items-center justify-center text-[var(--color-accent)]">
                        <Key className="w-3.5 h-3.5" />
                      </div>
                      <div>
                        <h4 className="text-[0.8125rem] font-medium text-[var(--color-text-primary)]">{key.name}</h4>
                        <div className="flex items-center gap-2 mt-0.5 text-[0.6875rem] text-[var(--color-text-muted)]">
                          <code className="bg-[var(--color-surface-raised)] px-1.5 rounded font-mono border border-[var(--color-border-subtle)]">
                            aegis_{key.keyPrefix}...
                          </code>
                          <span>{key.rateLimitRpm} req/min</span>
                          <span>{new Date(key.createdAt).toLocaleDateString()}</span>
                        </div>
                      </div>
                    </div>
                    <button
                      onClick={() => handleRevoke(key.id)}
                      className="p-1.5 text-[var(--color-text-muted)] hover:text-[var(--color-danger)] hover:bg-[var(--color-surface-raised)] rounded transition-colors"
                      title="Revoke"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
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
