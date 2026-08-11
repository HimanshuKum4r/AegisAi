import { NavLink } from "react-router-dom";
import {
  LayoutDashboard,
  ShieldAlert,
  Key,
  Building2,
  Activity,
  SquareTerminal,
  Users,
  Shield,
} from "lucide-react";
import { cn } from "../../lib/utils";

const NAV_ITEMS = [
  { name: "Overview", href: "/", icon: LayoutDashboard },
  { name: "Gateway", href: "/gateway", icon: SquareTerminal },
  { name: "Policies", href: "/policies", icon: ShieldAlert },
  { name: "API Keys", href: "/api-keys", icon: Key },
  { name: "Departments", href: "/departments", icon: Building2 },
  { name: "Telemetry", href: "/telemetry", icon: Activity },
  { name: "Users", href: "/users", icon: Users },
];

export function Sidebar() {
  return (
    <aside className="w-[220px] flex-shrink-0 border-r border-[var(--color-border-subtle)] bg-[var(--color-bg-subtle)] hidden md:flex flex-col h-screen sticky top-0">
      <div className="h-12 flex items-center px-4 border-b border-[var(--color-border-subtle)]">
        <div className="flex items-center gap-2">
          <div className="w-6 h-6 bg-[var(--color-accent)] rounded flex items-center justify-center">
            <Shield className="w-3.5 h-3.5 text-white" />
          </div>
          <span className="text-[0.8125rem] font-semibold text-[var(--color-text-primary)] tracking-tight">
            Aegis AI
          </span>
        </div>
      </div>

      <nav className="flex-1 overflow-y-auto py-3 px-2 space-y-0.5">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.name}
              to={item.href}
              end={item.href === "/"}
              className={({ isActive }) =>
                cn(
                  "flex items-center gap-2.5 px-2.5 py-1.5 rounded text-[0.8125rem] font-medium transition-colors duration-100",
                  isActive
                    ? "bg-[var(--color-accent-subtle)] text-[var(--color-accent)]"
                    : "text-[var(--color-text-muted)] hover:text-[var(--color-text-secondary)] hover:bg-[var(--color-surface-raised)]"
                )
              }
            >
              {({ isActive }) => (
                <>
                  <Icon
                    className={cn(
                      "w-4 h-4 flex-shrink-0",
                      isActive ? "text-[var(--color-accent)]" : "text-[var(--color-text-muted)]"
                    )}
                  />
                  {item.name}
                </>
              )}
            </NavLink>
          );
        })}
      </nav>

      <div className="px-3 py-3 border-t border-[var(--color-border-subtle)]">
        <div className="text-[0.625rem] text-[var(--color-text-muted)] tracking-wide uppercase">
          Aegis AI Gateway
        </div>
      </div>
    </aside>
  );
}
