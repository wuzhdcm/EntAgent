from pathlib import Path
from shutil import copy2

from docx import Document


SOURCE = Path(r"C:\Users\13605\Desktop\Java简历.docx")
OUTPUT = Path(r"C:\Users\13605\Desktop\ragent\output\doc\吴子豪-Java-Agent简历.docx")


PROJECT_TITLE = "企业知识与工具智能体"
PROJECT_SOURCE = "基于 Ragent 二次开发"
PERSONAL_ADVANTAGES = [
    "• 具备 Java Agent 应用开发实践，基于 Spring Boot、LangChain4j、LangGraph4j 和 MCP 完成代码生成、企业知识问答与工具调用等场景。",
    "• 熟悉 RAG 基础链路：文档解析、切分、Embedding、pgvector、混合检索、Rerank 和来源引用；能结合意图路由、Prompt、上下文与多轮记忆编排 Agent。",
    "• 具备 Agent 工程化意识，实践过 SSE 流式输出、工具 Schema 校验、Trace、模型路由、Redis/Caffeine 缓存和用户级限流。",
]

SKILLS = [
    "• Java 后端：熟悉 Java 基础、集合、异常处理、Spring Boot、Spring MVC、Spring AOP，能完成 RESTful 接口、参数校验、权限控制和全局异常处理。",
    "• 数据与检索：熟悉 PostgreSQL/pgvector、MySQL、MyBatis-Plus、Redis、Spring Cache、Caffeine、Redisson，实践过向量检索、会话存储和分布式限流。",
    "• AI Agent：熟悉 LangChain4j、LangGraph4j、RAG、MCP、Prompt 编排、Tool Calling、多轮记忆、SSE、Trace 和模型路由；具备 Python 基础，了解 LangChain、LlamaIndex 等 Agent 开发生态。",
    "• 前端技术：了解 HTML、CSS、JavaScript、Vue 3、React、TypeScript、Vite、Pinia、Vue Router，能配合完成前后端联调和基础页面开发。",
    "• 工程与工具：了解 Nginx、腾讯云 COS、WebSocket、Knife4j；熟悉 Codex、Claude Code、Cursor 等 Agent 编程工具，能用于上下文分析、代码生成和问题排查。",
]

FIRST_PROJECT_LINES = [
    "• 项目介绍：基于 Spring Boot 3 + Java 21 + LangChain4j/LangGraph4j 的 AI 代码生成平台，支持用户通过自然语言创建网站应用，并完成需求理解、代码生成、文件落盘、构建部署和在线预览。",
    "• 负责应用创建和 Agent 对话生成链路，基于 LangChain4j 和 LangGraph4j 编排需求分析、工具调用、代码生成和结果保存，并按需求选择 HTML、多文件或 Vue 生成模式。",
    "• 基于 RedisChatMemoryStore 和数据库历史记录按 appId 隔离多轮记忆；封装文件读写、修改、删除和目录遍历工具，通过 ToolManager 统一注册供 Agent 调用。",
    "• 基于 SSE + Reactor Flux 实现模型流式输出，使用 Caffeine 缓存 AI 服务实例、Redisson 实现用户级限流，并完成生成项目构建、静态部署、在线预览和 COS 截图上传。",
]

SECOND_PROJECT_LINES = [
    "• 项目介绍：基于 Spring Boot、PostgreSQL/pgvector 和 MCP 的企业知识与工具智能体，面向制度、招聘和 IT 支持场景，支持知识库问答、来源引用和本地 IT 工单创建。",
    "• 基于文档解析模块处理 PDF、Word、Excel、Markdown 等文件；按文档结构或固定长度进行文本切分，调用 Embedding 模型生成向量并写入 pgvector，完成企业知识库入库。",
    "• 基于向量检索和关键词检索进行多路召回，使用 RRF 融合与 Rerank 重排命中文本；将结果组装为上下文并返回来源文件，使用 Mock 评测回归召回和来源命中指标。",
    "• 基于 Agent 意图路由选择直接问答、RAG 检索、MCP 工具调用或缺参澄清；工具参数经 Schema 校验后执行，通过 SSE 返回回答和调用状态，并使用 Trace 记录链路耗时。",
    "• 基于 MCP Schema 校验实现工具参数校验、缺参澄清、风险分级、人工确认和本地 IT 工单创建；使用 requestId 避免重复确认造成重复执行。",
]


def replace_paragraph(paragraph, text):
    first_run = paragraph.runs[0]
    first_run.text = text
    for run in paragraph.runs[1:]:
        run.text = ""


def remove_paragraph(paragraph):
    paragraph._element.getparent().remove(paragraph._element)


def main():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    copy2(SOURCE, OUTPUT)
    document = Document(OUTPUT)

    for index, text in enumerate(PERSONAL_ADVANTAGES, start=1):
        replace_paragraph(document.paragraphs[index], text)
    for index, text in enumerate(SKILLS, start=7):
        replace_paragraph(document.paragraphs[index], text)
    for index, text in enumerate(FIRST_PROJECT_LINES, start=20):
        replace_paragraph(document.paragraphs[index], text)
    for index in range(27, 23, -1):
        remove_paragraph(document.paragraphs[index])

    replace_paragraph(document.tables[4].cell(0, 0).paragraphs[0], PROJECT_TITLE)
    replace_paragraph(document.tables[4].cell(0, 1).paragraphs[0], PROJECT_SOURCE)

    for index, line in enumerate(SECOND_PROJECT_LINES, start=24):
        replace_paragraph(document.paragraphs[index], line)
    for index in range(30, 24 + len(SECOND_PROJECT_LINES) - 1, -1):
        remove_paragraph(document.paragraphs[index])

    document.save(OUTPUT)
    print(OUTPUT)


if __name__ == "__main__":
    main()
