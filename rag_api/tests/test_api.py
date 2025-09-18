import json
from fastapi.testclient import TestClient
from app.api import app

client = TestClient(app)

def test_health():
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json()["status"] == "ok"

def test_ask_no_data():
    r = client.post("/ask", json={"question":"Xin chào?"})
    assert r.status_code == 200
    assert "Chưa có dữ liệu" in r.json()["answer"]
