# Homivo Local AI Service (`ai-service`)

Dịch vụ AI tự huấn luyện và chạy **100% local/offline** (không sử dụng API LLM bên thứ 3), hỗ trợ:
1. **Phân loại danh mục sự cố sửa chữa nhà cửa tiếng Việt** (8 danh mục chuẩn của Homivo) kèm xác suất tin cậy (`%`).
2. **Đánh giá mức độ khẩn cấp (`LOW` / `MEDIUM` / `HIGH`)** và gợi ý **cảnh báo an toàn tức thì**.
3. **Ước lượng khoảng chi phí tham khảo (`min – max` VNĐ)** và **đánh giá độ hợp lý của báo giá từ thợ** (`LOW` / `FAIR` / `HIGH`).

## Huấn luyện & chạy local

```bash
cd ai-service
python3 -m venv .venv
./.venv/bin/pip install -r requirements.txt

# 1. Tạo dataset, huấn luyện & xuất báo cáo đánh giá (reports/evaluation.md)
./.venv/bin/python train.py

# 2. Chạy unit/integration test
./.venv/bin/pytest -q

# 3. Khởi chạy FastAPI trên cổng 8000
./.venv/bin/uvicorn app:app --host 127.0.0.1 --port 8000
```
