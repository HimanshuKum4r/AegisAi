import React, { useState } from "react";
import axios from "axios";
import { 
  Building2, 
  Plus, 
  Edit3, 
  Trash2, 
  AlertTriangle, 
  DollarSign, 
  Info,
  Layers,
  X,
  Check
} from "lucide-react";
import { Department, UserRole } from "../types.js";

interface DepartmentsViewProps {
  departments: Department[];
  token: string | null;
  role: UserRole;
  onRefresh: () => void;
  departmentSpends: Record<string, number>;
}

export default function DepartmentsView({ departments, token, role, onRefresh, departmentSpends }: DepartmentsViewProps) {
  const [showAddModal, setShowAddModal] = useState(false);
  const [showEditModal, setShowEditModal] = useState<Department | null>(null);
  
  const [name, setName] = useState("");
  const [budgetLimit, setBudgetLimit] = useState("");
  
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const canManage = role === UserRole.ADMIN;
  const canEditLimit = canManage || role === UserRole.FINANCE;

  const handleAddSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !budgetLimit) return;

    setLoading(true);
    setError(null);

    try {
      await axios.post(
        "/api/departments",
        {
          name: name.trim(),
          budgetLimit: parseFloat(budgetLimit)
        },
        {
          headers: { Authorization: `Bearer ${token}` }
        }
      );
      
      setName("");
      setBudgetLimit("");
      setShowAddModal(false);
      onRefresh();
    } catch (err: any) {
      console.error(err);
      setError(err.response?.data?.message || "Failed to create department");
    } finally {
      setLoading(false);
    }
  };

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!showEditModal) return;

    setLoading(true);
    setError(null);

    try {
      await axios.put(
        `/api/departments/${showEditModal.id}`,
        {
          name: name.trim() || undefined,
          budgetLimit: budgetLimit ? parseFloat(budgetLimit) : undefined
        },
        {
          headers: { Authorization: `Bearer ${token}` }
        }
      );

      setName("");
      setBudgetLimit("");
      setShowEditModal(null);
      onRefresh();
    } catch (err: any) {
      console.error(err);
      setError(err.response?.data?.message || "Failed to edit department limits");
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async (id: string) => {
    if (!window.confirm("Are you sure you want to delete this department?")) return;

    try {
      await axios.delete(`/api/departments/${id}`, {
        headers: { Authorization: `Bearer ${token}` }
      });
      onRefresh();
    } catch (err: any) {
      console.error(err);
      alert(err.response?.data?.message || "Failed to delete department");
    }
  };

  const openEdit = (dept: Department) => {
    setShowEditModal(dept);
    setName(dept.name);
    setBudgetLimit(dept.budgetLimit.toString());
  };

  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <Building2 className="text-cyan-400 w-5 h-5" />
            Corporate Departments
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Establish legal budgets per operational business unit. Exceeding budgets triggers automatic prompt gateway locks.
          </p>
        </div>

        {canManage && (
          <button
            onClick={() => {
              setShowAddModal(true);
              setName("");
              setBudgetLimit("");
              setError(null);
            }}
            id="btn-add-dept"
            className="px-4 py-2.5 bg-gradient-to-r from-cyan-500 to-indigo-600 text-white font-bold text-xs uppercase tracking-wider rounded-lg flex items-center gap-2 hover:from-cyan-400 hover:to-indigo-500 shadow-lg shadow-cyan-500/10 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>Add Department</span>
          </button>
        )}
      </div>

      {/* Grid of departments */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
        {departments.map((dept) => {
          const spend = departmentSpends[dept.id] || 0;
          const percentage = dept.budgetLimit > 0 ? (spend / dept.budgetLimit) * 100 : 0;
          const isOverWarn = percentage >= 80 && percentage < 100;
          const isOverLimit = percentage >= 100;

          return (
            <div key={dept.id} className="bg-slate-900 border border-slate-800 p-5 rounded-xl flex flex-col justify-between shadow-md relative overflow-hidden group">
              <div className="absolute top-0 right-0 p-3 flex gap-1.5 opacity-90">
                {canEditLimit && (
                  <button
                    onClick={() => openEdit(dept)}
                    className="p-1 px-1.5 bg-slate-800 hover:bg-slate-700 rounded text-slate-400 hover:text-white transition-colors"
                    title="Edit limits"
                  >
                    <Edit3 className="w-3.5 h-3.5" />
                  </button>
                )}
                {canManage && (
                  <button
                    onClick={() => handleDelete(dept.id)}
                    className="p-1 px-1.5 bg-slate-800 hover:bg-rose-950 text-slate-400 hover:text-rose-400 rounded transition-colors"
                    title="Delete"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>

              <div>
                <span className="inline-block bg-slate-950 font-mono text-[9px] font-bold text-slate-500 rounded px-2 py-0.5 border border-slate-850">
                  ID: {dept.id}
                </span>

                <h3 className="text-base font-bold text-slate-200 mt-2 truncate pr-16">{dept.name}</h3>

                {/* Micro Spend Progress Indicators */}
                <div className="mt-5 space-y-2">
                  <div className="flex justify-between items-baseline font-mono text-xs">
                    <span className="text-slate-500 font-medium">Aggregated Spend</span>
                    <span className="text-slate-200 font-extrabold flex items-center">
                      <DollarSign className="w-3 h-3 text-cyan-400" />
                      {spend.toFixed(2)}
                      <span className="text-slate-500 font-medium ml-1">/ ${dept.budgetLimit}</span>
                    </span>
                  </div>

                  {/* Micro Progress Bar */}
                  <div className="w-full bg-slate-950 rounded-full h-2 overflow-hidden border border-slate-850">
                    <div 
                      className={`h-full transition-all duration-300 rounded-full ${
                        isOverLimit 
                          ? "bg-rose-500 animate-pulse" 
                          : isOverWarn 
                            ? "bg-amber-400" 
                            : "bg-cyan-400"
                      }`}
                      style={{ width: `${Math.min(percentage, 100)}%` }}
                    />
                  </div>

                  <div className="flex justify-between items-center text-[10px] font-mono font-bold">
                    <span className="text-slate-500">Utilization: {percentage.toFixed(1)}%</span>
                    {isOverLimit ? (
                      <span className="text-rose-400 uppercase tracking-wide flex items-center gap-1">
                        <AlertTriangle className="w-3 h-3 text-rose-500 animate-bounce" /> Fully Blocked
                      </span>
                    ) : isOverWarn ? (
                      <span className="text-amber-400 uppercase tracking-wide flex items-center gap-1">
                        <AlertTriangle className="w-3 h-3 text-amber-500" /> Warn warning (80%)
                      </span>
                    ) : (
                      <span className="text-emerald-400 uppercase tracking-wide flex items-center gap-1">
                        ● Secure Active
                      </span>
                    )}
                  </div>
                </div>
              </div>
            </div>
          );
        })}

        {departments.length === 0 && (
          <div className="col-span-full bg-slate-900 border border-slate-800 p-8 rounded-xl text-center space-y-3 font-mono">
            <Layers className="mx-auto w-8 h-8 text-slate-600" />
            <div>
              <p className="text-sm font-semibold text-slate-300">No departments specified</p>
              <p className="text-xs text-slate-500 mt-1">Create a department profile above to enable gateway queries & budget bindings.</p>
            </div>
          </div>
        )}
      </div>

      {/* Add Department Modal */}
      {showAddModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-xl max-w-md w-full shadow-2xl overflow-hidden animate-slideUp">
            <div className="p-5 bg-slate-950 border-b border-slate-850 flex justify-between items-center">
              <h3 className="font-bold text-slate-200 text-sm uppercase tracking-wider font-mono">Add Department</h3>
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
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Department Name</label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Core Engineering"
                  required
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-medium"
                />
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">SaaS Budget Cap ($USD)</label>
                <input
                  type="number"
                  value={budgetLimit}
                  onChange={(e) => setBudgetLimit(e.target.value)}
                  placeholder="e.g. 1500"
                  required
                  min="1"
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-mono font-medium"
                />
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
                  {loading ? "Creating..." : "Save Department"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Edit Department Modal */}
      {showEditModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-xl max-w-md w-full shadow-2xl overflow-hidden animate-slideUp">
            <div className="p-5 bg-slate-950 border-b border-slate-850 flex justify-between items-center">
              <h3 className="font-bold text-slate-200 text-sm uppercase tracking-wider font-mono">Edit Department Budget</h3>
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
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">Department Name</label>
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
                <label className="block text-xs font-bold text-slate-400 uppercase tracking-wider font-mono mb-1.5">SaaS Budget Cap ($USD)</label>
                <input
                  type="number"
                  value={budgetLimit}
                  onChange={(e) => setBudgetLimit(e.target.value)}
                  placeholder={showEditModal.budgetLimit.toString()}
                  required
                  min="1"
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3.5 py-2.5 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 font-mono font-medium"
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
