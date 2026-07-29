"""Generate the focused AI Agent resume PDF from the reviewed Markdown content."""

from pathlib import Path

from reportlab.lib import colors
from reportlab.lib.enums import TA_LEFT
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import KeepTogether, Paragraph, SimpleDocTemplate, Spacer


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output" / "pdf" / "吴子豪-AI-Agent简历.pdf"
FONT = Path(r"C:\Windows\Fonts\STXIHEI.TTF")


def text(value: str) -> str:
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def build_pdf() -> None:
    if not FONT.exists():
        raise FileNotFoundError(f"Chinese font not found: {FONT}")

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    pdfmetrics.registerFont(TTFont("ResumeChinese", str(FONT)))

    styles = getSampleStyleSheet()
    base = ParagraphStyle(
        "Base",
        parent=styles["BodyText"],
        fontName="ResumeChinese",
        fontSize=8.35,
        leading=12.2,
        textColor=colors.HexColor("#1F2937"),
        alignment=TA_LEFT,
        spaceAfter=0,
    )
    name = ParagraphStyle(
        "Name",
        parent=base,
        fontSize=21,
        leading=24,
        textColor=colors.HexColor("#111827"),
    )
    contact = ParagraphStyle(
        "Contact", parent=base, fontSize=8.6, leading=13, textColor=colors.HexColor("#4B5563")
    )
    intention = ParagraphStyle(
        "Intention", parent=base, fontSize=9.3, leading=14, textColor=colors.HexColor("#0F766E")
    )
    section = ParagraphStyle(
        "Section",
        parent=base,
        fontSize=11.2,
        leading=16,
        textColor=colors.HexColor("#0F766E"),
        spaceBefore=6,
        spaceAfter=3,
        borderWidth=0.55,
        borderColor=colors.HexColor("#99F6E4"),
        borderPadding=(0, 0, 2, 0),
        borderBottom=1,
    )
    subheading = ParagraphStyle(
        "Subheading", parent=base, fontSize=9.4, leading=14, textColor=colors.HexColor("#111827")
    )
    bullet = ParagraphStyle("Bullet", parent=base, leftIndent=10, firstLineIndent=-8, spaceAfter=1.2)

    doc = SimpleDocTemplate(
        str(OUTPUT),
        pagesize=A4,
        leftMargin=16 * mm,
        rightMargin=16 * mm,
        topMargin=13 * mm,
        bottomMargin=11 * mm,
        title="吴子豪 - AI Agent 简历",
        author="吴子豪",
    )
    story = [
        Paragraph("吴子豪", name),
        Spacer(1, 2),
        Paragraph("电话：18174338948　|　邮箱：1360520870@qq.com　|　GitHub：github.com/wuzhdcm　|　湖南省岳阳市", contact),
        Spacer(1, 3),
        Paragraph("求职意向：AI Agent 开发工程师 / Java AI 应用开发工程师", intention),
        Paragraph("个人优势", section),
    ]

    for item in [
        "具备 AI Agent 应用落地经验，能够以 Java 和 Spring Boot 搭建从自然语言需求理解、任务规划、工具调用、结果持久化到流式交付的完整执行链路。",
        "熟悉 MCP、SSE、Prompt 编排、Tool Calling、多轮会话记忆、模型路由与 Trace，能将模型能力稳定接入实际业务流程。",
        "关注 Agent 的工程化质量，实践过应用级会话隔离、工具注册与权限边界、用户级限流、服务实例缓存、异步构建部署及可预览结果交付。",
    ]:
        story.append(Paragraph(f"• {text(item)}", bullet))

    story.extend(
        [
            Paragraph("教育经历", section),
            Paragraph("湖南理工大学　软件工程　本科", subheading),
            Paragraph("• 湖南省第 21 届大学生计算机程序设计竞赛三等奖", bullet),
            Paragraph("专业技能", section),
        ]
    )
    for label, detail in [
        ("AI Agent", "熟悉 MCP、Prompt 编排、Tool Calling、Agent 工作流、多轮会话记忆、SSE 流式输出、模型路由与 Trace。"),
        ("Java 工程", "熟悉 Java、Spring Boot、Spring MVC、Spring AOP、RESTful API、统一响应、全局异常处理与参数校验。"),
        ("数据与稳定性", "熟悉 MySQL、Redis、Caffeine、Redisson，实践过会话存储、应用级上下文隔离、本地缓存和用户级限流。"),
        ("交付与协作", "了解 React、TypeScript、Vite、Nginx、腾讯云 COS；熟悉 Codex、Claude Code、Cursor 等 Agent 编程工具。"),
    ]:
        story.append(Paragraph(f"• <b>{label}：</b>{text(detail)}", bullet))

    story.extend(
        [
            Paragraph("实习经历", section),
            Paragraph("岳阳智标电子科技有限公司　后端开发实习生　2025/09 - 2025/12", subheading),
        ]
    )
    for item in [
        "参与电子桌贴管理系统后端开发，服务会议桌牌场景，支持小程序通过蓝牙向水墨屏桌牌下发图片、模板和会议人员展示内容。",
        "基于 RuoYi、Spring Boot、MyBatis 开发设备、模板、会议、参会人员等业务接口，按 Controller、Service、Mapper、XML 分层完成实现。",
        "配合小程序端完成接口联调，围绕图片内容、设备绑定和会议桌牌数据完成参数校验、统一响应、权限校验与异常排查。",
    ]:
        story.append(Paragraph(f"• {text(item)}", bullet))

    project = [
        Paragraph("项目经历", section),
        Paragraph("企业知识与工具智能体（Ragent 二次开发）", subheading),
        Paragraph("项目说明：README.resume.md", contact),
        Paragraph(
            "<b>项目介绍：</b>基于 Spring Boot 3、React、MCP Java SDK 的企业知识与工具智能体。系统将知识检索作为 Agent 的上下文能力，并通过意图路由选择知识问答、业务工具调用或澄清追问，支持多轮记忆、流式交互、模型容错和全链路追踪。",
            base,
        ),
    ]
    for item in [
        "设计流式 Agent 编排链路：加载会话记忆后依次进行问题改写与拆分、意图解析、歧义引导、知识/工具上下文组装、Prompt 构建和模型流式输出。",
        "接入 MCP 协议：启动时连接远端 MCP Server 并自动发现、注册工具；按意图并行调度工具调用，使天气、票务、销售和联网搜索等能力可按配置扩展。",
        "实现模型驱动的工具参数提取与校验：仅在参数完整、合法时执行工具；缺少必填参数时跳过调用并向用户发起澄清，避免模型编造参数或产生无效调用。",
        "以 conversationId + userId 作为会话边界，异步加载摘要和历史消息，并在追加消息时触发摘要压缩，平衡多轮上下文完整性与 Token 成本。",
        "构建模型路由与容错：根据模型能力选择候选模型，记录成功/失败健康状态，在调用失败时自动降级至下一个候选。",
        "通过 SSE 推送回答、来源和任务状态；使用任务管理器绑定取消句柄，并以 Trace 注解记录问题改写、检索、模型首包等节点。",
    ]:
        project.append(Paragraph(f"• {text(item)}", bullet))
    story.append(KeepTogether(project))

    doc.build(story)


if __name__ == "__main__":
    build_pdf()
