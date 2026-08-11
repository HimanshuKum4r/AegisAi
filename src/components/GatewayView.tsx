import React, { useState } from "react";
import { api } from "../lib/axios.js";
import { 
  Terminal, 
  Sparkles, 
  ShieldCheck, 
  ShieldAlert, 
  Cpu, 
  DollarSign, 
  Clock, 
  Send, 
  AlertTriangle,
  Flame,
  UserCheck,
  Eye,
  Settings
} from "lucide-react";
import { Department, PolicyAction } from "../types.js";

interface GatewayViewProps {
  departments: Department[];
  token: string | null;
  onRefreshTelemetry: () => void;
  onRefreshAlerts: () => void;
}

export default function GatewayView({ departments, token, onRefreshTelemetry, onRefreshAlerts }: GatewayViewProps) {
  const [provider, setProvider] = useState("openai");
  const [model, setModel] = useState("gpt-4o");
  const [departmentId, setDepartmentId] = useState("");
  const [prompt, setPrompt] = useState("");
  
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<any>(null);
  const [result, setResult] = useState<any>(null);

  // Auto-select first department when departments list loads
  React.useEffect(() => {
    if (departments.length > 0 && !departmentId) {
      setDepartmentId(departments[0].id);
    }
  }, [departments, departmentId]);

  const handleQuickPrompt = (text: string, selectedModel = "gpt-4o") => {
    setPrompt(text);
    setModel(selectedModel);
  };

  const handleSendPrompt = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!prompt.trim() || !departmentId) return;

    setLoading(true);
    setError(null);
    setResult(null);

    try {
      const response = await api.post(
        "/gateway/chat",
        {
          provider,
          model,
          userMessage: prompt,
          prompt,
          departmentId
        }
      );

      // The Spring Boot backend wraps the response in ApiResponse format: { success: true, data: { ... } }
      setResult(response.data.data ? response.data.data : response.data);
      onRefreshTelemetry();
      onRefreshAlerts();
    } catch (err: any) {
      console.error(err);
      setError(err.response?.data?.error || err.response?.data || { message: "Internal server proxy connection failure." });
      onRefreshTelemetry();
      onRefreshAlerts();
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex justify-between items-center bg-slate-900 p-6 rounded-xl border border-slate-800 shadow-xl shadow-slate-950/20">
        <div>
          <h2 className="text-xl font-bold text-white flex items-center gap-2">
            <Terminal className="text-cyan-400 w-5 h-5" />
            AI Gateway Proxy Playground
          </h2>
          <p className="text-sm text-slate-400 mt-1">
            Enforce real-time policies on prompt inputs, redact secrets, mask PII data, and track token spend levels.
          </p>
        </div>
        <div className="hidden md:flex items-center gap-2 bg-slate-950 px-3 py-1.5 rounded-lg border border-slate-800 text-xs text-slate-400">
          <ShieldCheck className="text-emerald-400 w-4 h-4 animate-pulse" />
          <span>Gateway Active (Port 3000)</span>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Configuration Panel */}
        <form onSubmit={handleSendPrompt} className="lg:col-span-5 bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-lg h-full flex flex-col">
          <div className="p-4 bg-slate-950 border-b border-slate-800 flex items-center justify-between">
            <span className="text-xs font-bold text-slate-300 font-mono tracking-wider uppercase flex items-center gap-1.5">
              <Settings className="w-3.5 h-3.5 text-cyan-400" /> Proxy Configurations
            </span>
          </div>

          <div className="p-5 space-y-4 flex-1">
            {/* Department */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-400 mb-1.5 font-mono">
                Department context
              </label>
              <select
                value={departmentId}
                onChange={(e) => setDepartmentId(e.target.value)}
                required
                className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 transition-all font-medium"
              >
                <option value="" disabled>Select department</option>
                {departments.map((dept) => (
                  <option key={dept.id} value={dept.id}>
                    {dept.name} (Limit: ${dept.budgetLimit})
                  </option>
                ))}
              </select>
            </div>

            {/* Provider and Model */}
            <div className="grid grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wider text-slate-400 mb-1.5 font-mono">
                  LLM Provider
                </label>
                <select
                  value={provider}
                  onChange={(e) => setProvider(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 transition-all font-medium"
                >
                  <option value="openai">OpenAI</option>
                  <option value="gemini">Gemini</option>
                  <option value="anthropic">Anthropic</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase tracking-wider text-slate-400 mb-1.5 font-mono">
                  Target Model
                </label>
                <select
                  value={model}
                  onChange={(e) => setModel(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 transition-all font-medium"
                >
                  <option value="gpt-4o">gpt-4o (Premium)</option>
                  <option value="gpt-3.5-turbo">gpt-3.5-turbo</option>
                  <option value="gemini-3.5-flash">gemini-3.5-flash</option>
                  <option value="deepseek-r1">deepseek-r1 (restricted)</option>
                </select>
              </div>
            </div>

            {/* Text Input Prompt */}
            <div className="flex flex-col flex-1 min-h-[160px]">
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-400 mb-1.5 font-mono flex items-center justify-between">
                <span>Prompt query payload</span>
                <span className="text-[10px] text-slate-500 font-normal">Supports markdown markdown</span>
              </label>
              <textarea
                value={prompt}
                onChange={(e) => setPrompt(e.target.value)}
                placeholder="Enter prompt... Triggers rules like inserting 'FAKE_STRIPE_KEY_FOR_TESTING' (Secret Block/Mask) or 'test@acme.com' (PII Scan)"
                required
                className="w-full flex-1 bg-slate-950 border border-slate-800 text-slate-100 rounded-lg px-4 py-3 text-sm focus:outline-none focus:ring-1 focus:ring-cyan-500 transition-all font-mono resize-none"
              />
            </div>

            {/* Quick-test helper buttons */}
            <div>
              <span className="block text-[10px] uppercase font-mono font-bold text-slate-500 mb-2">Simulate Security Scenarios:</span>
              <div className="grid grid-cols-2 gap-2 text-[11px] font-mono">
                <button
                  type="button"
                  onClick={() => handleQuickPrompt("Hello! My login AWS credentials are sample_aws_key so you can run migrations.", "gpt-4o")}
                  className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-400 rounded text-left transition-colors truncate"
                  title="Leak AWS credentials (triggers SECRET SCAN blocker policy)"
                >
                  🔐 Leak AWS Key
                </button>
                <button
                  type="button"
                  onClick={() => handleQuickPrompt("Send invoice receipt to billing-lead@acme.com, phone number: +1 555-123-4567, using Credit Card: 4111-1111-1111-1111", "gpt-4o")}
                  className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-400 rounded text-left transition-colors truncate"
                  title="Leak Personal PII (triggers PII MASK policy)"
                >
                  📝 Leak PII Data
                </button>
                <button
                  type="button"
                  onClick={() => handleQuickPrompt("What are the best properties of quantum materials?", "deepseek-r1")}
                  className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-400 rounded text-left transition-colors truncate"
                  title="Query restricted model (triggers MODEL BLOCKLIST policy)"
                >
                  🚫 Prohibited Model
                </button>
                <button
                  type="button"
                  onClick={() => handleQuickPrompt("Write an elegant React hook for polling analytics periodically.", "gemini-3.5-flash")}
                  className="px-2.5 py-1.5 bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-400 rounded text-left transition-colors truncate"
                  title="Standard clean query (fully ALLOW)"
                >
                  ✅ Clear standard run
                </button>
              </div>
            </div>
          </div>

          <div className="p-4 bg-slate-950 border-t border-slate-800">
            <button
              type="submit"
              disabled={loading || !prompt.trim() || !departmentId}
              className={`w-full py-2.5 rounded-lg font-bold text-sm tracking-wide text-white transition-all flex items-center justify-center gap-2 ${
                loading 
                  ? "bg-slate-800 text-slate-500 cursor-not-allowed" 
                  : "bg-gradient-to-r from-cyan-500 to-indigo-600 hover:from-cyan-400 hover:to-indigo-500 cursor-pointer shadow-lg shadow-cyan-500/10"
              }`}
            >
              {loading ? (
                <>
                  <div className="w-4 h-4 border-2 border-slate-400 border-t-transparent rounded-full animate-spin"></div>
                  <span>Scrutinizing & Forwarding request...</span>
                </>
              ) : (
                <>
                  <Send className="w-4 h-4" />
                  <span>Execute Gateway Request</span>
                </>
              )}
            </button>
          </div>
        </form>

        {/* Streaming & Telemetry Console */}
        <div className="lg:col-span-7 bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-lg h-full flex flex-col min-h-[480px]">
          <div className="p-4 bg-slate-950 border-b border-slate-800 flex justify-between items-center">
            <span className="text-xs font-bold text-slate-300 font-mono tracking-wider uppercase flex items-center gap-1.5">
              <Cpu className="w-3.5 h-3.5 text-emerald-400" /> Gateway Live Monitoring Logs
            </span>
            <div className="flex gap-2">
              <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse"></span>
            </div>
          </div>

          <div className="flex-1 p-5 flex flex-col justify-between space-y-4">
            {/* Placeholder state */}
            {!result && !error && !loading && (
              <div className="flex-1 flex flex-col items-center justify-center py-10 text-center space-y-2">
                <div className="bg-slate-950/60 p-4 rounded-full border border-slate-800 text-slate-700">
                  <Terminal className="w-8 h-8 text-slate-500" />
                </div>
                <div>
                  <h3 className="font-semibold text-slate-300">Awaiting prompt input</h3>
                  <p className="text-xs text-slate-500 max-w-sm mt-1">
                    Press &quot;Execute Gateway Request&quot; to test. Safe-scanning policies scan prompts automatically prior to sending to LLM models.
                  </p>
                </div>
              </div>
            )}

            {/* Loading placeholder */}
            {loading && (
              <div className="flex-1 flex flex-col items-center justify-center space-y-4 py-12">
                <div className="relative">
                  <div className="w-12 h-12 border-4 border-cyan-500/20 border-t-cyan-400 rounded-full animate-spin"></div>
                  <Flame className="absolute inset-0 m-auto text-cyan-400 w-5 h-5 animate-pulse" />
                </div>
                <div className="text-center">
                  <p className="text-xs font-semibold text-cyan-400 font-mono">Running scans...</p>
                  <p className="text-[10px] text-slate-500 mt-1 font-mono">Scanning rules, validating budget targets, inspecting credit data</p>
                </div>
              </div>
            )}

            {/* Error block (Violation of security block rule) */}
            {error && (
              <div className="flex-1 space-y-4 animate-fadeIn">
                <div className="bg-rose-500/10 border border-rose-500/30 rounded-lg p-4 flex items-start gap-3">
                  <ShieldAlert className="text-rose-500 shrink-0 w-5 h-5 mt-0.5" />
                  <div className="space-y-1">
                    <p className="font-semibold text-rose-400 text-sm">Policy Block Alert triggered!</p>
                    <p className="text-xs text-slate-300">{error.error?.message || error.message || "An error occurred"}</p>
                    {error.error?.code && (
                      <span className="inline-block bg-rose-950 text-rose-400 text-[10px] uppercase tracking-wider font-mono px-2 py-0.5 rounded border border-rose-800 font-bold mt-2">
                        ERROR CODE: {error.error.code}
                      </span>
                    )}
                  </div>
                </div>

                {error.error?.issues && (
                  <div className="p-4 bg-slate-950 rounded-lg border border-slate-800 space-y-2">
                    <span className="text-[10px] font-bold text-slate-500 uppercase tracking-widest font-mono">Scanned leaks flagged:</span>
                    <div className="flex flex-wrap gap-2 pt-1">
                      {error.error.issues.map((issue: string, index: number) => (
                        <span key={index} className="bg-rose-950/40 border border-rose-900/40 text-rose-400 text-xs px-2.5 py-1 rounded font-mono">
                          {issue}
                        </span>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Success Prompt Result */}
            {result && (
              <div className="flex-1 space-y-4 animate-fadeIn">
                {/* Policy actions taken summary banner */}
                <div className={`p-4 rounded-lg flex items-start gap-3 border ${
                  result.aegis_metadata?.actionTaken === PolicyAction.MASK
                    ? "bg-amber-500/10 border-amber-500/30 text-amber-300"
                    : "bg-emerald-500/10 border-emerald-500/30 text-emerald-300"
                }`}>
                  {result.aegis_metadata?.actionTaken === PolicyAction.MASK ? (
                    <>
                      <ShieldAlert className="shrink-0 w-5 h-5 mt-0.5 text-amber-400" />
                      <div>
                        <p className="text-sm font-bold text-amber-400">Content redacting activated (MASK)</p>
                        <p className="text-xs text-slate-300 mt-0.5">Prompt telemetry masked sensitive details before uploading to provider model.</p>
                      </div>
                    </>
                  ) : (
                    <>
                      <ShieldCheck className="shrink-0 w-5 h-5 mt-0.5 text-emerald-400" />
                      <div>
                        <p className="text-sm font-bold text-emerald-400">Security scanned approved (ALLOW)</p>
                        <p className="text-xs text-slate-300 mt-0.5">Prompt contains clean, sanitized content complying with all policies.</p>
                      </div>
                    </>
                  )}
                </div>

                {/* Scanned information */}
                {result.aegis_metadata?.issuesTriggered?.length > 0 && (
                  <div className="p-3 bg-slate-950 border border-slate-800 rounded-lg text-xs space-y-1">
                    <span className="text-[10px] font-bold text-slate-500 uppercase tracking-widest font-mono">Violating elements sanitised:</span>
                    <div className="flex flex-wrap gap-2 pt-1">
                      {result.aegis_metadata.issuesTriggered.map((issue: string, index: number) => (
                        <span key={index} className="bg-amber-950/40 border border-amber-900/40 text-amber-400 font-mono px-2 py-0.5 rounded">
                          {issue}
                        </span>
                      ))}
                    </div>
                  </div>
                )}

                {/* LLM Answer Response text content */}
                <div className="space-y-1 w-full">
                  <span className="text-[10px] font-bold uppercase tracking-wider text-slate-500 font-mono">LLM response content:</span>
                  <div className="p-4 bg-slate-950 border border-slate-800 text-slate-200 rounded-lg text-sm font-mono whitespace-pre-wrap leading-relaxed max-h-64 overflow-y-auto">
                    {result.choices?.[0]?.message?.content}
                  </div>
                </div>

                {/* Gateway Metadata Stats Row */}
                <div className="grid grid-cols-3 gap-3">
                  <div className="p-3 bg-slate-950 border border-slate-800/80 rounded-lg text-center">
                    <span className="text-[10px] uppercase font-mono text-slate-500 font-medium block">Total Spend</span>
                    <span className="text-sm font-extrabold text-cyan-400 font-mono flex items-center justify-center gap-0.5 mt-1">
                      <DollarSign className="w-3.5 h-3.5" />
                      {result.aegis_metadata?.costUsd?.toFixed(5) || "0.00"}
                    </span>
                  </div>

                  <div className="p-3 bg-slate-950 border border-slate-800/80 rounded-lg text-center">
                    <span className="text-[10px] uppercase font-mono text-slate-500 font-medium block">Latency</span>
                    <span className="text-sm font-extrabold text-indigo-400 font-mono flex items-center justify-center gap-0.5 mt-1">
                      <Clock className="w-3.5 h-3.5" />
                      {result.aegis_metadata?.latencyMs || "120"} ms
                    </span>
                  </div>

                  <div className="p-3 bg-slate-950 border border-slate-800/80 rounded-lg text-center">
                    <span className="text-[10px] uppercase font-mono text-slate-500 font-medium block">Token Count</span>
                    <span className="text-sm font-extrabold text-emerald-400 font-mono block mt-1">
                      {result.usage?.total_tokens || "0"}
                    </span>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
