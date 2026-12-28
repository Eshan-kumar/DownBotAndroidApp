import uuid
from datetime import datetime, timedelta, timezone
from typing import Any
import bcrypt
import jwt
from bson import ObjectId
from fastapi import Depends, Request
from app.config import get_settings
from app.db import get_db
from app.schemas import ApiException

ISSUER = "downbot"
DUMMY_HASH = bcrypt.hashpw(b"downbot-timing-equalization", bcrypt.gensalt(rounds=10))


def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode("utf-8"), bcrypt.gensalt(rounds=10)).decode("utf-8")


def verify_password(password: str, hashed: str) -> bool:
    try:
        return bcrypt.checkpw(password.encode("utf-8"), hashed.encode("utf-8"))
    except ValueError:
        return False


def dummy_verify(password: str) -> None:
    try:
        bcrypt.checkpw(password.encode("utf-8")[:72], DUMMY_HASH)
    except ValueError:
        pass


def issue_tokens(user_id: str, email: str) -> tuple[str, str]:
    settings = get_settings()
    now = datetime.now(timezone.utc)
    access_payload = {
        "id": user_id,
        "email": email,
        "iss": ISSUER,
        "aud": "downbot:access",
        "jti": str(uuid.uuid4()),
        "iat": now,
        "exp": now + timedelta(minutes=15),
    }
    refresh_payload = {
        "id": user_id,
        "email": email,
        "iss": ISSUER,
        "aud": "downbot:refresh",
        "jti": str(uuid.uuid4()),
        "iat": now,
        "exp": now + timedelta(days=7),
    }
    access_token = jwt.encode(access_payload, settings.ACCESS_TOKEN_SECRET, algorithm="HS256")
    refresh_token = jwt.encode(refresh_payload, settings.REFRESH_TOKEN_SECRET, algorithm="HS256")
    return access_token, refresh_token


def _verify_token(token: str, secret: str, audience: str) -> dict[str, Any]:
    try:
        payload = jwt.decode(
            token,
            secret,
            algorithms=["HS256"],
            issuer=ISSUER,
            audience=audience,
        )
    except jwt.PyJWTError:
        raise ApiException(401, "Invalid or expired token")

    user_id = payload.get("id")
    email = payload.get("email")
    if not isinstance(user_id, str) or not ObjectId.is_valid(user_id) or not isinstance(email, str):
        raise ApiException(401, "Invalid or expired token")
    return payload


def verify_access_token(token: str) -> dict[str, Any]:
    return _verify_token(token, get_settings().ACCESS_TOKEN_SECRET, "downbot:access")


def verify_refresh_token(token: str) -> dict[str, Any]:
    return _verify_token(token, get_settings().REFRESH_TOKEN_SECRET, "downbot:refresh")


async def get_current_user(request: Request) -> dict[str, Any]:
    auth_header = request.headers.get("authorization", "")
    parts = auth_header.split(" ", 1)
    if len(parts) != 2 or parts[0].lower() != "bearer" or not parts[1].strip():
        raise ApiException(401, "Authentication required")

    payload = verify_access_token(parts[1].strip())
    db = get_db()
    user = await db.users.find_one({"_id": ObjectId(payload["id"])})
    if not user:
        raise ApiException(401, "Authentication required")
    return user
