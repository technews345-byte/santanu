"""All configuration comes from environment variables (see .env.example). No keys live in the code."""
from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    environment: str = "development"
    database_url: str = "sqlite:///./priceraahi.db"
    redis_url: str | None = None
    secret_key: str = "dev-only-change-me"
    admin_token: str | None = None
    token_days: int = 365

    # Amazon Product Advertising API 5.0 (Amazon Associates India)
    amazon_access_key: str | None = None
    amazon_secret_key: str | None = None
    amazon_partner_tag: str | None = None
    amazon_host: str = "webservices.amazon.in"
    amazon_region: str = "eu-west-1"
    amazon_marketplace: str = "www.amazon.in"
    amazon_requests_per_second: float = 1.0

    # Flipkart Affiliate API
    flipkart_affiliate_id: str | None = None
    flipkart_affiliate_token: str | None = None
    flipkart_requests_per_second: float = 2.0

    # Firebase Cloud Messaging service-account JSON file (optional)
    fcm_credentials_file: str | None = None

    http_timeout_seconds: float = 10.0
    http_retries: int = 2
    price_cache_seconds: int = 900
    record_unchanged_every_hours: int = 6
    refresh_interval_minutes: int = 180
    manual_refresh_cooldown_seconds: int = 60

    @property
    def is_production(self) -> bool:
        return self.environment == "production"


@lru_cache
def get_settings() -> Settings:
    s = Settings()
    if s.is_production and (s.secret_key == "dev-only-change-me" or len(s.secret_key) < 32):
        raise RuntimeError("Set SECRET_KEY to a random value of at least 32 characters in production.")
    return s
