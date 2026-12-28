from datetime import datetime, timezone
from typing import Any
from bson import ObjectId
from fastapi import APIRouter, Depends, Request, Response
from fastapi.responses import JSONResponse
from pymongo import ReturnDocument
from pymongo.errors import DuplicateKeyError
from app.config import get_settings
from app.db import get_db
from app.schemas import (
    ApiException,
    LoginRequest,
    RegisterRequest,
    success_response,
    to_public_user,
)
from app.security import (
    dummy_verify,
    get_current_user,
    hash_password,
    issue_tokens,
    verify_password,
    verify_refresh_token,
)

router = APIRouter(prefix="/api/v1/auth", tags=["auth"])

COOKIE_NAME = "refreshToken"
COOKIE_PATH = "/api/v1/auth"
COOKIE_MAX_AGE = 7 * 24 * 60 * 60


def _set_refresh_cookie(response: Response, token: str) -> None:
    settings = get_settings()
    response.set_cookie(
        key=COOKIE_NAME,
        value=token,
        httponly=True,
        secure=settings.NODE_ENV == "production",
        samesite="strict",
        path=COOKIE_PATH,
        max_age=COOKIE_MAX_AGE,
    )


def _clear_refresh_cookie(response: Response) -> None:
    settings = get_settings()
    response.delete_cookie(
        key=COOKIE_NAME,
        httponly=True,
        secure=settings.NODE_ENV == "production",
        samesite="strict",
        path=COOKIE_PATH,
    )


@router.post("/register", status_code=201)
async def register(body: RegisterRequest, response: Response):
    db = get_db()
    now = datetime.now(timezone.utc)
    doc = {
        "name": body.name,
        "email": body.email,
        "password": hash_password(body.password),
        "refreshToken": None,
        "createdAt": now,
        "updatedAt": now,
    }
    try:
        result = await db.users.insert_one(doc)
    except DuplicateKeyError:
        msg = "An account with this email already exists"
        raise ApiException(409, msg, [{"field": "email", "message": msg}])

    user_id = str(result.inserted_id)
    access_token, refresh_token = issue_tokens(user_id, body.email)
    updated = await db.users.find_one_and_update(
        {"_id": result.inserted_id},
        {"$set": {"refreshToken": refresh_token, "updatedAt": now}},
        return_document=ReturnDocument.AFTER,
    )
    _set_refresh_cookie(response, refresh_token)
    response.headers["Cache-Control"] = "no-store"
    return success_response(
        "Account created",
        {"user": to_public_user(updated), "accessToken": access_token},
    )


@router.post("/login")
async def login(body: LoginRequest, response: Response):
    email = body.email.strip().lower()
    password = body.password
    if not email or "@" not in email or not password or len(password.encode("utf-8")) > 72:
        dummy_verify(password or "invalid")
        raise ApiException(401, "Invalid credentials")

    db = get_db()
    user = await db.users.find_one({"email": email})
    if not user:
        dummy_verify(password)
        raise ApiException(401, "Invalid credentials")

    if not verify_password(password, user["password"]):
        raise ApiException(401, "Invalid credentials")

    user_id = str(user["_id"])
    access_token, refresh_token = issue_tokens(user_id, user["email"])
    now = datetime.now(timezone.utc)
    updated = await db.users.find_one_and_update(
        {"_id": user["_id"]},
        {"$set": {"refreshToken": refresh_token, "updatedAt": now}},
        return_document=ReturnDocument.AFTER,
    )
    _set_refresh_cookie(response, refresh_token)
    response.headers["Cache-Control"] = "no-store"
    return success_response(
        "Login successful",
        {"user": to_public_user(updated), "accessToken": access_token},
    )


@router.post("/refresh")
async def refresh(request: Request, response: Response):
    token = request.cookies.get(COOKIE_NAME)
    if not token:
        raise ApiException(401, "Session expired. Please sign in again.")

    payload = verify_refresh_token(token)
    db = get_db()
    user = await db.users.find_one({"_id": ObjectId(payload["id"])})
    if not user or user.get("refreshToken") != token:
        raise ApiException(401, "Session expired. Please sign in again.")

    access_token, new_refresh_token = issue_tokens(str(user["_id"]), user["email"])
    updated = await db.users.find_one_and_update(
        {"_id": user["_id"], "refreshToken": token},
        {"$set": {"refreshToken": new_refresh_token, "updatedAt": datetime.now(timezone.utc)}},
        return_document=ReturnDocument.AFTER,
    )
    if not updated:
        raise ApiException(401, "Session expired. Please sign in again.")

    _set_refresh_cookie(response, new_refresh_token)
    response.headers["Cache-Control"] = "no-store"
    return success_response(
        "Session refreshed",
        {"user": to_public_user(updated), "accessToken": access_token},
    )


@router.post("/logout")
async def logout(request: Request, response: Response):
    token = request.cookies.get(COOKIE_NAME)
    if token:
        try:
            payload = verify_refresh_token(token)
            await get_db().users.find_one_and_update(
                {"_id": ObjectId(payload["id"]), "refreshToken": token},
                {"$set": {"refreshToken": None, "updatedAt": datetime.now(timezone.utc)}},
            )
        except ApiException:
            # Return 401 while still clearing the malformed/expired cookie.
            err_response = JSONResponse(
                status_code=401,
                content={"success": False, "message": "Invalid or expired token", "errors": []},
            )
            _clear_refresh_cookie(err_response)
            err_response.headers["Cache-Control"] = "no-store"
            return err_response

    _clear_refresh_cookie(response)
    response.headers["Cache-Control"] = "no-store"
    return success_response("Logged out", {})


@router.get("/me")
async def me(response: Response, user: dict[str, Any] = Depends(get_current_user)):
    response.headers["Cache-Control"] = "no-store"
    return success_response("Profile retrieved", {"user": to_public_user(user)})
