from motor.motor_asyncio import AsyncIOMotorClient, AsyncIOMotorDatabase
from pymongo import ASCENDING, DESCENDING
from app.config import get_settings

_client: AsyncIOMotorClient | None = None
_db: AsyncIOMotorDatabase | None = None


async def connect_db() -> None:
    global _client, _db
    settings = get_settings()
    _client = AsyncIOMotorClient(settings.MONGODB_URI, serverSelectionTimeoutMS=10000)
    # Use DB from URI if present, otherwise default to "downbot".
    default_db = _client.get_default_database(default="downbot")
    _db = default_db

    # Ensure indexes match the existing Mongoose models (and collections: users, conversations, messages, contexts).
    await _db.users.create_index([("email", ASCENDING)], unique=True)
    await _db.conversations.create_index([("user", ASCENDING), ("lastMessage", DESCENDING)])
    await _db.messages.create_index([("conversation", ASCENDING), ("createdAt", ASCENDING)])
    await _db.contexts.create_index([("user", ASCENDING)], unique=True)


async def disconnect_db() -> None:
    global _client, _db
    if _client is not None:
        _client.close()
    _client = None
    _db = None


def get_db() -> AsyncIOMotorDatabase:
    if _db is None:
        raise RuntimeError("Database is not initialized")
    return _db
