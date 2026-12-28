from functools import lru_cache
from urllib.parse import urlparse
from dotenv import load_dotenv
from pydantic import field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

# Populate os.environ so SDKs like LangSmith pick up LANGSMITH_* variables from .env.
load_dotenv()


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    NODE_ENV: str = "development"
    PORT: int = 3000
    MONGODB_URI: str
    ACCESS_TOKEN_SECRET: str
    REFRESH_TOKEN_SECRET: str
    GROQ_API_KEY: str
    COHERE_API_KEY: str
    TAVILY_URL: str | None = None

    # Optional LangSmith settings (also read directly from os.environ by LangSmith SDK)
    LANGSMITH_TRACING: bool = False
    LANGSMITH_ENDPOINT: str = "https://api.smith.langchain.com"
    LANGSMITH_API_KEY: str | None = None
    LANGSMITH_PROJECT: str = "downbot"

    @field_validator("NODE_ENV")
    @classmethod
    def validate_node_env(cls, v: str) -> str:
        if v not in {"development", "test", "production"}:
            raise ValueError("NODE_ENV must be development, test, or production")
        return v

    @field_validator("MONGODB_URI")
    @classmethod
    def validate_mongo_uri(cls, v: str) -> str:
        v = v.strip()
        if not v.startswith(("mongodb://", "mongodb+srv://")):
            raise ValueError("MONGODB_URI must be a MongoDB connection string")
        return v

    @field_validator("ACCESS_TOKEN_SECRET", "REFRESH_TOKEN_SECRET")
    @classmethod
    def validate_secret(cls, v: str) -> str:
        if len(v.strip()) < 32:
            raise ValueError("JWT secrets must contain at least 32 characters")
        return v

    @field_validator("GROQ_API_KEY", "COHERE_API_KEY")
    @classmethod
    def validate_non_empty(cls, v: str) -> str:
        if not v.strip():
            raise ValueError("API key must not be empty")
        return v.strip()

    @field_validator("TAVILY_URL")
    @classmethod
    def validate_tavily_url(cls, v: str | None) -> str | None:
        if v is None or not v.strip():
            return None
        parsed = urlparse(v.strip())
        if parsed.scheme not in {"http", "https"} or not parsed.netloc:
            raise ValueError("TAVILY_URL must be a valid http or https URL")
        return v.strip()

    def model_post_init(self, __context) -> None:
        if self.ACCESS_TOKEN_SECRET == self.REFRESH_TOKEN_SECRET:
            raise ValueError("ACCESS_TOKEN_SECRET and REFRESH_TOKEN_SECRET must be different")


@lru_cache
def get_settings() -> Settings:
    return Settings()
