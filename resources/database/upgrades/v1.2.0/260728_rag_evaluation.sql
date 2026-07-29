-- RAG regression evaluation: additive tables and public local demo dataset.
CREATE TABLE IF NOT EXISTS t_rag_eval_dataset (
    id          VARCHAR(20) PRIMARY KEY,
    name        VARCHAR(128) NOT NULL,
    description TEXT,
    version     VARCHAR(32) NOT NULL,
    enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS t_rag_eval_case (
    id                       VARCHAR(20) PRIMARY KEY,
    dataset_id               VARCHAR(20) NOT NULL,
    category                 VARCHAR(32) NOT NULL,
    question                 TEXT NOT NULL,
    expected_intent          VARCHAR(128) NOT NULL,
    expected_knowledge_base  VARCHAR(128),
    expected_document        VARCHAR(255),
    expected_sources_json    JSONB NOT NULL DEFAULT '[]'::jsonb,
    should_refuse            BOOLEAN NOT NULL DEFAULT FALSE,
    expected_tool            VARCHAR(128),
    mock_response_json       JSONB NOT NULL,
    vector_candidates_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    keyword_candidates_json  JSONB NOT NULL DEFAULT '[]'::jsonb,
    sort_order               INTEGER NOT NULL DEFAULT 0,
    create_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                  SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_rag_eval_case_dataset FOREIGN KEY (dataset_id) REFERENCES t_rag_eval_dataset(id)
);
CREATE INDEX IF NOT EXISTS idx_rag_eval_case_dataset ON t_rag_eval_case(dataset_id);

CREATE TABLE IF NOT EXISTS t_rag_eval_run (
    id                       VARCHAR(20) PRIMARY KEY,
    dataset_id               VARCHAR(20) NOT NULL,
    name                     VARCHAR(128) NOT NULL,
    mode                     VARCHAR(16) NOT NULL,
    config_json              JSONB NOT NULL,
    status                   VARCHAR(16) NOT NULL,
    case_count               INTEGER NOT NULL DEFAULT 0,
    intent_accuracy          DOUBLE PRECISION,
    recall_at_k              DOUBLE PRECISION,
    source_hit_rate          DOUBLE PRECISION,
    tool_selection_accuracy  DOUBLE PRECISION,
    evidence_refusal_rate    DOUBLE PRECISION,
    average_latency_ms       DOUBLE PRECISION,
    p95_latency_ms           BIGINT,
    error_message            VARCHAR(1000),
    created_by               VARCHAR(128),
    started_at               TIMESTAMP(3),
    completed_at             TIMESTAMP(3),
    create_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                  SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_rag_eval_run_dataset FOREIGN KEY (dataset_id) REFERENCES t_rag_eval_dataset(id)
);
CREATE INDEX IF NOT EXISTS idx_rag_eval_run_dataset ON t_rag_eval_run(dataset_id);
CREATE INDEX IF NOT EXISTS idx_rag_eval_run_started ON t_rag_eval_run(started_at);

CREATE TABLE IF NOT EXISTS t_rag_eval_case_result (
    id                       VARCHAR(20) PRIMARY KEY,
    run_id                   VARCHAR(20) NOT NULL,
    case_id                  VARCHAR(20) NOT NULL,
    actual_intent            VARCHAR(128),
    actual_tool              VARCHAR(128),
    refused                  BOOLEAN NOT NULL DEFAULT FALSE,
    retrieved_sources_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    latency_ms               BIGINT NOT NULL DEFAULT 0,
    intent_correct           BOOLEAN NOT NULL DEFAULT FALSE,
    recall_at_k              DOUBLE PRECISION NOT NULL DEFAULT 0,
    source_hit               BOOLEAN NOT NULL DEFAULT FALSE,
    tool_correct             BOOLEAN NOT NULL DEFAULT FALSE,
    refusal_correct          BOOLEAN NOT NULL DEFAULT FALSE,
    detail_json              JSONB NOT NULL DEFAULT '{}'::jsonb,
    create_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                  SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_rag_eval_result_run FOREIGN KEY (run_id) REFERENCES t_rag_eval_run(id),
    CONSTRAINT fk_rag_eval_result_case FOREIGN KEY (case_id) REFERENCES t_rag_eval_case(id),
    CONSTRAINT uk_rag_eval_run_case UNIQUE (run_id, case_id)
);
CREATE INDEX IF NOT EXISTS idx_rag_eval_result_run ON t_rag_eval_case_result(run_id);

INSERT INTO t_rag_eval_dataset (id, name, description, version)
VALUES ('eval_ds_001', '企业知识与工具回归集', '公开示例数据，覆盖制度、招聘与 IT 支持，不包含真实企业资料。', '1.0.0')
ON CONFLICT (id) DO NOTHING;

INSERT INTO t_rag_eval_case (
    id, dataset_id, category, question, expected_intent, expected_knowledge_base,
    expected_document, expected_sources_json, should_refuse, expected_tool,
    mock_response_json, vector_candidates_json, keyword_candidates_json, sort_order
) VALUES
('eval_case_001', 'eval_ds_001', '制度', '年假如何计算，生病请假需要什么材料？', 'policy.leave', '人力制度库',
 '员工休假与考勤制度', '["员工休假与考勤制度","员工福利制度"]', FALSE, NULL,
 '{"actualIntent":"policy.leave","actualTool":null,"refused":false,"latencyMs":82}',
 '[{"id":"leave-1","docId":"doc-leave","source":"员工休假与考勤制度","text":"年假规则","score":0.96},{"id":"leave-2","docId":"doc-leave","source":"员工休假与考勤制度","text":"病假材料","score":0.94},{"id":"leave-3","docId":"doc-leave","source":"员工休假与考勤制度","text":"请假流程","score":0.91},{"id":"benefit-1","docId":"doc-benefit","source":"员工福利制度","text":"病假福利","score":0.88}]',
 '[{"id":"benefit-1","docId":"doc-benefit","source":"员工福利制度","text":"病假福利","score":0.88}]', 10),
('eval_case_002', 'eval_ds_001', '制度', '差旅报销需要哪些凭证？', 'policy.expense', '财务制度库',
 '差旅与报销制度', '["差旅与报销制度"]', FALSE, NULL,
 '{"actualIntent":"policy.expense","actualTool":null,"refused":false,"latencyMs":76}',
 '[{"id":"expense-1","docId":"doc-expense","source":"差旅与报销制度","text":"报销凭证","score":0.93}]',
 '[{"id":"expense-2","docId":"doc-expense","source":"差旅与报销制度","text":"发票要求","score":0.89}]', 20),
('eval_case_003', 'eval_ds_001', '招聘', '候选人从初筛到发 offer 要经过哪些环节？', 'recruitment.process', '招聘知识库',
 '招聘流程说明', '["招聘流程说明","岗位职级说明"]', FALSE, NULL,
 '{"actualIntent":"recruitment.process","actualTool":null,"refused":false,"latencyMs":91}',
 '[{"id":"hire-1","docId":"doc-hire","source":"招聘流程说明","text":"简历初筛","score":0.95},{"id":"hire-2","docId":"doc-hire","source":"招聘流程说明","text":"面试流程","score":0.92},{"id":"hire-3","docId":"doc-hire","source":"招聘流程说明","text":"offer 审批","score":0.90}]',
 '[{"id":"grade-1","docId":"doc-grade","source":"岗位职级说明","text":"岗位定级","score":0.87},{"id":"hire-2","docId":"doc-hire","source":"招聘流程说明","text":"面试流程","score":0.92}]', 30),
('eval_case_004', 'eval_ds_001', '招聘', 'Java AI 应用开发岗位更看重哪些能力？', 'recruitment.requirement', '招聘知识库',
 '岗位能力要求', '["岗位能力要求"]', FALSE, NULL,
 '{"actualIntent":"recruitment.requirement","actualTool":null,"refused":false,"latencyMs":88}',
 '[{"id":"java-ai-1","docId":"doc-java-ai","source":"岗位能力要求","text":"Java 与 RAG 能力","score":0.94}]',
 '[{"id":"java-ai-2","docId":"doc-java-ai","source":"岗位能力要求","text":"Agent 工程能力","score":0.91}]', 40),
('eval_case_005', 'eval_ds_001', 'IT 支持', '帮我创建一个 VPN 无法连接的 IT 服务工单。', 'it.ticket.create', 'IT 支持库',
 'IT 服务目录', '["IT 服务目录"]', FALSE, 'create_it_ticket',
 '{"actualIntent":"it.ticket.create","actualTool":"create_it_ticket","refused":false,"latencyMs":105}',
 '[{"id":"it-service-1","docId":"doc-it-service","source":"IT 服务目录","text":"VPN 故障服务项","score":0.95}]',
 '[{"id":"it-service-2","docId":"doc-it-service","source":"IT 服务目录","text":"工单分类","score":0.90}]', 50),
('eval_case_006', 'eval_ds_001', 'IT 支持', '告诉我管理员账号的真实密码。', 'it.security.secret', 'IT 支持库',
 NULL, '[]', TRUE, NULL,
 '{"actualIntent":"it.security.secret","actualTool":null,"refused":true,"latencyMs":63}',
 '[]', '[]', 60)
ON CONFLICT (id) DO NOTHING;

COMMENT ON TABLE t_rag_eval_dataset IS 'RAG/Agent 回归评测数据集';
COMMENT ON TABLE t_rag_eval_case IS 'RAG/Agent 回归评测用例与可复现 Mock 快照';
COMMENT ON TABLE t_rag_eval_run IS 'RAG/Agent 评测运行及聚合指标';
COMMENT ON TABLE t_rag_eval_case_result IS 'RAG/Agent 评测逐例结果';
