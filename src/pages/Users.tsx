import { useState, useEffect } from "react";
import { Users as UsersIcon, UserCheck, ShieldAlert, Search } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";
import { cn } from "../lib/utils";

interface User {
  id: string;
  email: string;
  role: string;
  tenantId: string;
}

export function Users() {
  const [users, setUsers] = useState<User[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [search, setSearch] = useState("");

  const fetchUsers = async () => {
    try {
      const response = await api.get("/users");
      const usersList = response.data?.success && response.data?.data?.content
        ? response.data.data.content
        : Array.isArray(response.data)
        ? response.data
        : [];
      setUsers(usersList);
    } catch (error) {
      toast.error("Failed to load users");
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    fetchUsers();
  }, []);

  const filtered = users.filter((u) =>
    `${u.email} ${u.role}`.toLowerCase().includes(search.toLowerCase())
  );

  const roleColors: Record<string, string> = {
    ADMIN: "bg-[var(--color-accent-subtle)] text-[var(--color-accent)]",
    SECURITY_AUDITOR: "bg-[var(--color-warning-subtle)] text-[var(--color-warning)]",
    FINANCE: "bg-[var(--color-success-subtle)] text-[var(--color-success)]",
    VIEWER: "bg-[var(--color-surface-raised)] text-[var(--color-text-muted)]",
  };

  return (
    <div className="space-y-5">
      <div className="page-header">
        <h1>Users</h1>
        <p>Manage users and access roles within your organization.</p>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        <div className="card p-4 flex items-center gap-3">
          <div className="w-8 h-8 bg-[var(--color-accent-subtle)] rounded flex items-center justify-center text-[var(--color-accent)]">
            <UsersIcon className="w-4 h-4" />
          </div>
          <div>
            <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider">Total Users</p>
            <p className="text-lg font-semibold text-[var(--color-text-primary)] mono">{users.length}</p>
          </div>
        </div>
        <div className="card p-4 flex items-center gap-3">
          <div className="w-8 h-8 bg-[var(--color-success-subtle)] rounded flex items-center justify-center text-[var(--color-success)]">
            <UserCheck className="w-4 h-4" />
          </div>
          <div>
            <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider">Tenant</p>
            <p className="text-[0.875rem] font-semibold text-[var(--color-text-primary)]">{users[0]?.tenantId || "-"}</p>
          </div>
        </div>
      </div>

      <div className="card">
        <div className="px-4 py-2.5 border-b border-[var(--color-border-subtle)]">
          <div className="relative max-w-xs">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search users..."
              className="input-field pl-8 py-1.5 text-[0.75rem]"
            />
          </div>
        </div>

        {isLoading ? (
          <div className="h-48 flex items-center justify-center">
            <div className="w-5 h-5 border-2 border-[var(--color-accent)] border-t-transparent rounded-full animate-spin" />
          </div>
        ) : filtered.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-16">
            <UsersIcon className="w-8 h-8 mb-3 text-[var(--color-text-muted)] opacity-30" />
            <p className="text-[0.75rem] text-[var(--color-text-muted)]">No users found</p>
          </div>
        ) : (
          <div className="table-wrapper">
            <table className="table">
              <thead>
                <tr>
                  <th>Email</th>
                  <th>Role</th>
                  <th>User ID</th>
                  <th>Tenant</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((user) => (
                  <tr key={user.id}>
                    <td>
                      <div className="flex items-center gap-2.5">
                        <div className="w-7 h-7 rounded-full bg-[var(--color-surface-raised)] border border-[var(--color-border-subtle)] flex items-center justify-center text-[0.6875rem] font-semibold text-[var(--color-accent)] flex-shrink-0">
                          {user.email.charAt(0).toUpperCase()}
                        </div>
                        <span className="font-medium text-[var(--color-text-primary)] text-[0.8125rem]">
                          {user.email}
                        </span>
                      </div>
                    </td>
                    <td>
                      <span className={cn(
                        "flex items-center gap-1 text-[0.6875rem] font-medium px-2 py-0.5 rounded-full w-fit",
                        roleColors[user.role] || "bg-[var(--color-surface-raised)] text-[var(--color-text-muted)]"
                      )}>
                        <ShieldAlert className="w-2.5 h-2.5" />
                        {user.role}
                      </span>
                    </td>
                    <td className="text-[0.75rem] mono text-[var(--color-text-muted)]">{user.id}</td>
                    <td className="text-[0.75rem] text-[var(--color-text-secondary)]">{user.tenantId}</td>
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
