import asyncio
import logging
from typing import Any
from langchain_openai import ChatOpenAI
from langgraph.prebuilt import create_react_agent
from app.config import get_settings
from app.services.memory_tools import get_user_context, set_user_context

logger = logging.getLogger(__name__)

_cached_mcp_tools: list[Any] | None = None
_mcp_lock = asyncio.Lock()


def get_main_model() -> ChatOpenAI:
    settings = get_settings()
    return ChatOpenAI(
        api_key=settings.COHERE_API_KEY,
        model="command-a-plus-05-2026",
        base_url="https://api.cohere.com/compatibility/v1",
        streaming=True,
    )


async def get_mcp_tools() -> list[Any]:
    global _cached_mcp_tools
    if _cached_mcp_tools is not None:
        return _cached_mcp_tools

    settings = get_settings()
    if not settings.TAVILY_URL:
        return []

    async with _mcp_lock:
        if _cached_mcp_tools is not None:
            return _cached_mcp_tools
        try:
            from langchain_mcp_adapters.client import MultiServerMCPClient

            client = MultiServerMCPClient(
                {
                    "tavily": {
                        "url": settings.TAVILY_URL,
                        "transport": "streamable_http",
                    }
                }
            )
            tools = await client.get_tools()
            if tools:
                _cached_mcp_tools = tools
            return tools
        except Exception as exc:
            logger.warning("Failed to load Tavily MCP tools; continuing without them: %s", exc)
            return []


async def build_agent():
    mcp_tools = await get_mcp_tools()
    model = get_main_model()
    return create_react_agent(
        model=model,
        tools=[get_user_context, set_user_context, *mcp_tools],
    )


def chunk_text(content: Any) -> str:
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts: list[str] = []
        for part in content:
            if isinstance(part, str):
                parts.append(part)
            elif isinstance(part, dict) and isinstance(part.get("text"), str):
                parts.append(part["text"])
        return "".join(parts)
    return ""
