import { api } from "@/services/api";

export interface EvaluationDataset {
  id: string;
  name: string;
  description?: string;
  version: string;
  caseCount: number;
}

export interface EvaluationMetrics {
  intentAccuracy: number;
  recallAtK: number;
  mrr: number;
  sourceHitRate: number;
  toolSelectionAccuracy: number;
  evidenceRefusalRate: number;
  averageLatencyMs: number;
  p95LatencyMs: number;
}

export interface EvaluationRun {
  id: string;
  datasetId: string;
  name: string;
  mode: string;
  status: string;
  caseCount: number;
  metrics: EvaluationMetrics;
  config: Record<string, unknown>;
  errorMessage?: string | null;
  createdBy?: string | null;
  startedAt?: string | null;
  completedAt?: string | null;
}

export interface EvaluationCaseResult {
  id: string;
  caseId: string;
  category: string;
  question: string;
  expectedKnowledgeBase?: string | null;
  expectedDocument?: string | null;
  expectedIntent: string;
  actualIntent?: string | null;
  expectedTool?: string | null;
  actualTool?: string | null;
  shouldRefuse: boolean;
  refused: boolean;
  expectedSources: string[];
  retrievedSources: string[];
  intentCorrect: boolean;
  recallAtK: number;
  reciprocalRank: number;
  sourceHit: boolean;
  toolCorrect: boolean;
  refusalCorrect: boolean;
  latencyMs: number;
}

export interface EvaluationRunDetail {
  run: EvaluationRun;
  results: EvaluationCaseResult[];
}

export interface EvaluationRunRequest {
  datasetId: string;
  name?: string;
  mode: "MOCK";
  retrievalMode: "VECTOR_ONLY" | "HYBRID";
  topK: number;
  rrfK: number;
  vectorWeight: number;
  keywordWeight: number;
  rerankThreshold: number;
  sourceDiversityEnabled: boolean;
  maxChunksPerDocument: number;
}

export interface EvaluationComparison {
  baselineRunId: string;
  candidateRunId: string;
  metrics: Record<string, { baseline: number; candidate: number; delta: number }>;
}

const basePath = "/admin/rag-evaluations";

export const listEvaluationDatasets = () =>
  api.get<EvaluationDataset[], EvaluationDataset[]>(`${basePath}/datasets`);

export const listEvaluationRuns = () =>
  api.get<EvaluationRun[], EvaluationRun[]>(`${basePath}/runs`);

export const createEvaluationRun = (request: EvaluationRunRequest) =>
  api.post<EvaluationRun, EvaluationRun>(`${basePath}/runs`, request);

export const getEvaluationRun = (runId: string) =>
  api.get<EvaluationRunDetail, EvaluationRunDetail>(`${basePath}/runs/${runId}`);

export const compareEvaluationRuns = (baselineRunId: string, candidateRunId: string) =>
  api.get<EvaluationComparison, EvaluationComparison>(`${basePath}/runs/compare`, {
    params: { baselineRunId, candidateRunId }
  });
