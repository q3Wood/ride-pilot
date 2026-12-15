from fastapi import APIRouter, Request
from langchain_core.messages import HumanMessage
from langgraph.types import Command

from app.schemas.chat import ChatRequest, ChatResponse, ResumeRequest

router = APIRouter(prefix="/api/ai", tags=["AI 对话模块"])


def _build_response(thread_id: str, result: dict) -> ChatResponse:
    interrupts = result.get("__interrupt__")
    if interrupts:
        payload = interrupts[0].value
        return ChatResponse(
            thread_id=thread_id,
            status="interrupted",
            reply=payload.get("message", "请确认当前操作"),
            interrupt_payload=payload,
        )
    reply = result["messages"][-1].content
    return ChatResponse(
        thread_id=thread_id,
        status="completed",
        reply=str(reply),
    )


@router.post("/chat", response_model=ChatResponse, summary="发送对话消息")
async def chat(req: ChatRequest, request: Request):
    chat_graph = request.app.state.chat_graph
    config = {
        "configurable": {
            "thread_id": req.thread_id,
            "user_id": req.user_id,
            "auth_token": req.auth_token,
        }
    }
    result = await chat_graph.ainvoke(
        {"messages": [HumanMessage(content=req.message)]},
        config=config,
    )
    return _build_response(req.thread_id, result)


@router.post("/chat/resume", response_model=ChatResponse, summary="恢复 HITL 人工确认断点")
async def resume_chat(req: ResumeRequest, request: Request):
    chat_graph = request.app.state.chat_graph
    config = {
        "configurable": {
            "thread_id": req.thread_id,
            "user_id": req.user_id,
            "auth_token": req.auth_token,
        }
    }
    result = await chat_graph.ainvoke(
        Command(resume=req.approved),
        config=config,
    )
    return _build_response(req.thread_id, result)


from app.rag.hybrid_retriever import get_hybrid_retriever


@router.get("/rag/search", summary="混合检索召回测试（向量+BM25+RRF）")
async def rag_search(query: str, top_k: int = 3):
    retriever = get_hybrid_retriever()
    hits = retriever.search(query, top_k=top_k)
    return {
        "query": query,
        "results": [
            {
                "doc_id": h.doc.doc_id,
                "category": h.doc.category,
                "title": h.doc.title,
                "content": h.doc.content,
                "rrf_score": h.rrf_score,
                "vector_rank": h.vector_rank,
                "bm25_rank": h.bm25_rank,
            }
            for h in hits
        ],
    }
