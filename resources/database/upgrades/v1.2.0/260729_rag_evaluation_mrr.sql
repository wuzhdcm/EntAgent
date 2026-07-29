-- Add MRR while retaining historical evaluation runs and per-case results.
ALTER TABLE t_rag_eval_run
    ADD COLUMN IF NOT EXISTS mrr DOUBLE PRECISION;

ALTER TABLE t_rag_eval_case_result
    ADD COLUMN IF NOT EXISTS reciprocal_rank DOUBLE PRECISION NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_rag_eval_run.mrr IS 'Expected-source document-level mean reciprocal rank';
COMMENT ON COLUMN t_rag_eval_case_result.reciprocal_rank IS 'Reciprocal rank of the first expected source';
