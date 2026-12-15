from typing import Any, Literal
from pydantic import BaseModel, Field


class ChatRequest(BaseModel):
    thread_id: str = Field(..., description="会话ID", examples=["demo-thread-1"])
    user_id: int = Field(default=1001, description="当前用户ID", examples=[1001])
    message: str = Field(..., min_length=1, description="用户消息", examples=["帮我从五山地铁站打车去广州塔"])
    auth_token: str | None = Field(default=None, description="透传给Java后端的Bearer Token")


class ResumeRequest(BaseModel):
    thread_id: str = Field(..., description="中断的会话ID", examples=["demo-thread-1"])
    user_id: int = Field(default=1001, description="当前用户ID", examples=[1001])
    approved: bool = Field(..., description="True=确认下单, False=取消下单", examples=[True])
    auth_token: str | None = Field(default=None, description="透传给Java后端的Bearer Token")


class ChatResponse(BaseModel):
    thread_id: str
    status: Literal["completed", "interrupted"] = "completed"
    reply: str
    interrupt_payload: dict[str, Any] | None = None
