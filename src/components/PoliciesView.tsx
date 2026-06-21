import React, { useState } from "react";
import axios from "axios";
import { 
  GitMerge, 
  Plus, 
  ShieldCheck, 
  ShieldAlert, 
  ToggleLeft, 
  ToggleRight, 
  Edit3, 
  Trash2, 
  AlertTriangle,
  Info,
  X,
  Layers,
  Settings,
  Sliders,
  CheckCircle2
} from "lucide-react";
import { Policy, PolicyType, PolicyAction, UserRole } from "../types.js";

interface PoliciesViewProps {
  policies: Policy[];
  token: string | null;
  role: UserRole;
  onRefresh: () => void;
}

export default function PoliciesView({ policies, token, role, onRefresh }: PoliciesViewProps) {
  const [showAddModal, setShowAddModal] = useState(false);
  const [showEditModal, setShowEditModal] = useState<Policy | null>(null);

  const [name, setName] = useState("");
  const [type, setType] = useState<PolicyType>(PolicyType.PII_SCAN);
  const [action, setAction] = useState<PolicyAction>(PolicyAction.MASK);
  const [active, setActive] = useState(true);
  const [rulesString, setRulesString] = useState("");

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const canManage = role === UserRole.ADMIN || role === UserRole.SECURITY_AUDITOR;

  const handleAddSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !rulesString.trim()) return;

    setLoading(true);
    setError(null);

    const rules = rulesString.split(",").map(r => r.trim()).filter(Boolean);

    try {
      await axios.post(
        "/api/policies",
        {
          name: name.trim(),
          type,
          action,
          active,
          rules
        },
        {
          headers: { Authorization: `Bearer ${token}` }
        }
      );

      setName("");
      setType(PolicyType.PII_SCAN);
      setAction(PolicyAction.MASK);
      setActive(true);
      setRulesString("");
      setShowAddModal(false);
      onRefresh();
    } catch (err: any) {
      console.error(err);
      setError(err.response?.data?.message || "Failed to make custom governance policy");
    } finally {
      setLoading(false);
    }
  };

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!showEditModal) return;

    setLoading(true);
    setError(null);

    const rules = rulesString.split(",").map(r => r.trim()).filter(Boolean);

    try {
      await axios.put(
        `/api/policies/${showEditModal.id}`,
        {
          name: name.trim() || undefined,
          action: action || undefined,
          active: active !== undefined ? active : undefined,
          rules: rules.length > 0 ? rules : undefined
        },
        {
          headers: { Authorization: `Bearer ${token}` }
        }
      );

      setName("");
      setRulesString("");
      setShowEditModal(null);
      onRefresh();
    } catch (err: any) {
      console.error(err);
      setError(err.response?.data?.message || "Failed to edit policy");
    } finally {
      setLoading(false);
    }
  };

  const handleToggleActive = async (policy: Policy) => {
    if (!canManage) return;
    try {
      await axios.put(
        `/api/policies/${policy.id}`,
        {
          active: !policy.active
        },
        {
          headers: { Authorization: `Bearer ${token}` }
        }
      );
      onRefresh();
    } catch (err) {
      console.error("Failed to alter policy active status", err);
    }
  };

  const handleDelete = async (id: string) => {
    if (!canManage) return;
    if (!window.confirm("Confirm: Delete this security active policy?")) return;

    try {
      await axios.delete(`/api/policies/${id}`, {
        headers: { Authorization: `Bearer ${token}` }
      });
      onRefresh();
    } catch (err: any) {
      console.error(err);
      alert(err.response?.data?.message || "Failed to delete policy");
    }
  };

  const openEdit = (policy: Policy) => {
    setShowEditModal(policy);
    setName(policy.name);
    setAction(policy.action);
    setActive(policy.active);
    setRulesString(policy.rules.join(", "));
  };

  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <GitMerge className="text-cyan-400 w-5 h-5" />
            Governance Security Policies
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Instantly intercept model calls. Configure scanners to redact secrets, mask credit/phone lines, or outright block restricted models.
          </p>
        </div>

        {canManage && (
          <button
            onClick={() => {
              setShowAddModal(true);
              setName("");
              setRulesString("");
              setError(null);
            }}
            id="btn-add-policy"
            className="px-4 py-2.5 bg-gradient-to-r from-cyan-500 to-indigo-600 text-white font-bold text-xs uppercase tracking-wider rounded-lg flex items-center gap-2 hover:from-cyan-400 hover:to-indigo-500 shadow-lg shadow-cyan-500/10 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>Create Policy</span>
          </button>
        )}
      </div>

      {/* Policies List Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        {policies.map((pol) => {
          return (
            <div key={pol.id} className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-lg p-5 flex flex-col justify-between space-y-4">
              <div>
                <div className="flex justify-between items-start">
                  <div className="space-y-1">
                    <div className="flex items-center gap-2">
                      <span className="inline-block bg-slate-950 px-2 py-0.5 rounded text-[9px] font-mono font-bold text-cyan-400 border border-slate-850 uppercase">
                        {pol.type.replace("_", " ")}
                      </span>
                      <span className={`inline-block px-2 py-0.5 rounded text-[9px] font-mono font-bold border ${
                        pol.action === PolicyAction.BLOCK 
                          ? "bg-rose-950/40 text-rose-400 border-rose-900/40" 
                          : pol.action === PolicyAction.MASK
                            ? "bg-amber-950/40 text-amber-400 border-amber-900/40"
                            : "bg-emerald-900/30 text-emerald-400 border-emerald-800/45"
                      } uppercase`}>
                        {pol.action} Action
                      </span>
                    </div>

                    <h3 className="text-base font-extrabold text-slate-200 mt-2 truncate">{pol.name}</h3>
                  </div>

                  <div className="flex items-center gap-2">
                    {/* Toggle Slider */}
                    <button
                      onClick={() => handleToggleActive(pol)}
                      disabled={!canManage}
                      className={`p-0.5 rounded-full transition-colors duration-200 ${
                        pol.active ? "text-emerald-400 hover:text-emerald-300" : "text-slate-600 hover:text-slate-500"
                      } ${!canManage ? "cursor-not-allowed" : "cursor-pointer"}`}
                    >
                      {pol.active ? (
                        <ToggleRight className="w-9 h-9" />
                      ) : (
                        <ToggleLeft className="w-9 h-9" />
                      )}
                    </button>
                  </div>
                </div>

                {/* Rules Checklist Box */}
                <div className="mt-4 p-3 bg-slate-950 border border-slate-850/60 rounded-lg space-y-1.5">
                  <span className="text-[10px] font-bold text-slate-500 uppercase tracking-wider font-mono block">Enforced Scanning Tokens:</span>
                  <div className="flex flex-wrap gap-1.5 pt-1">
                    {pol.rules.map((rule, idx) => (
                      <span key={idx} className="bg-slate-900 border border-slate-800 text-[11px] font-mono text-slate-300 px-2 py-0.5 rounded">
                        ✓ {rule}
                      </span>
                    ))}
                  </div>
                </div>
              </div>

              {/* Bottom Actions card row */}
              {canManage && (
                <div className="pt-4 border-t border-slate-850 flex justify-end gap-2 text-xs">
                  <button
                    onClick={() => openEdit(pol)}
                    className="px-3 py-1.5 bg-slate-800 border border-slate-750/30 text-slate-300 rounded font-semibold hover:bg-slate-700 transition-colors flex items-center gap-1 font-mono hover:text-white"
                  >
                    <Edit3 className="w-3 h-3" /> Config
                  </button>
                  <button
                    onClick={() => handleDelete(pol.id)}
                    className="px-3 py-1.5 bg-slate-800 border border-transparent text-slate-400 rounded hover:bg-rose-950 hover:text-rose-400 transition-colors flex items-center gap-1 font-mono"
                  >
                    <Trash2 className="w-3 h-3" /> Remove
                  </button>
                </div>
              )}
            </div>
          );
        })}

        {policies.length === 0 && (
          <div className="col-span-full bg-slate-900 border border-slate-800 p-8 rounded-xl text-center space-y-3 font-mono">
            <Sliders className="mx-auto w-8 h-8 text-slate-600" />
            <div>
              <p className="text-sm font-semibold text-slate-300">No policies configured</p>
              <p className="text-xs text-slate-500 mt-1">Add a security policy rule to scanner-track outbound AI messages.</p>
            </div>
          </div>
        )}
      </div>

      {/* Add Policy Modal */}
      {showAddModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-xl max-w-md w-full shadow-2xl overflow-hidden animate-slideUp">
            <div className="p-5 bg-slate-950 border-b border-slate-850 flex justify-between items-center">
              <h3 className="font-bold text-slate-200 text-sm uppercase tracking-wider font-mono">Create Policy Rule</h3>
              <button onClick={() => setShowAddModal(false)} className="text-slate-400 hover:text-white transition-colors">
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleAddSubmit} className="p-5 space-y-4">
              {error && (
                <div className="p-3 bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs font-mono rounded">
                  {error}
                </div>
              )}

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Policy Name</label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Personal Credit Masker"
                  required
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-medium"
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Scanner Type</label>
                  <select
                    value={type}
                    onChange={(e) => setType(e.target.value as PolicyType)}
                    className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500"
                  >
                    <option value={PolicyType.PII_SCAN}>PII Scan</option>
                    <option value={PolicyType.SECRET_SCAN}>Secret Scan</option>
                    <option value={PolicyType.MODEL_BLOCKLIST}>Model Blocklist</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Default Action</label>
                  <select
                    value={action}
                    onChange={(e) => setAction(e.target.value as PolicyAction)}
                    className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500"
                  >
                    <option value={PolicyAction.MASK}>Redact (MASK)</option>
                    <option value={PolicyAction.BLOCK}>Reject (BLOCK)</option>
                    <option value={PolicyAction.ALLOW}>Accept (ALLOW)</option>
                  </select>
                </div>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">
                  Rules and Keywords (Comma Split)
                </label>
                <textarea
                  value={rulesString}
                  onChange={(e) => setRulesString(e.target.value)}
                  placeholder="e.g. Email, Phone, Credit Card, AWS Keys, deepseek-r1"
                  required
                  rows={2}
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-mono resize-none"
                />
                <span className="text-[10px] text-slate-500">Provide comma-separated matching tags applied to filters.</span>
              </div>

              <div className="pt-4 flex gap-3 border-t border-slate-850">
                <button
                  type="button"
                  onClick={() => setShowAddModal(false)}
                  className="flex-1 py-2 bg-slate-800 text-slate-300 font-bold text-xs uppercase tracking-wider hover:bg-slate-700 rounded-lg transition-colors font-mono"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={loading}
                  className="flex-1 py-2 bg-gradient-to-r from-cyan-500 to-indigo-600 hover:from-cyan-400 hover:to-indigo-500 text-white font-bold text-xs uppercase tracking-wider rounded-lg transition-all font-mono"
                >
                  {loading ? "Creating..." : "Apply Policy"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Edit Policy Modal */}
      {showEditModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-xl max-w-md w-full shadow-2xl overflow-hidden animate-slideUp">
            <div className="p-5 bg-slate-950 border-b border-slate-850 flex justify-between items-center">
              <h3 className="font-bold text-slate-200 text-sm uppercase tracking-wider font-mono">Adjust Policy Configuration</h3>
              <button onClick={() => setShowEditModal(null)} className="text-slate-400 hover:text-white transition-colors">
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleEditSubmit} className="p-5 space-y-4">
              {error && (
                <div className="p-3 bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs font-mono rounded">
                  {error}
                </div>
              )}

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Policy Name</label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder={showEditModal.name}
                  required
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-medium"
                />
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Action Code</label>
                <select
                  value={action}
                  onChange={(e) => setAction(e.target.value as PolicyAction)}
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500"
                >
                  <option value={PolicyAction.MASK}>Redact (MASK)</option>
                  <option value={PolicyAction.BLOCK}>Reject (BLOCK)</option>
                  <option value={PolicyAction.ALLOW}>Accept (ALLOW)</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Tokens split</label>
                <textarea
                  value={rulesString}
                  onChange={(e) => setRulesString(e.target.value)}
                  required
                  rows={2}
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-mono resize-none"
                />
              </div>

              <div className="pt-4 flex gap-3 border-t border-slate-850">
                <button
                  type="button"
                  onClick={() => setShowEditModal(null)}
                  className="flex-1 py-2 bg-slate-800 text-slate-300 font-bold text-xs uppercase tracking-wider hover:bg-slate-700 rounded-lg transition-colors font-mono"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={loading}
                  className="flex-1 py-2 bg-gradient-to-r from-cyan-500 to-indigo-600 hover:from-cyan-400 hover:to-indigo-500 text-white font-bold text-xs uppercase tracking-wider rounded-lg transition-all font-mono"
                >
                  {loading ? "Saving..." : "Apply Adjustment"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
