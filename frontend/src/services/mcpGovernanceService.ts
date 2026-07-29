import { api } from "@/services/api";

export interface McpToolCall {
  requestId: string;
  traceId?: string | null;
  userId?: string | null;
  username?: string | null;
  userRole?: string | null;
  conversationId?: string | null;
  toolName: string;
  parameterSummary: string;
  riskLevel: "READ_ONLY" | "WRITE_LOW_RISK" | "WRITE_HIGH_RISK";
  policyDecision: "ALLOW" | "DENY" | "REQUIRE_APPROVAL";
  approvalStatus: "PENDING_APPROVAL" | "APPROVED" | "REJECTED" | "EXECUTED" | "EXPIRED" | "FAILED";
  durationMs?: number | null;
  resultSummary?: string | null;
  failureReason?: string | null;
  expiresAt?: string | null;
  createTime?: string | null;
}

export interface McpApprovalAction {
  requestId: string;
  approvalStatus: string;
  executed: boolean;
  resultSummary?: string | null;
  message: string;
}

const basePath = "/admin/mcp-governance/calls";

export const listMcpToolCalls = () => api.get<McpToolCall[], McpToolCall[]>(basePath);
export const approveMcpToolCall = (requestId: string) =>
  api.post<McpApprovalAction, McpApprovalAction>(`${basePath}/${requestId}/approve`);
export const rejectMcpToolCall = (requestId: string) =>
  api.post<McpApprovalAction, McpApprovalAction>(`${basePath}/${requestId}/reject`);
