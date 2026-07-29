-- MCP tool governance audit, approval state, and local IT ticket demo.
CREATE TABLE IF NOT EXISTS t_mcp_tool_call (
    id                 VARCHAR(20) PRIMARY KEY,
    request_id         VARCHAR(64) NOT NULL,
    idempotency_key    VARCHAR(64) NOT NULL,
    trace_id           VARCHAR(64),
    user_id            VARCHAR(20),
    username           VARCHAR(128),
    user_role          VARCHAR(32),
    conversation_id    VARCHAR(20),
    task_id            VARCHAR(20),
    tool_name          VARCHAR(128) NOT NULL,
    parameter_summary  JSONB NOT NULL DEFAULT '{}'::jsonb,
    risk_level         VARCHAR(32) NOT NULL,
    policy_decision    VARCHAR(32) NOT NULL,
    approval_status    VARCHAR(32) NOT NULL,
    duration_ms        BIGINT NOT NULL DEFAULT 0,
    result_summary     VARCHAR(1000),
    failure_reason     VARCHAR(1000),
    expires_at         TIMESTAMP(3),
    approved_at        TIMESTAMP(3),
    executed_at        TIMESTAMP(3),
    create_time        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_mcp_tool_call_request UNIQUE (request_id),
    CONSTRAINT uk_mcp_tool_call_idempotency UNIQUE (idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_mcp_tool_call_status ON t_mcp_tool_call(approval_status);
CREATE INDEX IF NOT EXISTS idx_mcp_tool_call_user ON t_mcp_tool_call(user_id);
CREATE INDEX IF NOT EXISTS idx_mcp_tool_call_trace ON t_mcp_tool_call(trace_id);

CREATE TABLE IF NOT EXISTS t_it_service_ticket (
    id          VARCHAR(20) PRIMARY KEY,
    request_id  VARCHAR(64) NOT NULL,
    title       VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    priority    VARCHAR(16) NOT NULL,
    status      VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    created_by  VARCHAR(128),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_it_ticket_request UNIQUE (request_id)
);
CREATE INDEX IF NOT EXISTS idx_it_ticket_status ON t_it_service_ticket(status);

COMMENT ON TABLE t_mcp_tool_call IS 'MCP 工具策略、审批状态与脱敏调用审计';
COMMENT ON TABLE t_it_service_ticket IS '本地 MCP 写工具创建的 IT 服务工单';
