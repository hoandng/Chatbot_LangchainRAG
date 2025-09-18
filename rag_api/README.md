# LANGCHAIN RAG API

Dự án này để:
1) "Huấn luyện" (build) vector DB (FAISS + embeddings) từ web/PDF/tệp text.
2) Cung cấp API (FastAPI) để tích hợp vào mobile app.

## Cài đặt
```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env
```

Chỉnh `.env` theo nhu cầu (mô hình embedding, đường dẫn vector DB).

## 1) Build dữ liệu (coi như "train")
- Từ một (hoặc nhiều) URL:
```bash
python -m app.ingest --urls https://machinelearningcoban.com/2016/12/26/introduce/
```

- Từ PDF/txt trong thư mục `data/`:
```bash
python -m app.ingest --data_dir data
```

## 2) Chạy API
```bash
uvicorn app.api:app --host 0.0.0.0 --port 8000 --reload
```

## 3) Gọi API từ mobile app
- Endpoint hỏi đáp:
  - `POST /ask` với JSON: `{ "question": "..." }`
- Endpoint nạp dữ liệu nhanh:
  - `POST /ingest` với JSON: `{ "urls": ["...","..."] }` hoặc `{ "data_dir": "data" }`

## Gợi ý tích hợp
- Flutter: dùng `http`/`dio` để gọi `POST /ask`.
- Android (Kotlin): dùng Retrofit/OkHttp.
- iOS (Swift): dùng URLSession.

> Tham khảo `intro_langchain_gemini.ipynb` để xem code notebook đã được export.
