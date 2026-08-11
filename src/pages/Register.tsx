import React, { useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import { Shield, Mail, Lock, Building, Globe, User, Loader2 } from "lucide-react";
import { useAuthStore } from "../store/useAuthStore";
import { api } from "../lib/axios";
import { toast } from "sonner";

export function Register() {
  const [formData, setFormData] = useState({
    tenantName: "",
    domain: "",
    firstName: "",
    lastName: "",
    email: "",
    password: "",
    role: "ADMIN",
  });
  const [isLoading, setIsLoading] = useState(false);

  const navigate = useNavigate();
  const setAuth = useAuthStore((state) => state.setAuth);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsLoading(true);

    try {
      const payload = {
        organizationName: formData.tenantName,
        domain: formData.domain,
        email: formData.email,
        password: formData.password,
        firstName: formData.firstName,
        lastName: formData.lastName,
      };
      const response = await api.post("/auth/register", payload);
      const data = response.data.data ? response.data.data : response.data;
      if (data.accessToken && data.user) {
        setAuth(data);
        toast.success("Organization registered");
        navigate("/");
      } else {
        toast.error("Unexpected server response");
      }
    } catch (error: any) {
      const details = error.response?.data?.error?.details;
      let errorMessage =
        error.response?.data?.message ||
        error.response?.data?.error?.message ||
        "Registration failed";
      if (details && details.length > 0) {
        errorMessage = details[0].message;
      }
      toast.error(errorMessage);
    } finally {
      setIsLoading(false);
    }
  };

  const handleChange = (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    setFormData((prev) => ({ ...prev, [e.target.name]: e.target.value }));
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-[var(--color-bg)] py-12 px-4">
      <div className="w-full max-w-[420px]">
        <div className="flex flex-col items-center mb-8">
          <div className="w-10 h-10 bg-[var(--color-accent)] rounded-lg flex items-center justify-center mb-4">
            <Shield className="w-5 h-5 text-white" />
          </div>
          <h1 className="text-lg font-semibold text-[var(--color-text-primary)] tracking-tight">
            Register Organization
          </h1>
          <p className="text-[0.8125rem] text-[var(--color-text-muted)] mt-1">
            Create a new tenant for Aegis AI
          </p>
        </div>

        <div className="card">
          <div className="p-5">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Organization Name
                </label>
                <div className="relative">
                  <Building className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="text"
                    name="tenantName"
                    required
                    value={formData.tenantName}
                    onChange={handleChange}
                    className="input-field pl-8"
                    placeholder="Acme Corp"
                  />
                </div>
              </div>

              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Domain
                </label>
                <div className="relative">
                  <Globe className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="text"
                    name="domain"
                    required
                    value={formData.domain}
                    onChange={handleChange}
                    className="input-field pl-8"
                    placeholder="acme.com"
                  />
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                    First Name
                  </label>
                  <div className="relative">
                    <User className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                    <input
                      type="text"
                      name="firstName"
                      required
                      value={formData.firstName}
                      onChange={handleChange}
                      className="input-field pl-8"
                      placeholder="Jane"
                    />
                  </div>
                </div>
                <div className="space-y-1.5">
                  <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                    Last Name
                  </label>
                  <div className="relative">
                    <User className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                    <input
                      type="text"
                      name="lastName"
                      required
                      value={formData.lastName}
                      onChange={handleChange}
                      className="input-field pl-8"
                      placeholder="Smith"
                    />
                  </div>
                </div>
              </div>

              <div className="space-y-1.5">
                <label className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
                  Admin Email
                </label>
                <div className="relative">
                  <Mail className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--color-text-muted)]" />
                  <input
                    type="email"
                    name="email"
                    required
                    value={formData.email}
                    onChange={handleChange}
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
                    name="password"
                    required
                    minLength={8}
                    value={formData.password}
                    onChange={handleChange}
                    className="input-field pl-8"
                    placeholder="Minimum 8 characters"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="btn-primary w-full mt-2"
              >
                {isLoading ? <Loader2 className="w-4 h-4 animate-spin" /> : "Register"}
              </button>
            </form>
          </div>

          <div className="px-5 py-3 border-t border-[var(--color-border-subtle)] text-center">
            <p className="text-[0.75rem] text-[var(--color-text-muted)]">
              Already registered?{" "}
              <Link to="/login" className="text-[var(--color-accent)] hover:text-[var(--color-accent-hover)] font-medium transition-colors">
                Sign in
              </Link>
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
