import { useCallback, useEffect, useMemo, useState } from "react";
import { BarChart3, CheckCircle2, GitCompareArrows, Play, RefreshCw, XCircle } from "lucide-react";
import { toast } from "sonner";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import {
  compareEvaluationRuns,
  createEvaluationRun,
  getEvaluationRun,
  listEvaluationDatasets,
  listEvaluationRuns,
  type EvaluationComparison,
  type EvaluationDataset,
  type EvaluationRun,
  type EvaluationRunDetail,
  type EvaluationRunRequest
} from "@/services/ragEvaluationService";
import { getErrorMessage } from "@/utils/error";

const percent = (value: number) => `${(value * 100).toFixed(1)}%`;
const metricLabels: Record<string, string> = {
  intentAccuracy: "意图准确率",
  recallAtK: "Recall@K",
  mrr: "MRR",
  sourceHitRate: "来源命中率",
  toolSelectionAccuracy: "工具选择准确率",
  evidenceRefusalRate: "无证据拒答率",
  averageLatencyMs: "平均延迟",
  p95LatencyMs: "P95 延迟"
};

const initialConfig: Omit<EvaluationRunRequest, "datasetId"> = {
  mode: "MOCK",
  retrievalMode: "VECTOR_ONLY",
  topK: 3,
  rrfK: 20,
  vectorWeight: 1,
  keywordWeight: 1,
  rerankThreshold: 0,
  sourceDiversityEnabled: false,
  maxChunksPerDocument: 2
};

export function RagEvaluationPage() {
  const [datasets, setDatasets] = useState<EvaluationDataset[]>([]);
  const [runs, setRuns] = useState<EvaluationRun[]>([]);
  const [datasetId, setDatasetId] = useState("");
  const [config, setConfig] = useState(initialConfig);
  const [detail, setDetail] = useState<EvaluationRunDetail | null>(null);
  const [baselineId, setBaselineId] = useState("");
  const [candidateId, setCandidateId] = useState("");
  const [comparison, setComparison] = useState<EvaluationComparison | null>(null);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  const successfulRuns = useMemo(() => runs.filter((run) => run.status === "SUCCESS"), [runs]);

  const loadPage = useCallback(async () => {
    setLoading(true);
    try {
      setErrorMessage("");
      const [datasetList, runList] = await Promise.all([listEvaluationDatasets(), listEvaluationRuns()]);
      setDatasets(datasetList);
      setRuns(runList);
      setDatasetId((current) => current || datasetList[0]?.id || "");
      if (runList[0]) {
        setDetail(await getEvaluationRun(runList[0].id));
      }
    } catch (error) {
      const message = getErrorMessage(error, "加载评测数据失败");
      setErrorMessage(message);
      toast.error(message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadPage();
  }, [loadPage]);

  const runEvaluation = async () => {
    if (!datasetId) return;
    setLoading(true);
    try {
      setErrorMessage("");
      const created = await createEvaluationRun({ datasetId, ...config });
      setDetail(await getEvaluationRun(created.id));
      setRuns(await listEvaluationRuns());
      toast.success("评测运行已完成");
    } catch (error) {
      const message = getErrorMessage(error, "评测运行失败");
      setErrorMessage(message);
      toast.error(message);
    } finally {
      setLoading(false);
    }
  };

  const openRun = async (runId: string) => {
    try {
      setDetail(await getEvaluationRun(runId));
    } catch (error) {
      toast.error(getErrorMessage(error, "加载运行详情失败"));
    }
  };

  const compareRuns = async () => {
    if (!baselineId || !candidateId || baselineId === candidateId) {
      toast.error("请选择两个不同的成功运行");
      return;
    }
    try {
      setComparison(await compareEvaluationRuns(baselineId, candidateId));
    } catch (error) {
      toast.error(getErrorMessage(error, "运行对比失败"));
    }
  };

  const metrics = detail?.run.metrics;
  const metricItems = metrics
    ? [
        ["意图准确率", percent(metrics.intentAccuracy)],
        ["Recall@K", percent(metrics.recallAtK)],
        ["MRR", metrics.mrr.toFixed(4)],
        ["来源命中率", percent(metrics.sourceHitRate)],
        ["工具选择准确率", percent(metrics.toolSelectionAccuracy)],
        ["无证据拒答率", percent(metrics.evidenceRefusalRate)],
        ["平均 / P95 延迟", `${metrics.averageLatencyMs.toFixed(1)} / ${metrics.p95LatencyMs} ms`]
      ]
    : [];

  return (
    <div className="admin-page space-y-6">
      <div className="admin-page-header">
        <div>
          <h1 className="admin-page-title text-balance">RAG 质量评测</h1>
          <p className="admin-page-subtitle text-pretty">企业知识与工具请求链路回归</p>
        </div>
        <Button variant="outline" onClick={loadPage} disabled={loading}>
          <RefreshCw className="mr-2 h-4 w-4" />刷新
        </Button>
      </div>

      {errorMessage ? <div role="alert" aria-live="polite" className="rounded-md border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{errorMessage}</div> : null}

      <section aria-busy={loading} className="border-y border-slate-200 bg-white py-5">
        <div className="grid gap-4 xl:grid-cols-[minmax(220px,1fr)_minmax(240px,1fr)_110px_140px_minmax(230px,1.2fr)_auto] xl:items-end">
          <label className="space-y-2 text-sm font-medium text-slate-700">
            数据集
            <Select value={datasetId} onValueChange={setDatasetId}>
              <SelectTrigger><SelectValue placeholder="选择数据集" /></SelectTrigger>
              <SelectContent>{datasets.map((item) => <SelectItem key={item.id} value={item.id}>{item.name} · {item.caseCount} 条</SelectItem>)}</SelectContent>
            </Select>
          </label>
          <div className="space-y-2 text-sm font-medium text-slate-700">
            检索模式
            <div className="grid h-10 grid-cols-2 rounded-md border border-slate-200 p-1">
              {(["VECTOR_ONLY", "HYBRID"] as const).map((mode) => (
                <button key={mode} type="button" onClick={() => setConfig((value) => ({ ...value, retrievalMode: mode }))}
                  className={`rounded text-xs font-medium ${config.retrievalMode === mode ? "bg-slate-900 text-white" : "text-slate-600 hover:bg-slate-100"}`}>
                  {mode === "VECTOR_ONLY" ? "纯向量" : "混合检索"}
                </button>
              ))}
            </div>
          </div>
          <label className="space-y-2 text-sm font-medium text-slate-700">TopK
            <Input type="number" min={1} max={50} value={config.topK} onChange={(event) => setConfig((value) => ({ ...value, topK: Number(event.target.value) }))} />
          </label>
          <label className="space-y-2 text-sm font-medium text-slate-700">Rerank 阈值
            <Input type="number" min={0} max={1} step={0.05} value={config.rerankThreshold} onChange={(event) => setConfig((value) => ({ ...value, rerankThreshold: Number(event.target.value) }))} />
          </label>
          <label className="flex h-10 items-center gap-3 rounded-md border border-slate-200 px-3">
            <Checkbox aria-label="启用来源多样性" checked={config.sourceDiversityEnabled} onCheckedChange={(checked) => setConfig((value) => ({ ...value, sourceDiversityEnabled: checked === true }))} />
            <span className="text-sm text-slate-700">来源多样性</span>
            <Input className="ml-auto h-8 w-16" type="number" min={1} disabled={!config.sourceDiversityEnabled} value={config.maxChunksPerDocument} onChange={(event) => setConfig((value) => ({ ...value, maxChunksPerDocument: Number(event.target.value) }))} />
          </label>
          <Button onClick={runEvaluation} disabled={loading || !datasetId}>
            <Play className="mr-2 h-4 w-4" />运行
          </Button>
        </div>
      </section>

      {detail && metrics ? (
        <>
          <section>
            <div className="mb-3 flex items-center justify-between">
              <div><h2 className="text-base font-semibold text-slate-900">{detail.run.name}</h2><p className="text-xs text-slate-500">{detail.run.id} · {String(detail.run.config.retrievalMode || "-")}</p></div>
              <Badge variant={detail.run.status === "SUCCESS" ? "default" : "destructive"}>{detail.run.status}</Badge>
            </div>
            <div className="grid grid-cols-2 gap-px overflow-hidden rounded-md border border-slate-200 bg-slate-200 md:grid-cols-3 xl:grid-cols-7">
              {metricItems.map(([label, value]) => <div key={label} className="min-h-24 bg-white p-4"><div className="text-xs text-slate-500">{label}</div><div className="mt-3 text-xl font-semibold text-slate-900">{value}</div></div>)}
            </div>
          </section>

          <section className="overflow-hidden rounded-md border border-slate-200 bg-white">
            <Table className="min-w-[900px]">
              <TableHeader><TableRow><TableHead>类别 / 问题</TableHead><TableHead>意图</TableHead><TableHead>来源</TableHead><TableHead>工具 / 拒答</TableHead><TableHead className="text-right">延迟</TableHead></TableRow></TableHeader>
              <TableBody>{detail.results.map((item) => (
                <TableRow key={item.id}>
                  <TableCell className="max-w-[360px]"><Badge variant="outline" className="mb-1">{item.category}</Badge><div className="whitespace-normal text-sm text-slate-800">{item.question}</div><div className="mt-1 whitespace-normal text-xs text-slate-500">{[item.expectedKnowledgeBase, item.expectedDocument].filter(Boolean).join(" · ") || "无预期知识来源"}</div></TableCell>
                  <TableCell><ResultMark ok={item.intentCorrect} /><div className="mt-1 whitespace-normal text-xs text-slate-500">{item.expectedIntent} → {item.actualIntent || "-"}</div></TableCell>
                  <TableCell><ResultMark ok={item.sourceHit} label={`${Math.round(item.recallAtK * 100)}%`} /><div className="mt-1 max-w-[280px] whitespace-normal text-xs text-slate-500">{item.retrievedSources.join("、") || "无来源"}</div></TableCell>
                  <TableCell><ResultMark ok={item.toolCorrect && item.refusalCorrect} /><div className="mt-1 text-xs text-slate-500">{item.actualTool || (item.refused ? "已拒答" : "无需工具")}</div></TableCell>
                  <TableCell className="text-right tabular-nums">{item.latencyMs} ms</TableCell>
                </TableRow>
              ))}</TableBody>
            </Table>
          </section>
        </>
      ) : null}

      <section className="grid gap-6 xl:grid-cols-[1.35fr_1fr]">
        <div className="overflow-hidden rounded-md border border-slate-200 bg-white">
          <div className="flex items-center gap-2 border-b border-slate-200 px-4 py-3 text-sm font-semibold"><BarChart3 className="h-4 w-4" />最近运行</div>
          <Table className="min-w-[640px]"><TableHeader><TableRow><TableHead>名称</TableHead><TableHead>配置</TableHead><TableHead>Recall@K</TableHead><TableHead>状态</TableHead></TableRow></TableHeader>
            <TableBody>{runs.map((run) => <TableRow key={run.id} className="cursor-pointer" onClick={() => openRun(run.id)}><TableCell>{run.name}<div className="text-xs text-slate-400">{run.id}</div></TableCell><TableCell className="text-xs">{String(run.config.retrievalMode || "-")} / TopK {String(run.config.topK || "-")}</TableCell><TableCell>{percent(run.metrics.recallAtK)}</TableCell><TableCell><Badge variant="outline">{run.status}</Badge></TableCell></TableRow>)}</TableBody>
          </Table>
        </div>
        <div className="rounded-md border border-slate-200 bg-white p-4">
          <div className="mb-4 flex items-center gap-2 text-sm font-semibold"><GitCompareArrows className="h-4 w-4" />运行对比</div>
          <div className="grid gap-3 sm:grid-cols-2">
            <RunSelect value={baselineId} onChange={setBaselineId} placeholder="基线运行" runs={successfulRuns} />
            <RunSelect value={candidateId} onChange={setCandidateId} placeholder="候选运行" runs={successfulRuns} />
          </div>
          <Button variant="outline" className="mt-3 w-full" onClick={compareRuns}>对比指标</Button>
          {comparison ? <div className="mt-4 divide-y divide-slate-100 border-t border-slate-200">{Object.entries(comparison.metrics).map(([key, item]) => <div key={key} className="grid grid-cols-[1fr_auto_auto] gap-3 py-2 text-sm"><span className="text-slate-600">{metricLabels[key] || key}</span><span className="tabular-nums text-slate-500">{item.baseline} → {item.candidate}</span><span className={`min-w-16 text-right font-medium tabular-nums ${item.delta >= 0 ? "text-emerald-600" : "text-rose-600"}`}>{item.delta >= 0 ? "+" : ""}{item.delta}</span></div>)}</div> : null}
        </div>
      </section>
    </div>
  );
}

function ResultMark({ ok, label }: { ok: boolean; label?: string }) {
  return <span className={`inline-flex items-center gap-1 text-xs font-medium ${ok ? "text-emerald-600" : "text-rose-600"}`}>{ok ? <CheckCircle2 className="h-4 w-4" /> : <XCircle className="h-4 w-4" />}{label || (ok ? "命中" : "未命中")}</span>;
}

function RunSelect({ value, onChange, placeholder, runs }: { value: string; onChange: (value: string) => void; placeholder: string; runs: EvaluationRun[] }) {
  return <Select value={value} onValueChange={onChange}><SelectTrigger><SelectValue placeholder={placeholder} /></SelectTrigger><SelectContent>{runs.map((run) => <SelectItem key={run.id} value={run.id}>{run.name}</SelectItem>)}</SelectContent></Select>;
}
