import asyncio
import logging
import re
from langchain_core.messages import HumanMessage, SystemMessage
from langchain_groq import ChatGroq
from pydantic import BaseModel, Field
from app.config import get_settings

logger = logging.getLogger(__name__)
TITLE_TIMEOUT_SECONDS = 5.0
FALLBACK_TITLE_MAX_LENGTH = 40


class GeneratedTitle(BaseModel):
    title: str = Field(
        min_length=1,
        max_length=60,
        description="Concise title for the conversation based on the user's message",
    )


def _build_fallback_title(message: str) -> str:
    if not isinstance(message, str):
        return "New conversation"
    single_line = re.sub(r"\s+", " ", message).strip()
    if not single_line:
        return "New conversation"
    return single_line[:FALLBACK_TITLE_MAX_LENGTH].strip() or "New conversation"


def _get_structured_model():
    settings = get_settings()
    model = ChatGroq(
        model="qwen/qwen3.8-27b",
        api_key=settings.GROQ_API_KEY,
    )
    return model.with_structured_output(GeneratedTitle)


async def generate_title(message: str) -> str:
    system_message = SystemMessage(
        content=(
            "You are an AI assistant that generates a concise and relevant title "
            "for a conversation based on the user's message.\n\n"
            "Guidelines:\n"
            "- Concise and relevant to the user's message.\n"
            "- No longer than 60 characters.\n"
            "- Avoid generic titles like 'Chat' or 'Conversation'.\n"
            "- Focus on the main topic or intent."
        )
    )
    human_message = HumanMessage(content=message)

    try:
        structured_model = _get_structured_model()
        result = await asyncio.wait_for(
            structured_model.ainvoke([system_message, human_message]),
            timeout=TITLE_TIMEOUT_SECONDS,
        )
        title = result.title.strip() if result and isinstance(result.title, str) else ""
        if title:
            return title[:60]
        logger.warning("AI title generation returned an empty title; using fallback.")
    except Exception as exc:
        logger.warning("AI title generation failed; using fallback: %s", exc)

    return _build_fallback_title(message)
