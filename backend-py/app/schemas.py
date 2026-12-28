from datetime import datetime
from typing import Any
from pydantic import BaseModel, EmailStr, Field, field_validator


def success_response(message: str, data: Any) -> dict[str, Any]:
    return {"success": True, "message": message, "data": data}


def error_response(message: str, errors: list[dict[str, str]] | None = None) -> dict[str, Any]:
    return {"success": False, "message": message, "errors": errors or []}


class ApiException(Exception):
    def __init__(self, status_code: int, message: str, errors: list[dict[str, str]] | None = None):
        super().__init__(message)
        self.status_code = status_code
        self.message = message
        self.errors = errors or []


class RegisterRequest(BaseModel):
    name: str
    email: EmailStr
    password: str

    @field_validator("name")
    @classmethod
    def validate_name(cls, v: str) -> str:
        v = v.strip()
        if len(v) < 2 or len(v) > 50:
            raise ValueError("Name must be 2-50 characters")
        return v

    @field_validator("email")
    @classmethod
    def normalize_email(cls, v: EmailStr) -> str:
        return str(v).strip().lower()

    @field_validator("password")
    @classmethod
    def validate_password(cls, v: str) -> str:
        if len(v) < 8:
            raise ValueError("Use at least 8 characters")
        if not any(c.isalpha() for c in v):
            raise ValueError("Include at least one letter")
        if not any(c.isdigit() for c in v):
            raise ValueError("Include at least one number")
        if len(v.encode("utf-8")) > 72:
            raise ValueError("Password must be at most 72 UTF-8 bytes")
        return v


class LoginRequest(BaseModel):
    email: str
    password: str


class SendMessageRequest(BaseModel):
    content: str = Field(...)
    conversation: str | None = None

    @field_validator("content")
    @classmethod
    def validate_content(cls, v: str) -> str:
        if not v or not v.strip():
            raise ValueError("Message content cannot be empty")
        return v


def to_iso(dt: datetime | None) -> str | None:
    if dt is None:
        return None
    return dt.isoformat().replace("+00:00", "Z")


def to_public_user(doc: dict[str, Any]) -> dict[str, Any]:
    return {
        "id": str(doc["_id"]),
        "name": doc["name"],
        "email": doc["email"],
        "createdAt": to_iso(doc.get("createdAt")),
    }


def to_public_conversation(doc: dict[str, Any]) -> dict[str, Any]:
    return {
        "_id": str(doc["_id"]),
        "user": str(doc["user"]),
        "title": doc.get("title", "New conversation"),
        "lastMessage": to_iso(doc.get("lastMessage")),
        "createdAt": to_iso(doc.get("createdAt")),
        "lastUpdate": to_iso(doc.get("lastUpdate")),
    }


def to_public_message(doc: dict[str, Any]) -> dict[str, Any]:
    return {
        "_id": str(doc["_id"]),
        "role": doc["role"],
        "content": doc["content"],
        "conversation": str(doc["conversation"]),
        "createdAt": to_iso(doc.get("createdAt")),
    }
