import React, { useState, useRef, useEffect } from "react";
import { Send, Shield, Bot, ShieldAlert, Cpu, AlertTriangle, Activity } from "lucide-react";
import { api } from "../lib/axios";
import { toast } from "sonner";
import { cn } from "../lib/utils";

interface Message {
  role: "user" | "assistant" | "system";
  content: string;
}

interface GatewayResponse {
  id: string;
  choices: { message: { content: string } }[];
  usage: { prompt_tokens: number; completion_tokens: number; total_tokens: number };
  aegis_metadata: {
    hasSecrets: boolean;
    hasPii: boolean;
    actionTaken: "ALLOW" | "BLOCK" | "MASK";
    costUsd: number;
    latencyMs: number;
    issuesTriggered: string[];
  };
}

interface DisplayMeta {
  latencyMs: number;
  costUsd: number;
  provider: string;
  model: string;
  actionTaken: "ALLOW" | "BLOCK" | "MASK";
  issuesTriggered: string[];
}

export function Gateway() {
  const [messages, setMessages] = useState<Message[]>([]);
  const [input, setInput] = useState("");
  const [provider, setProvider] = useState("openai");
  const [model, setModel] = useState("gpt-4o-mini");
  const [departmentId, setDepartmentId] = useState("");
  const [departments, setDepartments] = useState<{ id: string; name: string }[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [lastMeta, setLastMeta] = useState<DisplayMeta | null>(null);
  const messagesEndRef = useRef<HTMLDivElement>(null);

  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  };

  useEffect(() => {
    scrollToBottom();
  }, [messages, isLoading]);

  useEffect(() => {
    api
      .get("/departments")
      .then((res) => {
        const depts = res.data.success ? res.data.data : res.data;
        if (Array.isArray(depts) && depts.length > 0) {
          setDepartments(depts);
          setDepartmentId(depts[0].id);
        }
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    if (provider === "openai") setModel("gpt-4o-mini");
    else if (provider === "gemini") setModel("gemini-1.5-flash");
    else if (provider === "anthropic") setModel("claude-3-haiku-20240307");
    else if (provider === "ollama") setModel("llama3");
  }, [provider]);

  const handleSend = async () => {
    if (!input.trim()) return;
    if (!departmentId) {
      toast.error("No department available. Create one first.");
      return;
    }

    const userMessage = input;
    setInput("");
    setMessages((prev) => [...prev, { role: "user", content: userMessage }]);
    setIsLoading(true);
    setLastMeta(null);

    try {
      const response = await api.post("/gateway/chat", {
        provider,
        model,
        prompt: userMessage,
        departmentId,
      });

      const data = response.data.success ? response.data.data : response.data;
      const meta = data.aegis_metadata;

      setLastMeta({
        latencyMs: meta.latencyMs,
        costUsd: meta.costUsd,
        provider,
        model,
        actionTaken: meta.actionTaken,
        issuesTriggered: meta.issuesTriggered,
      });

      const responseText = data.choices?.[0]?.message?.content || "No response";

      if (meta.actionTaken === "BLOCK") {
        toast.error("Request blocked by policy");
        setMessages((prev) => [
          ...prev,
          { role: "assistant", content: `[BLOCKED] ${responseText}` },
        ]);
      } else {
        if (meta.actionTaken === "MASK") {
          toast.warning("Sensitive data masked");
        }
        setMessages((prev) => [...prev, { role: "assistant", content: responseText }]);
      }
    } catch (error: any) {
      const errMsg =
        error.response?.data?.message || error.response?.data?.error?.message || "Request failed";
      toast.error(errMsg);
      setMessages((prev) => [...prev, { role: "assistant", content: `[ERROR] ${errMsg}` }]);
    } finally {
      setIsLoading(false);
    }
  };

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  };

  return (
    <div className="h-[calc(100vh-6.5rem)] flex flex-col lg:flex-row gap-4">
      <div className="flex-1 flex flex-col card overflow-hidden">
        <div className="h-10 border-b border-[var(--color-border-subtle)] bg-[var(--color-surface)] flex items-center px-3 justify-between shrink-0 gap-2 flex-wrap">
          <div className="flex items-center gap-1.5">
            <Bot className="w-3.5 h-3.5 text-[var(--color-accent)]" />
            <span className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
              Playground
            </span>
          </div>
          <div className="flex gap-1.5 flex-wrap">
            {departments.length > 0 && (
              <select
                value={departmentId}
                onChange={(e) => setDepartmentId(e.target.value)}
                className="select-field"
              >
                {departments.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.name}
                  </option>
                ))}
              </select>
            )}
            <select
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className="select-field"
            >
              <option value="openai">OpenAI</option>
              <option value="gemini">Gemini</option>
              <option value="anthropic">Claude</option>
              <option value="ollama">Ollama</option>
            </select>
            <select
              value={model}
              onChange={(e) => setModel(e.target.value)}
              className="select-field w-36"
            >
              {provider === "openai" && (
                <>
                  <option value="gpt-4o-mini">GPT-4o Mini</option>
                  <option value="gpt-4o">GPT-4o</option>
                </>
              )}
              {provider === "gemini" && (
                <>
                  <option value="gemini-1.5-flash">Gemini 1.5 Flash</option>
                  <option value="gemini-1.5-pro">Gemini 1.5 Pro</option>
                  <option value="gemini-2.0-flash">Gemini 2.0 Flash</option>
                </>
              )}
              {provider === "anthropic" && (
                <>
                  <option value="claude-3-haiku-20240307">Claude 3 Haiku</option>
                  <option value="claude-3-5-sonnet-20240620">Claude 3.5 Sonnet</option>
                </>
              )}
              {provider === "ollama" && (
                <>
                  <option value="llama3">Llama 3</option>
                  <option value="mistral">Mistral</option>
                </>
              )}
            </select>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {messages.length === 0 && (
            <div className="flex flex-col items-center justify-center h-full text-center">
              <Shield className="w-8 h-8 mb-2 text-[var(--color-text-muted)] opacity-30" />
              <p className="text-[0.8125rem] text-[var(--color-text-muted)]">
                Send a message to test the gateway
              </p>
              <p className="text-[0.6875rem] text-[var(--color-text-muted)] mt-0.5 opacity-60">
                All prompts are scanned for PII, secrets, and policy violations
              </p>
            </div>
          )}
          {messages.map((msg, i) => (
            <div key={i} className={cn("flex", msg.role === "user" ? "justify-end" : "justify-start")}>
              <div
                className={cn(
                  "max-w-[80%] rounded-lg px-3 py-2 text-[0.8125rem] leading-relaxed",
                  msg.role === "user"
                    ? "bg-[var(--color-accent)] text-white"
                    : msg.content.includes("[BLOCKED]") || msg.content.includes("[ERROR]")
                    ? "bg-[var(--color-danger-subtle)] border border-[var(--color-danger)]/20 text-[var(--color-danger)]"
                    : "bg-[var(--color-surface-raised)] text-[var(--color-text-secondary)] border border-[var(--color-border-subtle)]"
                )}
              >
                {msg.content}
              </div>
            </div>
          ))}
          {isLoading && (
            <div className="flex justify-start">
              <div className="bg-[var(--color-surface-raised)] border border-[var(--color-border-subtle)] rounded-lg px-3 py-2 flex items-center gap-1.5">
                <div className="w-1.5 h-1.5 bg-[var(--color-accent)] rounded-full animate-bounce" />
                <div className="w-1.5 h-1.5 bg-[var(--color-accent)] rounded-full animate-bounce [animation-delay:0.2s]" />
                <div className="w-1.5 h-1.5 bg-[var(--color-accent)] rounded-full animate-bounce [animation-delay:0.4s]" />
              </div>
            </div>
          )}
          <div ref={messagesEndRef} />
        </div>

        <div className="p-3 border-t border-[var(--color-border-subtle)] bg-[var(--color-surface)] shrink-0">
          <div className="relative flex items-center">
            <textarea
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={handleKeyDown}
              placeholder="Type a prompt to test the security pipeline..."
              className="w-full bg-[var(--color-bg)] border border-[var(--color-border)] rounded-lg pl-3 pr-10 py-2 text-[0.8125rem] text-[var(--color-text-primary)] placeholder-[var(--color-text-muted)] focus:outline-none focus:border-[var(--color-accent)] resize-none h-10"
              rows={1}
            />
            <button
              onClick={handleSend}
              disabled={!input.trim() || isLoading}
              className="absolute right-1.5 p-1.5 bg-[var(--color-accent)] hover:bg-[var(--color-accent-hover)] text-white rounded disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
            >
              <Send className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </div>

      <div className="w-full lg:w-72 flex flex-col gap-3">
        <div className="card flex-1 flex flex-col">
          <div className="px-3 py-2.5 border-b border-[var(--color-border-subtle)] flex items-center gap-1.5">
            <Activity className="w-3.5 h-3.5 text-[var(--color-success)]" />
            <span className="text-[0.75rem] font-medium text-[var(--color-text-secondary)]">
              Telemetry
            </span>
          </div>

          {!lastMeta ? (
            <div className="flex-1 flex flex-col items-center justify-center text-center p-4">
              <Activity className="w-6 h-6 mb-2 text-[var(--color-text-muted)] opacity-20" />
              <p className="text-[0.75rem] text-[var(--color-text-muted)]">
                Send a message to see telemetry
              </p>
            </div>
          ) : (
            <div className="p-3 space-y-3 flex-1 overflow-y-auto text-[0.75rem]">
              <div className="grid grid-cols-2 gap-2">
                <div className="p-2 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
                  <p className="text-[0.625rem] text-[var(--color-text-muted)] mb-0.5 uppercase tracking-wider">
                    Latency
                  </p>
                  <p className="font-medium text-[var(--color-text-primary)] mono">
                    {lastMeta.latencyMs}ms
                  </p>
                </div>
                <div className="p-2 bg-[var(--color-surface-raised)] rounded border border-[var(--color-border-subtle)]">
                  <p className="text-[0.625rem] text-[var(--color-text-muted)] mb-0.5 uppercase tracking-wider">
                    Cost
                  </p>
                  <p className="font-medium text-[var(--color-warning)] mono">
                    ${lastMeta.costUsd.toFixed(6)}
                  </p>
                </div>
              </div>

              <div className="space-y-1.5 pt-2 border-t border-[var(--color-border-subtle)]">
                <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider">
                  Provider
                </p>
                <div className="flex justify-between">
                  <span className="text-[var(--color-text-muted)]">Target</span>
                  <span className="text-[var(--color-text-secondary)] flex items-center gap-1">
                    <Cpu className="w-2.5 h-2.5" /> {lastMeta.provider}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-[var(--color-text-muted)]">Model</span>
                  <span className="text-[var(--color-text-secondary)]">{lastMeta.model}</span>
                </div>
              </div>

              <div className="space-y-1.5 pt-2 border-t border-[var(--color-border-subtle)]">
                <p className="text-[0.625rem] text-[var(--color-text-muted)] uppercase tracking-wider">
                  Security
                </p>
                <div className="flex justify-between items-center">
                  <span className="text-[var(--color-text-muted)]">Action</span>
                  <span
                    className={cn(
                      "font-medium px-1.5 py-0.5 rounded text-[0.6875rem]",
                      lastMeta.actionTaken === "ALLOW"
                        ? "bg-[var(--color-success-subtle)] text-[var(--color-success)]"
                        : lastMeta.actionTaken === "BLOCK"
                        ? "bg-[var(--color-danger-subtle)] text-[var(--color-danger)]"
                        : "bg-[var(--color-warning-subtle)] text-[var(--color-warning)]"
                    )}
                  >
                    {lastMeta.actionTaken}
                  </span>
                </div>

                {lastMeta.issuesTriggered?.length > 0 && (
                  <div className="mt-1.5">
                    <p className="text-[0.625rem] text-[var(--color-text-muted)] mb-1 flex items-center gap-1">
                      <AlertTriangle className="w-2.5 h-2.5" /> Issues
                    </p>
                    <ul className="space-y-0.5">
                      {lastMeta.issuesTriggered.map((issue, idx) => (
                        <li
                          key={idx}
                          className="text-[0.6875rem] bg-[var(--color-danger-subtle)] text-[var(--color-danger)] px-1.5 py-0.5 rounded"
                        >
                          {issue}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                {lastMeta.issuesTriggered?.length === 0 && (
                  <div className="flex items-center gap-1 text-[0.6875rem] text-[var(--color-success)] bg-[var(--color-success-subtle)] p-1.5 rounded mt-1.5">
                    <ShieldAlert className="w-3 h-3" />
                    Clean request
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
