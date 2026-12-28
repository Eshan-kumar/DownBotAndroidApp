import json
import logging
from datetime import datetime, timezone
from typing import Any
from bson import ObjectId
from fastapi import APIRouter, Depends, Request
from fastapi.responses import StreamingResponse
from langchain_core.messages import AIMessage, AIMessageChunk, HumanMessage, SystemMessage
from pymongo import ASCENDING, DESCENDING
from app.db import get_db
from app.schemas import (
    ApiException,
    SendMessageRequest,
    success_response,
    to_public_conversation,
    to_public_message,
)
from app.security import get_current_user
from app.services.ai_title import generate_title
from app.services.chat_agent import build_agent, chunk_text

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/v1/conversation", tags=["conversation"])


@router.post("/")
@router.post("")
async def handle_message(
    body: SendMessageRequest,
    request: Request,
    user: dict[str, Any] = Depends(get_current_user),
):
    db = get_db()
    user_oid = user["_id"]
    now = datetime.now(timezone.utc)

    if not body.conversation:
        title = await generate_title(body.content)
        conv_doc = {
            "user": user_oid,
            "title": title,
            "lastMessage": now,
            "createdAt": now,
            "lastUpdate": now,
        }
        inserted = await db.conversations.insert_one(conv_doc)
        conv_doc["_id"] = inserted.inserted_id
        conversation = conv_doc
    else:
        if not ObjectId.is_valid(body.conversation):
            raise ApiException(
                400,
                "Conversation must be a valid id",
                [{"field": "conversation", "message": "Conversation must be a valid id"}],
            )
        conversation = await db.conversations.find_one(
            {"_id": ObjectId(body.conversation), "user": user_oid}
        )
        if not conversation:
            raise ApiException(404, "Conversation not found")

    conv_oid = conversation["_id"]
    conv_id = str(conv_oid)

    history_docs = await (
        db.messages.find({"conversation": conv_oid})
        .sort("createdAt", ASCENDING)
        .to_list(length=None)
    )
    lc_messages = []
    for doc in history_docs:
        if doc.get("role") == "user":
            lc_messages.append(HumanMessage(content=doc["content"]))
        elif doc.get("role") == "assistant":
            lc_messages.append(AIMessage(content=doc["content"]))
    lc_messages.append(HumanMessage(content=body.content))

    user_msg_doc = {
        "role": "user",
        "content": body.content,
        "conversation": conv_oid,
        "createdAt": now,
    }
    await db.messages.insert_one(user_msg_doc)
    await db.conversations.update_one(
        {"_id": conv_oid},
        {"$set": {"lastMessage": now, "lastUpdate": now}},
    )

    agent = await build_agent()

    async def event_stream():
        # First SSE event matches Downbot's contract.
        yield f"data: {json.dumps({'conversationId': conv_id, 'title': conversation['title']})}\n\n"

        collected_parts: list[str] = []
        try:
            async for chunk, _metadata in agent.astream(
                {
                    "messages": [
                        SystemMessage(
                            content=(
                                f"- Your name is DownBot.\n"
                                f"- Current Date: {datetime.now(timezone.utc).isoformat()}"
                            )
                        ),
                        *lc_messages,
                    ]
                },
                stream_mode="messages",
                config={"configurable": {"user_id": str(user_oid)}},
            ):
                if await request.is_disconnected():
                    logger.info("Client disconnected during SSE stream for conversation %s", conv_id)
                    break

                if isinstance(chunk, AIMessageChunk):
                    text = chunk_text(chunk.content)
                    if text:
                        collected_parts.append(text)
                        yield f"data: {json.dumps({'chunk': text})}\n\n"
        except Exception as exc:
            logger.exception("Error while streaming AI response: %s", exc)
            yield f"data: {json.dumps({'error': 'Something went wrong while generating a response.'})}\n\n"
            return

        assistant_content = "".join(collected_parts)
        if assistant_content.strip():
            finished_at = datetime.now(timezone.utc)
            await db.messages.insert_one(
                {
                    "role": "assistant",
                    "content": assistant_content,
                    "conversation": conv_oid,
                    "createdAt": finished_at,
                }
            )
            await db.conversations.update_one(
                {"_id": conv_oid},
                {"$set": {"lastMessage": finished_at, "lastUpdate": finished_at}},
            )

    return StreamingResponse(
        event_stream(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )


@router.get("/")
@router.get("")
async def get_all_conversations(user: dict[str, Any] = Depends(get_current_user)):
    docs = await (
        get_db()
        .conversations.find({"user": user["_id"]})
        .sort("lastMessage", DESCENDING)
        .to_list(length=None)
    )
    return success_response(
        "Conversations fetched successfully",
        {"conversations": [to_public_conversation(doc) for doc in docs]},
    )


@router.get("/messages/{conversation_id}")
async def get_messages_by_conversation(
    conversation_id: str,
    user: dict[str, Any] = Depends(get_current_user),
):
    if not ObjectId.is_valid(conversation_id):
        raise ApiException(
            400,
            "Invalid conversation id",
            [{"field": "conversationId", "message": "Invalid conversation id"}],
        )

    db = get_db()
    conversation = await db.conversations.find_one(
        {"_id": ObjectId(conversation_id), "user": user["_id"]}
    )
    if not conversation:
        raise ApiException(404, "Conversation not found")

    docs = await (
        db.messages.find({"conversation": conversation["_id"]})
        .sort("createdAt", ASCENDING)
        .to_list(length=None)
    )
    return success_response(
        "Messages fetched successfully",
        {"messages": [to_public_message(doc) for doc in docs]},
    )
