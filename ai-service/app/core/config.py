from pydantic_settings import BaseSettings, SettingsConfigDict
from pydantic import SecretStr

class Settings(BaseSettings):
    deepseek_api_key: SecretStr = SecretStr("your_deepseek_api_key_here")
    deepseek_base_url: str = "https://api.deepseek.com"
    deepseek_model: str = "deepseek-chat"
    java_backend_url: str = "http://localhost:8080"
    postgres_uri: str = "postgresql://postgres:123456@localhost:5434/ride_pilot_ai"

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()
