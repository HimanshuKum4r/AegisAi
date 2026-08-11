import React, { useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import { Shield, Mail, Lock, Loader2 } from "lucide-react";
import { useAuthStore } from "../store/useAuthStore";
import { api } from "../lib/axios";
import { toast } from "sonner";

export function Login() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [isLoading, setIsLoading] = useState(false);

  const navigate = useNavigate();
  const setAuth = useAuthStore((state) => state.setAuth);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsLoading(true);

    try {
      const response = await api.post("/auth/login", { email, password });
      const data = response.data.data ? response.data.data : response.data;
      if (data.accessToken && data.user) {
        setAuth(data);
        toast.success("Welcome back");
        navigate("/");
      } else {
        toast.error("Unexpected server response");
      }
    } catch (error: any) {
      toast.error(error.response?.data?.message || error.response?.data?.error?.message || "Login failed");
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-[var(--color-bg)] px-4">
      <div className="w-full max-w-[360px]">
        <div className="flex flex-col items-center mb-8">
          <div className="w-10 h-10 bg-[var(--color-accent)] rounded-lg flex items-center justify-center mb-4">
            <Shield className="w-5 h-5 text-white" />
          </div>
          <h1 className="text-lg font-semibold text-[var(--color-text-primary)] tracking-tight">
            Aegis AI
          </h1>
          <p className="text-[0.8125rem] text-[var(--color-text-muted)] mt-1">
            Enterprise AI security gateway
          </p>
        </div>

        <div className="card">
          <div className="p-5">
            <div className="mb-5 p-3 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
              <p className="text-[0.6875rem] font-medium text-[var(--color-text-muted)] mb-2 uppercase tracking-wider">
                Demo Credentials
              </p>
              <div className="space-y-1 text-[0.75rem]">
                <div className="flex justify-between">
                  <span className="text-[var(--color-text-muted)]">Admin</span>
                  <span className="mono text-[var(--color-text-secondary)]">admin@acme.com</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-[var(--color-text-muted)]">Auditor</span>
                  <span className="mono text-[var(--color-text-secondary)]">auditor@acme.com</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-[var(--color-text-muted)]">Finance</span>
                  <span className="mono text-[var(--color-text-secondary)]">finance@acme.com</span>
                </div>
              </div>
            </div>

            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Email
                </label>
                <div className="relative">
                  <Mail className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    className="input-field pl-8"
                    placeholder="admin@acme.com"
                  />
                </div>
              </div>

              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Password
                </label>
                <div className="relative">
                  <Lock className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="password"
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    className="input-field pl-8"
                    placeholder="Enter password"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="btn-primary w-full mt-2"
              >
                {isLoading ? <Loader2 className="w-4 h-4 animate-spin" /> : "Sign in"}
              </button>
            </form>
          </div>

          <div className="px-5 py-3 border-t border-[var(--color-border-subtle)] text-center">
            <p className="text-[0.75rem] text-[var(--color-text-muted)]">
              New tenant?{" "}
              <Link to="/register" className="text-[var(--color-accent)] hover:text-[var(--color-accent-hover)] font-medium transition-colors">
                Register
              </Link>
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
