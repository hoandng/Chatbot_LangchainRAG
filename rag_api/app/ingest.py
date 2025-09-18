import argparse
import os
from typing import List
from langchain_community.document_loaders import WebBaseLoader, PyPDFLoader, TextLoader
from langchain.docstore.document import Document
from .rag_pipeline import RAGPipeline

def load_from_urls(urls: List[str]) -> List[Document]:
    docs = []
    for url in urls:
        loader = WebBaseLoader(url)
        docs.extend(loader.load())
    return docs

def load_from_dir(data_dir: str) -> List[Document]:
    docs = []
    for root, _, files in os.walk(data_dir):
        for name in files:
            path = os.path.join(root, name)
            try:
                if name.lower().endswith(".pdf"):
                    loader = PyPDFLoader(path)
                    docs.extend(loader.load())
                elif name.lower().endswith(".txt") or name.lower().endswith(".md"):
                    loader = TextLoader(path, encoding="utf-8")
                    docs.extend(loader.load())
            except Exception as e:
                print(f"Skip {path}: {e}")
    return docs

def main():
    parser = argparse.ArgumentParser(description="Ingest dữ liệu vào FAISS")
    parser.add_argument("--urls", nargs="*", default=None, help="Danh sách URL")
    parser.add_argument("--data_dir", type=str, default=None, help="Thư mục chứa PDF/txt.")
    args = parser.parse_args()

    docs = []
    if args.urls:
        docs.extend(load_from_urls(args.urls))
    if args.data_dir:
        docs.extend(load_from_dir(args.data_dir))

    if not docs:
        print("Không có dữ liệu để ingest. Hãy truyền --urls hoặc --data_dir.")
        return

    pipeline = RAGPipeline()
    pipeline.ingest(docs)
    print("Đã ingest & lưu FAISS index.")

if __name__ == "__main__":
    main()
