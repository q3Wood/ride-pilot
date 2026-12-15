from typing import Any
import httpx
from app.core.config import settings


class JavaBackendError(Exception):
    """Java 后端返回业务失败或网络异常"""


async def call_java_api(
    method: str,
    path: str,
    user_id: int,
    json_body: dict[str, Any] | None = None,
    params: dict[str, Any] | None = None,
    auth_token: str | None = None,
) -> Any:
    url = f"{settings.java_backend_url.rstrip('/')}{path}"
    headers = {"X-User-Id": str(user_id)}
    if auth_token:
        headers["Authorization"] = auth_token if auth_token.startswith("Bearer ") else f"Bearer {auth_token}"

    try:
        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.request(
                method=method,
                url=url,
                headers=headers,
                json=json_body,
                params=params,
            )
        resp.raise_for_status()
        payload = resp.json()
    except httpx.HTTPError as e:
        raise JavaBackendError(f"调用 Java 后端接口失败 ({path}): {e}") from e

    # 对应你 Java Result.java 的约定：code == 0 表示成功
    if payload.get("code") != 0:
        raise JavaBackendError(payload.get("message") or "Java 业务处理失败")

    return payload.get("data")