"""Integration tests for the local FastAPI AI service on unseen Vietnamese descriptions."""

from __future__ import annotations

from fastapi.testclient import TestClient

from app import app


def test_health_returns_model_metrics() -> None:
    with TestClient(app) as client:
        res = client.get("/health")
        assert res.status_code == 200
        body = res.json()
        assert body["status"] == "UP"
        assert "testMetrics" in body


def test_predict_electrical_hazard_unseen_sentence() -> None:
    with TestClient(app) as client:
        res = client.post(
            "/predict",
            json={
                "description": "Chỗ ổ điện phòng khách cắm lò nướng vào xẹt tia lửa, khét lẹt và nhảy át liên tục"
            },
        )
        assert res.status_code == 200
        body = res.json()
        assert body["suggestedCategoryName"] == "Điện dân dụng"
        assert body["confidence"] > 0.5
        assert body["urgency"] == "HIGH"
        assert body["safetyAdvice"] is not None
        assert body["estimatedPriceMin"] >= 100_000
        assert body["estimatedPriceMax"] > body["estimatedPriceMin"]


def test_predict_air_conditioner_unseen_sentence() -> None:
    with TestClient(app) as client:
        res = client.post(
            "/predict",
            json={
                "description": "Máy lạnh phòng ngủ mở 18 độ mà chỉ có gió thôi ko mát, dàn lạnh còn rỉ nước xuống sàn"
            },
        )
        assert res.status_code == 200
        body = res.json()
        assert body["suggestedCategoryName"] == "Sửa chữa máy lạnh"
        assert len(body["alternatives"]) == 3


def test_predict_locksmith_unseen_sentence() -> None:
    with TestClient(app) as client:
        res = client.post(
            "/predict",
            json={
                "description": "Mình để quên chìa khóa trong phòng, cửa gỗ bị sập chốt tay gạt không mở vào nhà được"
            },
        )
        assert res.status_code == 200
        body = res.json()
        assert body["suggestedCategoryName"] == "Sửa khóa"


def test_evaluate_price_levels() -> None:
    desc = "Vòi nước chậu rửa bát trong bếp bị rò nhỏ giọt dù đã vặn khóa chặt"
    with TestClient(app) as client:
        fair_probe = client.post(
            "/predict",
            json={"description": desc, "selectedCategoryName": "Sửa chữa đường nước"},
        ).json()
        mid_price = (fair_probe["estimatedPriceMin"] + fair_probe["estimatedPriceMax"]) // 2

        res_fair = client.post(
            "/evaluate-price",
            json={
                "description": desc,
                "categoryName": "Sửa chữa đường nước",
                "quotedPrice": mid_price,
            },
        )
        assert res_fair.status_code == 200
        assert res_fair.json()["level"] == "FAIR"

        res_low = client.post(
            "/evaluate-price",
            json={
                "description": desc,
                "categoryName": "Sửa chữa đường nước",
                "quotedPrice": 40_000,
            },
        )
        assert res_low.json()["level"] == "LOW"

        res_high = client.post(
            "/evaluate-price",
            json={
                "description": desc,
                "categoryName": "Sửa chữa đường nước",
                "quotedPrice": 4_500_000,
            },
        )
        assert res_high.json()["level"] == "HIGH"
