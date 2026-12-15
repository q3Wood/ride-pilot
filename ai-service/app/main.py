from contextlib import asynccontextmanager
from fastapi import FastAPI
from langgraph.checkpoint.postgres.aio import AsyncPostgresSaver
from psycopg.rows import dict_row
from psycopg_pool import AsyncConnectionPool

from app.api.chat import router as chat_router
from app.core.config import settings
from app.graphs.chat_graph import compile_chat_graph


@asynccontextmanager
async def lifespan(app: FastAPI):
    pool = AsyncConnectionPool(
        conninfo=settings.postgres_uri,
        min_size=1,
        max_size=10,
        open=False,
        kwargs={
            "autocommit": True,
            "row_factory": dict_row,
            "prepare_threshold": 0,
        },
    )
    async with pool:
        checkpointer = AsyncPostgresSaver(pool)
        # 首次启动自动在 ride_pilot_ai 库创建 checkpoints 等 4 张表
        await checkpointer.setup()
        app.state.chat_graph = compile_chat_graph(checkpointer)
        yield


app = FastAPI(
    title="RidePilot AI Service",
    description="基于 FastAPI + LangGraph + PostgreSQL 的网约车多智能体编排与 RAG 服务",
    version="0.2.0",
    lifespan=lifespan,
)

app.include_router(chat_router)


@app.get("/health", tags=["健康检查"])
async def health():
    return {"status": "ok", "service": "ai-service"}
