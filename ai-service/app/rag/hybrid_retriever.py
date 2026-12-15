import math
import os
import re
from collections import Counter
from dataclasses import dataclass

# 放在导入 sentence_transformers 之前，确保国内拉取 HuggingFace 模型高速走镜像
# os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")

import faiss
import numpy as np
from sentence_transformers import SentenceTransformer

from app.rag.knowledge_base import RIDE_PILOT_DOCS, KnowledgeDoc


def _tokenize_zh_en(text: str) -> list[str]:
    """轻量中英文分词：英文数字按词切分，中文按单字 + 双字(bigram)切分，无需额外装 jieba"""
    text = text.lower()
    tokens: list[str] = re.findall(r"[a-z0-9]+", text)
    zh_chunks = re.findall(r"[\u4e00-\u9fff]+", text)
    for chunk in zh_chunks:
        for ch in chunk:
            tokens.append(ch)
        for i in range(len(chunk) - 1):
            tokens.append(chunk[i : i + 2])
    return tokens


class SimpleBM25:
    def __init__(self, corpus_tokens: list[list[str]], k1: float = 1.5, b: float = 0.75):
        self.k1 = k1
        self.b = b
        self.corpus_size = len(corpus_tokens)
        self.doc_freqs: list[Counter[str]] = []
        self.doc_lens: list[int] = []
        df: Counter[str] = Counter()

        for tokens in corpus_tokens:
            freq = Counter(tokens)
            self.doc_freqs.append(freq)
            self.doc_lens.append(len(tokens))
            for word in freq.keys():
                df[word] += 1

        self.avg_dl = sum(self.doc_lens) / self.corpus_size if self.corpus_size else 1.0
        self.idf = {
            word: math.log((self.corpus_size - n + 0.5) / (n + 0.5) + 1.0)
            for word, n in df.items()
        }

    def get_scores(self, query_tokens: list[str]) -> list[float]:
        scores = [0.0] * self.corpus_size
        for idx in range(self.corpus_size):
            freq_map = self.doc_freqs[idx]
            dl = self.doc_lens[idx]
            score = 0.0
            for token in query_tokens:
                if token not in freq_map:
                    continue
                tf = freq_map[token]
                idf = self.idf.get(token, 0.0)
                denom = tf + self.k1 * (1.0 - self.b + self.b * dl / self.avg_dl)
                score += idf * (tf * (self.k1 + 1.0)) / denom
            scores[idx] = score
        return scores


@dataclass
class RetrievalResult:
    doc: KnowledgeDoc
    rrf_score: float
    vector_rank: int | None
    bm25_rank: int | None


class HybridRetriever:
    def __init__(self, docs: list[KnowledgeDoc], model_name: str = "BAAI/bge-small-zh-v1.5"):
        self.docs = docs
        self.model = SentenceTransformer(model_name)

        # 1. 构建 FAISS 向量索引（内积索引 + 归一化向量 = 余弦相似度）
        texts = [f"{d.category} | {d.title}：{d.content}" for d in docs]
        embeddings = self.model.encode(texts, normalize_embeddings=True)
        emb_matrix = np.asarray(embeddings, dtype=np.float32)

        self.index = faiss.IndexFlatIP(emb_matrix.shape[1])
        self.index.add(emb_matrix)

        # 2. 构建 BM25 索引
        tokenized_corpus = [_tokenize_zh_en(t) for t in texts]
        self.bm25 = SimpleBM25(tokenized_corpus)

    def search(self, query: str, top_k: int = 3, rrf_k: int = 60) -> list[RetrievalResult]:
        if not query.strip():
            return []

        recall_k = len(self.docs)

        # 路 1：FAISS 语义向量检索
        q_emb = self.model.encode([query], normalize_embeddings=True)
        q_vec = np.asarray(q_emb, dtype=np.float32)
        _, vec_indices = self.index.search(q_vec, recall_k)
        vector_ranks: dict[int, int] = {
            int(doc_idx): rank + 1
            for rank, doc_idx in enumerate(vec_indices[0])
            if doc_idx >= 0
        }

        # 路 2：BM25 关键词检索
        bm25_scores = self.bm25.get_scores(_tokenize_zh_en(query))
        sorted_bm25 = sorted(
            [(idx, s) for idx, s in enumerate(bm25_scores) if s > 0],
            key=lambda x: x[1],
            reverse=True,
        )
        bm25_ranks: dict[int, int] = {
            doc_idx: rank + 1 for rank, (doc_idx, _) in enumerate(sorted_bm25)
        }

        # 路 3：RRF 倒数排名融合 (score = sum(1 / (K + rank)))
        fused_scores: dict[int, float] = {}
        all_indices = set(vector_ranks.keys()) | set(bm25_ranks.keys())
        for idx in all_indices:
            score = 0.0
            if idx in vector_ranks:
                score += 1.0 / (rrf_k + vector_ranks[idx])
            if idx in bm25_ranks:
                score += 1.0 / (rrf_k + bm25_ranks[idx])
            fused_scores[idx] = score

        top_indices = sorted(fused_scores.keys(), key=lambda i: fused_scores[i], reverse=True)[:top_k]

        return [
            RetrievalResult(
                doc=self.docs[i],
                rrf_score=round(fused_scores[i], 6),
                vector_rank=vector_ranks.get(i),
                bm25_rank=bm25_ranks.get(i),
            )
            for i in top_indices
        ]


_retriever_instance: HybridRetriever | None = None


def get_hybrid_retriever() -> HybridRetriever:
    global _retriever_instance
    if _retriever_instance is None:
        _retriever_instance = HybridRetriever(RIDE_PILOT_DOCS)
    return _retriever_instance
