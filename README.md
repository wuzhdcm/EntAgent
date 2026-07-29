# EntAgent

> 面向企业知识库与业务工具的 RAG 智能体平台。

EntAgent 将文档解析、知识库构建、多通道检索、流式问答、MCP 工具调用和运行观测整合为完整的智能体链路。项目提供 React 管理端与 Spring Boot 后端，适合用于企业内部知识问答、文档检索和受治理的工具调用场景。

![EntAgent 架构](assets/ragent-architecture.svg)

## 核心能力

- **知识库构建**：支持文档上传、文本提取、分块、向量化、对象存储与任务化入库；可接入 MinerU 解析 PDF、Word 和 PPT。
- **RAG 问答**：支持查询改写、意图识别、向量/关键词/图谱/联网检索、RRF 融合、Rerank、来源去重与引用，以及 SSE 流式输出。
- **会话体验**：提供多轮上下文、记忆摘要、问题推荐、消息反馈和可取消的流式会话。
- **模型路由**：兼容百炼、SiliconFlow、AIHubMix 与 Ollama 的 OpenAI 兼容接口，支持 Chat、Embedding、Rerank 和视觉模型的优先级路由、健康检查、熔断与降级。
- **MCP 工具**：内置天气、工单、销售、联网检索等 MCP 示例工具，并支持写操作的参数证据校验、角色授权、风险分级、审批与幂等控制。
- **运营与评测**：提供知识库、入库流水线、模型健康、检索 Trace、RAG 评测、仪表盘和审计日志等管理能力。

## 技术栈

| 模块    | 技术                                                                  |
| ----- | ------------------------------------------------------------------- |
| 后端    | Java 17、Spring Boot 3.5、MyBatis-Plus、Sa-Token、Redisson、RocketMQ     |
| 检索与存储 | PostgreSQL + pgvector、Milvus（可选）、Redis、MinIO / S3、Elasticsearch（可选） |
| AI 集成 | OpenAI 兼容接口、Ollama、MCP Java SDK、Apache Tika、MinerU（可选）              |
| 前端    | React 18、TypeScript、Vite、Tailwind CSS、Radix UI                      |

## 项目结构

```text
.
|- bootstrap/       # 主应用：业务 API、知识库、RAG、评测和 MCP 治理
|- framework/       # 通用能力：异常处理、SSE、Trace、上下文、幂等和消息队列
|- infra-ai/        # 模型客户端、路由、健康检查和流式适配
|- mcp-server/      # 独立 MCP 服务与示例工具
|- frontend/        # React 聊天与管理端
|- resources/       # 数据库脚本、Docker Compose 与示例知识文档
|- scripts/         # 本地服务启动、停止、验证脚本
`- assets/          # README 与项目演示图片
```

## 环境要求

- JDK 17
- Node.js 18+ 与 npm
- PostgreSQL、Redis、RocketMQ、MinIO / S3
- Maven 3.9+，或使用仓库内的 Maven Wrapper
- 可选：Milvus、Elasticsearch、MinerU、LightRAG

默认配置使用 PostgreSQL 向量库，因此 Milvus 并非必需。Windows 一键启动脚本依赖 WSL 2 的 Ubuntu，且默认在 WSL 中启动 PostgreSQL、Redis、RocketMQ 和 MinIO。

## 快速开始

### 1. 初始化数据库

新环境按以下顺序执行脚本。已有库请按文件名顺序执行 `resources/database/upgrades/` 下的增量脚本。

```powershell
psql -U postgres -d ragent -f resources/database/schema_pg.sql
psql -U postgres -d ragent -f resources/database/init_data_pg.sql
```

### 2. 配置模型密钥

将示例配置复制到 WSL，并填入实际密钥。密钥文件不应提交到仓库。

```bash
sudo mkdir -p /etc/ragent
sudo cp scripts/local-services/ragent.env.example /etc/ragent/ragent.env
sudo chmod 600 /etc/ragent/ragent.env
sudoedit /etc/ragent/ragent.env
```

知识问答至少需要可用的 Chat 和 Embedding 模型。默认可配置百炼、SiliconFlow、AIHubMix，或使用本地 Ollama；默认 Ollama 模型为 `qwen3:8b-fp16` 与 `qwen3-embedding:8b-fp16`。

### 3. 安装并构建

```powershell
.\mvnw.cmd clean package -DskipTests

Set-Location frontend
npm ci
Set-Location ..
```

### 4. 启动本地环境

```powershell
powershell -ExecutionPolicy Bypass -File scripts/local-services/start-all.ps1
```

启动成功后可访问：

| 服务            | 地址                                  |
| ------------- | ----------------------------------- |
| 前端            | <http://127.0.0.1:5173>             |
| 后端 API        | <http://127.0.0.1:9090/api/ragent/> |
| MCP Server    | <http://127.0.0.1:9099/mcp>         |
| MinIO Console | <http://127.0.0.1:9001>             |

本地初始化管理员账号为 `admin/admin`，请在首次登录后修改密码。停止服务：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/local-services/stop-all.ps1
```

## 手动启动

在基础设施服务已就绪的情况下，可分别启动主后端、MCP 服务和前端：

```powershell
# 主后端
.\mvnw.cmd -pl bootstrap -am spring-boot:run

# MCP 服务
.\mvnw.cmd -pl mcp-server spring-boot:run

# 前端
Set-Location frontend
npm run dev
```

主要配置位于 `bootstrap/src/main/resources/application.yaml`：

- 服务端口与 API 前缀：`9090`、`/api/ragent`
- 数据源、Redis、对象存储与 RocketMQ 地址
- 向量库、检索通道、Rerank 和来源多样性策略
- 模型供应商、候选模型和路由层级
- MCP 服务地址、工具风险级别与角色策略

生产环境请通过环境变量或外部配置覆盖本地默认凭据与服务地址。

## 验证

```powershell
# 后端测试
.\mvnw.cmd test

# 前端质量检查与构建
Set-Location frontend
npm run lint
npm run build
```

配置真实模型后，可检测模型连通性：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/local-services/check-model-readiness.ps1 -Strict
```

仓库还提供以下针对关键链路的验证脚本：

```text
scripts/local-services/verify-rag-evaluation.sh
scripts/local-services/verify-mcp-governance.sh
scripts/local-services/verify-real-chat-flows.sh
```

## MCP 写操作治理

对 `create_it_ticket` 等写操作，EntAgent 在实际调用前会校验关键参数是否能在用户输入中找到明确证据，并按工具风险与用户角色判定是否允许执行。需要审批的调用会进入 `PENDING_APPROVAL` 状态，管理员批准后才会执行；`requestId` 用于确保重复审批不会造成重复写入。

本地治理演示端点默认关闭。仅用于演示时，可在环境变量中设置 `RAGENT_GOVERNANCE_DEMO_ENABLED=true`；该配置不应直接用于生产环境。

## 安全提示

- 不要提交模型 API Key、对象存储密钥或生产数据库密码。
- 默认的本地数据库、Redis 和 MinIO 凭据仅适用于开发环境，部署前必须替换。
- 生产环境应使用外部配置、最小权限访问控制、TLS 和受限网络边界。
