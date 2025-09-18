from fastapi import FastAPI
from pydantic import BaseModel
from typing import Optional, List

from .rag_pipeline import RAGPipeline
from .ingest import load_from_urls, load_from_dir
from fastapi import UploadFile, File
import os, tempfile
from langchain_community.document_loaders import PyPDFLoader, TextLoader
from langchain.docstore.document import Document
app = FastAPI(title="RAG API (Strict, single best)", version="1.2.0")
pipeline = RAGPipeline()

class AskRequest(BaseModel):
    question: str
    max_chars: Optional[int] = 1200  # optional, cho phép client chỉnh độ dài

class AskResponse(BaseModel):
    answer: str

class IngestRequest(BaseModel):
    urls: Optional[List[str]] = None
    data_dir: Optional[str] = None

@app.get("/health")
def health():
    return {"status": "ok"}

@app.post("/ask", response_model=AskResponse)
def ask(req: AskRequest):
    answer, _ = pipeline.ask_strict(
        question=req.question,
        max_chars=req.max_chars or 1200,
        return_sources=False,
    )
    return AskResponse(answer=answer)

@app.post("/ingest")
def ingest(req: IngestRequest):
    docs = []
    if req.urls:
        docs.extend(load_from_urls(req.urls))
    if req.data_dir:
        docs.extend(load_from_dir(req.data_dir))
    if not docs:
        return {"status": "no_data", "detail": "Hãy gửi urls hoặc data_dir"}
    pipeline.ingest(docs)
    return {"status": "ok", "detail": "Đã ingest & lưu FAISS index"}


class IngestUrlsRequest(BaseModel):
    urls: List[str]

@app.post("/ingest_urls")
def ingest_urls(req: IngestUrlsRequest):
    if not req.urls:
        return {"status": "no_data", "detail": "Thiếu danh sách URLs"}
    from .ingest import load_from_urls
    docs = load_from_urls(req.urls)
    if not docs:
        return {"status": "no_data", "detail": "Không lấy được nội dung từ URLs"}
    pipeline.ingest(docs)
    return {"status": "ok", "detail": f"Đã ingest {len(docs)} đoạn từ URLs"}

@app.post("/ingest_file")
async def ingest_file(file: UploadFile = File(...)):
    # Lưu tạm rồi dùng loader phù hợp
    suffix = os.path.splitext(file.filename or "")[1].lower()
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        tmp.write(await file.read())
        tmp_path = tmp.name

    docs = []
    try:
        if suffix in [".pdf"]:
            loader = PyPDFLoader(tmp_path)
            docs = loader.load()
        elif suffix in [".txt", ".md"]:
            loader = TextLoader(tmp_path, encoding="utf-8")
            docs = loader.load()
        else:
            # fallback: đọc text (nếu là file text lạ)
            try:
                with open(tmp_path, "r", encoding="utf-8", errors="ignore") as f:
                    txt = f.read()
                docs = [Document(page_content=txt, metadata={"source": file.filename})]
            except Exception:
                return {"status": "unsupported", "detail": f"Không hỗ trợ loại file: {suffix}"}
    finally:
        try:
            os.remove(tmp_path)
        except Exception:
            pass

    if not docs:
        return {"status": "no_data", "detail": "Không trích xuất được nội dung từ file"}
    pipeline.ingest(docs)
    return {"status": "ok", "detail": f"Đã ingest {len(docs)} đoạn từ file"}

