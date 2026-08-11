import React, { useState, useEffect } from "react";
import { Building2, Plus, DollarSign, ShieldAlert, Trash2 } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";
import { cn } from "../lib/utils";

interface Department {
  id: string;
  name: string;
  budgetLimit: number;
  tenantId: string;
}

interface DeptWithSpend extends Department {
  currentSpend: number;
}

export function Departments() {
  const [departments, setDepartments] = useState<DeptWithSpend[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [formData, setFormData] = useState({ name: "", budgetLimit: "1000" });
  const [isSubmitting, setIsSubmitting] = useState(false);

  const fetchDepartments = async () => {
    try {
      const [deptsRes, spendRes] = await Promise.all([
        api.get("/departments"),
        api.get("/analytics/spend-by-department"),
      ]);

      const depts: Department[] = deptsRes.data.success
        ? deptsRes.data.data
        : Array.isArray(deptsRes.data)
        ? deptsRes.data
        : [];
      const spendData: { departmentId: string; spend: number }[] = spendRes.data.success
        ? spendRes.data.data
        : Array.isArray(spendRes.data)
        ? spendRes.data
        : [];

      const withSpend: DeptWithSpend[] = depts.map((d) => {
        const found = spendData.find((s) => s.departmentId === d.id);
        return { ...d, currentSpend: found ? found.spend : 0 };
      });

      setDepartments(withSpend);
    } catch (error) {
      toast.error("Failed to load departments");
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchDepartments();
  }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      const payload = {
        name: formData.name,
        budgetLimit: parseFloat(formData.budgetLimit) || 0,
      };
      const response = await api.post("/departments", payload);
      if (!response.data.success) {
        throw new Error(response.data.error?.message || "Failed to create department");
      }
      const newDept: Department = response.data.data;
      setDepartments([...departments, { ...newDept, currentSpend: 0 }]);
      setIsModalOpen(false);
      setFormData({ name: "", budgetLimit: "1000" });
      toast.success("Department created");
    } catch (error: any) {
      toast.error(error.message || error.response?.data?.error?.message || "Failed to create department");
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleDelete = async (id: string) => {
    if (!confirm("Are you sure you want to delete this department?")) return;
    try {
      const response = await api.delete(`/departments/${id}`);
      if (response.data && response.data.success === false) {
        throw new Error(response.data.error?.message || "Failed to delete department");
      }
      setDepartments(departments.filter((d) => d.id !== id));
      toast.success("Department deleted");
    } catch (error: any) {
      toast.error(error.message || error.response?.data?.error?.message || "Failed to delete department");
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div className="page-header mb-0">
          <h1>Departments</h1>
          <p>Manage organizational units and track AI spending limits.</p>
        </div>
        <button onClick={() => setIsModalOpen(true)} className="btn-primary">
          <Plus className="w-3.5 h-3.5" /> Add
        </button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
        {isLoading ? (
          <div className="col-span-full h-32 flex items-center justify-center">
            <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
          </div>
        ) : departments.length === 0 ? (
          <div className="col-span-full card flex flex-col items-center justify-center py-16">
            <Building2 className="w-8 h-8 mb-3 text-[var(--color-text-muted)] opacity-30" />
            <h3 className="text-[0.875rem] font-medium text-[var(--color-text-secondary)]">
              No departments
            </h3>
            <p className="text-[0.75rem] text-[var(--color-text-muted)] mt-1">
              Create departments to track budgets
            </p>
          </div>
        ) : (
          departments.map((dept) => {
            const spendPct = dept.budgetLimit > 0 ? (dept.currentSpend / dept.budgetLimit) * 100 : 0;
            const isWarning = spendPct > 80;
            const isDanger = spendPct >= 100;

            return (
              <div key={dept.id} className="card flex flex-col">
                <div className="p-4 border-b border-[var(--color-border-subtle)]">
                  <div className="flex items-start justify-between">
                    <div className="flex items-center gap-2.5">
                      <div className="w-8 h-8 bg-[var(--color-surface-raised)] rounded flex items-center justify-center border border-[var(--color-border-subtle)]">
                        <Building2 className="w-4 h-4 text-[var(--color-text-muted)]" />
                      </div>
                      <div>
                        <h3 className="text-[0.8125rem] font-medium text-[var(--color-text-primary)]">
                          {dept.name}
                        </h3>
                        <p className="text-[0.625rem] text-[var(--color-text-muted)] mono">{dept.id}</p>
                      </div>
                    </div>
                    <button
                      onClick={() => handleDelete(dept.id)}
                      className="p-1.5 text-[var(--color-text-muted)] hover:text-[var(--color-danger)] rounded transition-colors"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>

                <div className="p-4 flex-1">
                  <div className="mb-3">
                    <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider mb-1">
                      Spend
                    </p>
                    <div className="flex items-baseline gap-1">
                      <span className="text-base font-semibold text-[var(--color-text-primary)] mono">
                        ${dept.currentSpend.toFixed(4)}
                      </span>
                      {dept.budgetLimit > 0 && (
                        <span className="text-[0.6875rem] text-[var(--color-text-muted)] mono">
                          / ${dept.budgetLimit.toFixed(2)}
                        </span>
                      )}
                    </div>
                  </div>

                  {dept.budgetLimit > 0 ? (
                    <div className="space-y-1.5">
                      <div className="flex justify-between text-[0.6875rem]">
                        <span className="text-[var(--color-text-muted)]">Usage</span>
                        <span
                          className={cn(
                            "font-medium mono",
                            isDanger
                              ? "text-[var(--color-danger)]"
                              : isWarning
                              ? "text-[var(--color-warning)]"
                              : "text-[var(--color-success)]"
                          )}
                        >
                          {spendPct.toFixed(1)}%
                        </span>
                      </div>
                      <div className="h-1.5 w-full bg-[var(--color-surface-raised)] rounded-full overflow-hidden">
                        <div
                          className={cn(
                            "h-full rounded-full transition-all duration-500",
                            isDanger
                              ? "bg-[var(--color-danger)]"
                              : isWarning
                              ? "bg-[var(--color-warning)]"
                              : "bg-[var(--color-success)]"
                          )}
                          style={{ width: `${Math.min(spendPct, 100)}%` }}
                        />
                      </div>
                      {isWarning && !isDanger && (
                        <p className="text-[0.625rem] text-[var(--color-warning)] flex items-center gap-1 mt-1">
                          <ShieldAlert className="w-2.5 h-2.5" /> Nearing limit
                        </p>
                      )}
                      {isDanger && (
                        <p className="text-[0.625rem] text-[var(--color-danger)] flex items-center gap-1 mt-1">
                          <ShieldAlert className="w-2.5 h-2.5" /> Budget exhausted
                        </p>
                      )}
                    </div>
                  ) : (
                    <div className="flex items-center gap-1.5 text-[0.6875rem] text-[var(--color-text-muted)] bg-[var(--color-surface-raised)] p-2 rounded border border-[var(--color-border-subtle)]">
                      <DollarSign className="w-3 h-3" /> No budget limit
                    </div>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>

      {isModalOpen && (
        <div className="fixed inset-0 bg-black/60 flex items-center justify-center z-50 p-4">
          <div className="card w-full max-w-sm overflow-hidden">
            <div className="px-5 py-3 border-b border-[var(--color-border-subtle)]">
              <h2 className="text-[0.875rem] font-semibold text-[var(--color-text-primary)]">
                Create Department
              </h2>
            </div>
            <form onSubmit={handleSubmit} className="p-5 space-y-4">
              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Name
                </label>
                <input
                  type="text"
                  required
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  className="input-field"
                  placeholder="e.g. Engineering"
                />
              </div>
              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Monthly Budget (USD)
                </label>
                <div className="relative">
                  <DollarSign className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="number"
                    min="0"
                    step="1"
                    value={formData.budgetLimit}
                    onChange={(e) => setFormData({ ...formData, budgetLimit: e.target.value })}
                    className="input-field pl-8"
                    placeholder="1000"
                  />
                </div>
                <p className="text-[0.625rem] text-[var(--color-text-muted)]">Set to 0 for unlimited</p>
              </div>

              <div className="flex justify-end gap-2 pt-3 border-t border-[var(--color-border-subtle)]">
                <button
                  type="button"
                  onClick={() => setIsModalOpen(false)}
                  className="btn-secondary btn-sm"
                >
                  Cancel
                </button>
                <button type="submit" disabled={isSubmitting} className="btn-primary btn-sm">
                  Create
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
