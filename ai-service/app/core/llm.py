from langchain_openai import ChatOpenAI
from app.core.config import settings


def get_llm(temperature: float = 0.3) -> ChatOpenAI:
    api_key = settings.deepseek_api_key
    if hasattr(api_key, "get_secret_value"):
        api_key = api_key.get_secret_value()
    return ChatOpenAI(
        api_key=api_key,
        base_url=settings.deepseek_base_url,
        model=settings.deepseek_model,
        temperature=temperature,
    )
