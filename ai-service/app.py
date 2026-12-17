"""FastAPI local inference server for Homivo's self-trained Vietnamese Issue & Price Assistant."""

from __future__ import annotations

from contextlib import asynccontextmanager
from pathlib import Path
from typing import Literal

import joblib
import numpy as np
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from text_utils import detect_safety_advice, normalize_vn_text

ROOT_DIR = Path(__file__).resolve().parent
BUNDLE_PATH = ROOT_DIR / "models" / "assistant_bundle.joblib"


class CategorySuggestion(BaseModel):
    categoryName: str
    confidence: float


class PredictRequest(BaseModel):
    description: str = Field(..., min_length=5, max_length=2000)
    selectedCategoryName: str | None = Field(default=None, max_length=120)


class PredictResponse(BaseModel):
    suggestedCategoryName: str
    confidence: float
    alternatives: list[CategorySuggestion]
    urgency: Literal["LOW", "MEDIUM", "HIGH"]
    urgencyConfidence: float
    safetyAdvice: str | None
    estimatedPriceMin: int
    estimatedPriceMax: int
    modelVersion: str


class EvaluatePriceRequest(BaseModel):
    description: str = Field(..., min_length=5, max_length=2000)
    categoryName: str | None = Field(default=None, max_length=120)
    quotedPrice: int = Field(..., gt=0)


class EvaluatePriceResponse(BaseModel):
    level: Literal["LOW", "FAIR", "HIGH"]
    estimatedPriceMin: int
    estimatedPriceMax: int
    quotedPrice: int
    summary: str


class ModelStore:
    bundle: dict[str, object] | None = None

    def load(self) -> None:
        if not BUNDLE_PATH.exists():
            raise RuntimeError(
                f"Trained model bundle not found at {BUNDLE_PATH}. Run `python train.py` first."
            )
        self.bundle = joblib.load(BUNDLE_PATH)

    def require_bundle(self) -> dict[str, object]:
        if self.bundle is None:
            self.load()
        assert self.bundle is not None
        return self.bundle


store = ModelStore()


@asynccontextmanager
async def lifespan(_: FastAPI):
    store.load()
    yield


app = FastAPI(
    title="Homivo Local AI Service",
    description="Self-trained Vietnamese home-repair issue classifier and price estimator",
    version="1.0.0",
    lifespan=lifespan,
)


def round_vnd(value: float) -> int:
    return max(100_000, int(round(value / 10_000.0) * 10_000))


def predict_price_range(
    bundle: dict[str, object], normalized_text: str, category_name: str, urgency: str
) -> tuple[int, int]:
    price_model = bundle["price_model"]
    features = np.array([[normalized_text, category_name, urgency]], dtype=object)
    pred_log = price_model.predict(features)[0]
    raw_min, raw_max = float(np.expm1(pred_log[0])), float(np.expm1(pred_log[1]))
    p_min = round_vnd(min(raw_min, raw_max))
    p_max = round_vnd(max(raw_max, p_min + 80_000))
    return p_min, p_max


def run_issue_prediction(description: str, selected_category: str | None) -> PredictResponse:
    normalized = normalize_vn_text(description)
    if len(normalized) < 4:
        raise HTTPException(status_code=422, detail="Description is too short after normalization.")

    bundle = store.require_bundle()
    cat_model = bundle["category_model"]
    urg_model = bundle["urgency_model"]
    metadata = bundle["metadata"]

    cat_probs = cat_model.predict_proba([normalized])[0]
    cat_classes = list(cat_model.classes_)
    ranked_cat = sorted(zip(cat_classes, cat_probs), key=lambda item: item[1], reverse=True)

    top_category, top_prob = ranked_cat[0]
    alternatives = [
        CategorySuggestion(categoryName=str(name), confidence=round(float(prob), 4))
        for name, prob in ranked_cat[:3]
    ]

    urg_probs = urg_model.predict_proba([normalized])[0]
    urg_classes = list(urg_model.classes_)
    ranked_urg = sorted(zip(urg_classes, urg_probs), key=lambda item: item[1], reverse=True)
    top_urgency, top_urg_prob = str(ranked_urg[0][0]), float(ranked_urg[0][1])

    effective_category = (
        selected_category
        if selected_category and selected_category in cat_classes
        else str(top_category)
    )
    safety = detect_safety_advice(description, effective_category, top_urgency)
    if safety is not None and top_urgency == "LOW":
        top_urgency = "MEDIUM"

    p_min, p_max = predict_price_range(bundle, normalized, effective_category, top_urgency)

    return PredictResponse(
        suggestedCategoryName=str(top_category),
        confidence=round(float(top_prob), 4),
        alternatives=alternatives,
        urgency=top_urgency,  # type: ignore[arg-type]
        urgencyConfidence=round(top_urg_prob, 4),
        safetyAdvice=safety,
        estimatedPriceMin=p_min,
        estimatedPriceMax=p_max,
        modelVersion=str(metadata.get("model_version", "1.0.0")),
    )


@app.get("/health")
def health() -> dict[str, object]:
    bundle = store.require_bundle()
    metadata = bundle["metadata"]
    return {
        "status": "UP",
        "modelVersion": metadata.get("model_version", "1.0.0"),
        "selectedModels": metadata.get("selected_models", {}),
        "testMetrics": metadata.get("test_metrics", {}),
    }


@app.post("/predict", response_model=PredictResponse)
def predict(request: PredictRequest) -> PredictResponse:
    return run_issue_prediction(request.description, request.selectedCategoryName)


@app.post("/evaluate-price", response_model=EvaluatePriceResponse)
def evaluate_price(request: EvaluatePriceRequest) -> EvaluatePriceResponse:
    pred = run_issue_prediction(request.description, request.categoryName)
    p_min = pred.estimatedPriceMin
    p_max = pred.estimatedPriceMax
    quoted = request.quotedPrice

    low_threshold = int(p_min * 0.80)
    high_threshold = int(p_max * 1.25)

    if quoted < low_threshold:
        level: Literal["LOW", "FAIR", "HIGH"] = "LOW"
        summary = (
            "Thấp hơn mức tham khảo phổ biến — bạn nên xác nhận rõ vật tư đi kèm và điều kiện bảo hành."
        )
    elif quoted > high_threshold:
        level = "HIGH"
        summary = (
            "Cao hơn khoảng tham khảo dự kiến — bạn nên hỏi rõ chi tiết hạng mục công việc hoặc vật tư thay thế."
        )
    else:
        level = "FAIR"
        summary = "Nằm trong khoảng chi phí tham khảo hợp lý cho mô tả sự cố này."

    return EvaluatePriceResponse(
        level=level,
        estimatedPriceMin=p_min,
        estimatedPriceMax=p_max,
        quotedPrice=quoted,
        summary=summary,
    )
