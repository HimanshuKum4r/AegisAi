import { Menu, LogOut } from "lucide-react";
import { useAuthStore } from "../../store/useAuthStore";
import { useNavigate } from "react-router-dom";

export function Header() {
  const { user, logout } = useAuthStore();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate("/login");
  };

  return (
    <header className="h-12 flex-shrink-0 border-b border-[var(--color-border-subtle)] bg-[var(--color-bg)] flex items-center justify-between px-4 z-10 sticky top-0">
      <div className="flex items-center md:hidden">
        <button className="p-1.5 -ml-1.5 text-[var(--color-text-muted)] hover:text-[var(--color-text-secondary)] rounded hover:bg-[var(--color-surface-raised)]">
          <Menu className="w-4 h-4" />
        </button>
      </div>

      <div className="flex-1" />

      <div className="flex items-center gap-3">
        {user && (
          <div className="hidden sm:flex items-center gap-2.5">
            <span className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
              {user.email}
            </span>
            <span className="text-[0.625rem] text-[var(--color-text-muted)] px-1.5 py-0.5 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
              {user.role}
            </span>
          </div>
        )}

        <div className="w-px h-4 bg-[var(--color-border-subtle)] hidden sm:block" />

        <button
          onClick={handleLogout}
          className="p-1.5 text-[var(--color-text-muted)] hover:text-[var(--color-danger)] rounded hover:bg-[var(--color-surface-raised)] transition-colors"
          title="Logout"
        >
          <LogOut className="w-3.5 h-3.5" />
        </button>
      </div>
    </header>
  );
}
