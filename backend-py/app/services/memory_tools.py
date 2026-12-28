from datetime import datetime, timezone
from bson import ObjectId
from langchain_core.runnables import RunnableConfig
from langchain_core.tools import tool
from pymongo import ReturnDocument
from app.db import get_db


@tool
async def get_user_context(config: RunnableConfig) -> str:
    """Use this tool to get the current user's saved long-term context."""
    user_id = (config or {}).get("configurable", {}).get("user_id")
    if not user_id or not ObjectId.is_valid(str(user_id)):
        return ""

    doc = await get_db().contexts.find_one(
        {"user": ObjectId(str(user_id))},
        {"context": 1},
    )
    if not doc or not isinstance(doc.get("context"), str):
        return ""
    return doc["context"].strip()


@tool
async def set_user_context(context: str, config: RunnableConfig) -> str:
    """
    Create or update the current user's long-term context.
    Use this when you learn something durable about the user that should persist across sessions.
    """
    user_id = (config or {}).get("configurable", {}).get("user_id")
    if not user_id or not ObjectId.is_valid(str(user_id)):
        return ""
    cleaned = (context or "").strip()
    if not cleaned:
        return ""

    now = datetime.now(timezone.utc)
    updated = await get_db().contexts.find_one_and_update(
        {"user": ObjectId(str(user_id))},
        {
            "$set": {"context": cleaned, "updatedAt": now},
            "$setOnInsert": {"createdAt": now},
        },
        upsert=True,
        return_document=ReturnDocument.AFTER,
    )
    return updated.get("context", "") if updated else ""
