import { useCallback, useEffect, useMemo, useState } from "react";
import { Check, RefreshCw, ShieldAlert, X } from "lucide-react";
import { toast } from "sonner";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle
} from "@/components/ui/alert-dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import {
  approveMcpToolCall,
  listMcpToolCalls,
  rejectMcpToolCall,
  type McpToolCall
} from "@/services/mcpGovernanceService";
import { getErrorMessage } from "@/utils/error";

const riskLabel: Record<McpToolCall["riskLevel"], string> = {
  READ_ONLY: "只读",
  WRITE_LOW_RISK: "低风险写",
  WRITE_HIGH_RISK: "高风险写"
};

export function McpGovernancePage() {
  const [calls, setCalls] = useState<McpToolCall[]>([]);
  const [loading, setLoading] = useState(false);
  const [actingId, setActingId] = useState("");
  const [actionError, setActionError] = useState("");
  const [confirmation, setConfirmation] = useState<{ requestId: string; toolName: string; action: "approve" | "reject" } | null>(null);
  const pendingCount = useMemo(
    () => calls.filter((item) => item.approvalStatus === "PENDING_APPROVAL").length,
    [calls]
  );

  const loadCalls = useCallback(async () => {
    setLoading(true);
    try {
      setActionError("");
      setCalls(await listMcpToolCalls());
    } catch (error) {
      const message = getErrorMessage(error, "加载工具调用失败");
      setActionError(message);
      toast.error(message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCalls();
  }, [loadCalls]);

  const act = async (requestId: string, action: "approve" | "reject") => {
    setActingId(requestId);
    try {
      setActionError("");
      const result = action === "approve"
        ? await approveMcpToolCall(requestId)
        : await rejectMcpToolCall(requestId);
      toast.success(result.message);
      await loadCalls();
    } catch (error) {
      const message = getErrorMessage(error, action === "approve" ? "审批失败" : "拒绝失败");
      setActionError(message);
      toast.error(message);
    } finally {
      setActingId("");
    }
  };

  return (
    <div className="admin-page space-y-6">
      <div className="admin-page-header">
        <div>
          <h1 className="admin-page-title text-balance">MCP 工具治理</h1>
          <p className="admin-page-subtitle text-pretty">待审批 {pendingCount} 项 · 最近 {calls.length} 条调用</p>
        </div>
        <Button variant="outline" onClick={loadCalls} disabled={loading}>
          <RefreshCw className="mr-2 h-4 w-4" />刷新
        </Button>
      </div>

      {actionError ? <div role="alert" aria-live="polite" className="rounded-md border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{actionError}</div> : null}

      <section aria-busy={loading} className="overflow-hidden rounded-md border border-slate-200 bg-white">
        <Table className="min-w-[960px]">
          <TableHeader>
            <TableRow>
              <TableHead>工具 / 请求</TableHead>
              <TableHead>用户</TableHead>
              <TableHead>风险 / 策略</TableHead>
              <TableHead>参数摘要</TableHead>
              <TableHead>状态 / 结果</TableHead>
              <TableHead className="text-right">操作</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {calls.length === 0 ? (
              <TableRow><TableCell colSpan={6} className="h-32 text-center text-slate-400">暂无工具调用</TableCell></TableRow>
            ) : calls.map((call) => {
              const pending = call.approvalStatus === "PENDING_APPROVAL";
              return (
                <TableRow key={call.requestId}>
                  <TableCell>
                    <div className="font-medium text-slate-900">{call.toolName}</div>
                    <div className="mt-1 max-w-[220px] truncate font-mono text-xs text-slate-400" title={call.requestId}>{call.requestId}</div>
                  </TableCell>
                  <TableCell>
                    <div>{call.username || call.userId || "-"}</div>
                    <div className="text-xs text-slate-400">{call.userRole || "-"}</div>
                  </TableCell>
                  <TableCell>
                    <Badge variant={call.riskLevel === "WRITE_HIGH_RISK" ? "destructive" : "outline"}>{riskLabel[call.riskLevel]}</Badge>
                    <div className="mt-1 text-xs text-slate-500">{call.policyDecision}</div>
                  </TableCell>
                  <TableCell className="max-w-[300px]"><code className="block whitespace-normal break-all text-xs text-slate-600">{call.parameterSummary}</code></TableCell>
                  <TableCell>
                    <StatusBadge status={call.approvalStatus} />
                    <div className="mt-1 max-w-[260px] whitespace-normal text-xs text-slate-500">{call.failureReason || call.resultSummary || `${call.durationMs || 0} ms`}</div>
                  </TableCell>
                  <TableCell className="text-right">
                    {pending ? <div className="inline-flex gap-2">
                      <Button size="sm" onClick={() => setConfirmation({ requestId: call.requestId, toolName: call.toolName, action: "approve" })} disabled={actingId === call.requestId} aria-label="批准并执行工具调用"><Check className="h-4 w-4" aria-hidden="true" /></Button>
                      <Button size="sm" variant="outline" onClick={() => setConfirmation({ requestId: call.requestId, toolName: call.toolName, action: "reject" })} disabled={actingId === call.requestId} aria-label="拒绝工具调用"><X className="h-4 w-4" aria-hidden="true" /></Button>
                    </div> : <ShieldAlert className="ml-auto h-4 w-4 text-slate-300" />}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      </section>

      <AlertDialog open={Boolean(confirmation)} onOpenChange={(open) => !open && setConfirmation(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{confirmation?.action === "approve" ? "批准并执行写操作" : "拒绝写操作"}</AlertDialogTitle>
            <AlertDialogDescription>
              工具 {confirmation?.toolName}，requestId {confirmation?.requestId}。{confirmation?.action === "approve" ? "确认后将立即执行，重复确认不会重复创建记录。" : "拒绝后该请求不能再次执行。"}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction onClick={() => {
              if (confirmation) void act(confirmation.requestId, confirmation.action);
              setConfirmation(null);
            }}>{confirmation?.action === "approve" ? "批准并执行" : "确认拒绝"}</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}

function StatusBadge({ status }: { status: McpToolCall["approvalStatus"] }) {
  const destructive = ["REJECTED", "FAILED", "EXPIRED"].includes(status);
  return <Badge variant={destructive ? "destructive" : status === "EXECUTED" ? "default" : "secondary"}>{status}</Badge>;
}
