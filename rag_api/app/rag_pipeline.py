from typing import List, Optional, Tuple
import os
import numpy as np

from langchain_community.vectorstores import FAISS
from langchain_huggingface import HuggingFaceEmbeddings
from langchain_text_splitters import RecursiveCharacterTextSplitter
from langchain.docstore.document import Document

from .config import EMBEDDING_MODEL, VECTOR_DB_DIR
from sentence_transformers import CrossEncoder

def _cosine(a: np.ndarray, b: np.ndarray) -> float:
    na = np.linalg.norm(a)
    nb = np.linalg.norm(b)
    if na == 0 or nb == 0:
        return 0.0
    return float(np.dot(a, b) / (na * nb))


class RAGPipeline:
    def __init__(self, vector_dir: Optional[str] = None, embedding_model: Optional[str] = None):
        self.vector_dir = vector_dir or VECTOR_DB_DIR
        self.embedding_model_name = embedding_model or EMBEDDING_MODEL
        self.embeddings = HuggingFaceEmbeddings(model_name=self.embedding_model_name)
        self.reranker = CrossEncoder("BAAI/bge-reranker-base")
        self.vector: Optional[FAISS] = None
        if self._has_index():
            self.vector = FAISS.load_local(
                self.vector_dir, self.embeddings, allow_dangerous_deserialization=True
            )

    def _has_index(self) -> bool:
        if not os.path.isdir(self.vector_dir):
            return False
        files = os.listdir(self.vector_dir)
        return any(f.endswith(".faiss") for f in files) and any(f.endswith(".pkl") for f in files)

    def ingest(self, docs: List[Document], chunk_size: int = 1000, chunk_overlap: int = 100):
        splitter = RecursiveCharacterTextSplitter(chunk_size=chunk_size, chunk_overlap=chunk_overlap)
        chunks = splitter.split_documents(docs)
        if self.vector is None:
            self.vector = FAISS.from_documents(chunks, self.embeddings)
        else:
            self.vector.add_documents(chunks)
        self.vector.save_local(self.vector_dir)

    def ask_strict(self, question: str, max_chars: int = 1200, return_sources: bool = False):
        if self.vector is None:
            return "Chưa có dữ liệu. Hãy ingest dữ liệu trước.", []

        _k = 20  # lấy nhiều ứng viên hơn
        _score_threshold = 0.45  # NGƯỠNG RERANKER (khác cosine), 0.30–0.45 thường hợp lý

        cands = self.vector.similarity_search(question, k=_k)
        if not cands:
            return "Không tìm thấy nội dung phù hợp trong cơ sở dữ liệu.", []

        # RERANK: chấm điểm (q, passage)
        pairs = [(question, d.page_content[:max_chars]) for d in cands]
        scores = self.reranker.predict(pairs)  # numpy array

        # chọn đoạn cao nhất
        best_idx = int(scores.argmax())
        best_doc = cands[best_idx]
        best_score = float(scores[best_idx])

        if best_score < _score_threshold:
            return "Không tìm thấy nội dung trong cơ sở dữ liệu", []

        snippet = best_doc.page_content.strip()
        if len(snippet) > max_chars:
            snippet = snippet[:max_chars] + "…"

        return (snippet, [best_doc]) if return_sources else (snippet, [])
