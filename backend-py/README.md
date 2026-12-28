# Downbot FastAPI Backend

Python + FastAPI + MongoDB (Motor) + LangChain + LangGraph + LangSmith backend matching the exact Downbot API contract (`/api/v1/auth` and `/api/v1/conversation`).

## Setup & Run

```powershell
cd backend-py
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
copy .env.example .env
# Fill in MONGODB_URI, ACCESS_TOKEN_SECRET, REFRESH_TOKEN_SECRET, GROQ_API_KEY, COHERE_API_KEY
uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```

Interactive Swagger docs: **http://127.0.0.1:8000/docs**  
Health check: **http://127.0.0.1:8000/health**

## Connecting the Android App

In `C:\Users\Eshan kumar\AndroidStudioProjects\DownBot\app\build.gradle.kts`, update:
```kotlin
buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8000/api/v1/\"")
```
(Or run Uvicorn on `--port 3000` to keep the Android app's existing URL unchanged!)

## LangSmith Tracing

Set these in `backend-py/.env`:
```env
LANGSMITH_TRACING=true
LANGSMITH_ENDPOINT=https://api.smith.langchain.com
LANGSMITH_API_KEY=<your-key>
LANGSMITH_PROJECT=downbot
```
All chat streams, title generation calls, and tool invocations will automatically trace to LangSmith.
