export enum UserRole {
  ADMIN = "ADMIN",
  SECURITY_AUDITOR = "SECURITY_AUDITOR",
  FINANCE = "FINANCE",
  VIEWER = "VIEWER"
}

export interface User {
  id: string;
  email: string;
  role: UserRole;
  tenantId: string;
}

export interface Department {
  id: string;
  name: string;
  budgetLimit: number;
  tenantId: string;
}

export enum PolicyType {
  SECRET_SCAN = "SECRET_SCAN",
  PII_SCAN = "PII_SCAN",
  MODEL_BLOCKLIST = "MODEL_BLOCKLIST"
}

export enum PolicyAction {
  ALLOW = "ALLOW",
  MASK = "MASK",
  BLOCK = "BLOCK"
}

export interface Policy {
  id: string;
  name: string;
  type: PolicyType;
  action: PolicyAction;
  active: boolean;
  rules: string[];
  tenantId: string;
}

export interface TelemetryLog {
  id: string;
  tenantId: string;
  userId: string;
  userEmail: string;
  departmentId: string;
  departmentName: string;
  provider: string;
  model: string;
  promptText: string;
  responseText: string;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  costUsd: number;
  latencyMs: number;
  hasPii: boolean;
  hasSecrets: boolean;
  actionTaken: PolicyAction;
  issuesTriggered: string[];
  timestamp: string;
}

export interface BudgetAlert {
  id: string;
  departmentId: string;
  departmentName: string;
  threshold: number;
  message: string;
  createdAt: string;
  tenantId: string;
  currentSpend: number;
  budgetLimit: number;
}

export interface DashboardOverview {
  totalSpend: number;
  activeUsers: number;
  blockedRequests: number;
  piiEvents: number;
  spendTrend: Array<{ date: string; spend: number }>;
}

export interface SpendByModel {
  model: string;
  spend: number;
  requests: number;
}

export interface SpendByDepartment {
  departmentId: string;
  departmentName: string;
  spend: number;
}

export interface SpendByUser {
  userId: string;
  userEmail: string;
  spend: number;
}
