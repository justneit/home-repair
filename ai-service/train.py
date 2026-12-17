"""Train, compare, and evaluate local ML models for Homivo's Vietnamese Issue & Price Assistant."""

from __future__ import annotations

import csv
import json
import math
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
from sklearn.calibration import CalibratedClassifierCV
from sklearn.compose import ColumnTransformer
from sklearn.decomposition import TruncatedSVD
from sklearn.ensemble import HistGradientBoostingRegressor, RandomForestRegressor
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression, Ridge
from sklearn.metrics import (
    accuracy_score,
    classification_report,
    confusion_matrix,
    f1_score,
    log_loss,
    mean_absolute_error,
    mean_squared_error,
    r2_score,
)
from sklearn.model_selection import train_test_split
from sklearn.multioutput import MultiOutputRegressor
from sklearn.naive_bayes import MultinomialNB
from sklearn.pipeline import FeatureUnion, Pipeline
from sklearn.preprocessing import OneHotEncoder
from sklearn.svm import LinearSVC

from data.generate_dataset import CATEGORIES, generate_csv
from text_utils import normalize_vn_text

ROOT_DIR = Path(__file__).resolve().parent
DATA_PATH = ROOT_DIR / "data" / "issues_vn.csv"
MODELS_DIR = ROOT_DIR / "models"
REPORTS_DIR = ROOT_DIR / "reports"
URGENCY_LABELS = ["LOW", "MEDIUM", "HIGH"]


def load_dataset(csv_path: Path) -> list[dict[str, object]]:
    if not csv_path.exists():
        generate_csv(csv_path)
    rows: list[dict[str, object]] = []
    with csv_path.open("r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            rows.append(
                {
                    "text": normalize_vn_text(row["description"]),
                    "raw_text": row["description"],
                    "category": row["category"],
                    "urgency": row["urgency"],
                    "price_min": float(row["price_min"]),
                    "price_max": float(row["price_max"]),
                }
            )
    return rows


def build_text_features() -> FeatureUnion:
    return FeatureUnion(
        [
            (
                "word_tfidf",
                TfidfVectorizer(
                    ngram_range=(1, 2),
                    min_df=2,
                    max_features=12000,
                    sublinear_tf=True,
                ),
            ),
            (
                "char_tfidf",
                TfidfVectorizer(
                    analyzer="char_wb",
                    ngram_range=(3, 5),
                    min_df=3,
                    max_features=16000,
                    sublinear_tf=True,
                ),
            ),
        ]
    )


def compare_classifiers(
    x_train: list[str],
    y_train: list[str],
    x_val: list[str],
    y_val: list[str],
) -> tuple[str, Pipeline, list[dict[str, object]]]:
    candidates: list[tuple[str, Pipeline]] = [
        (
            "Multinomial Naive Bayes (Word TF-IDF)",
            Pipeline(
                [
                    (
                        "tfidf",
                        TfidfVectorizer(ngram_range=(1, 2), min_df=2, max_features=15000),
                    ),
                    ("clf", MultinomialNB(alpha=0.3)),
                ]
            ),
        ),
        (
            "Logistic Regression (Word+Char TF-IDF)",
            Pipeline(
                [
                    ("features", build_text_features()),
                    (
                        "clf",
                        LogisticRegression(
                            max_iter=1000,
                            class_weight="balanced",
                            random_state=42,
                        ),
                    ),
                ]
            ),
        ),
        (
            "Calibrated Linear SVM (Word+Char TF-IDF)",
            Pipeline(
                [
                    ("features", build_text_features()),
                    (
                        "clf",
                        CalibratedClassifierCV(
                            estimator=LinearSVC(C=1.0, class_weight="balanced", random_state=42),
                            cv=3,
                        ),
                    ),
                ]
            ),
        ),
    ]

    results: list[dict[str, object]] = []
    best_name = ""
    best_model: Pipeline | None = None
    best_score = (-1.0, float("inf"))

    for name, pipeline in candidates:
        pipeline.fit(x_train, y_train)
        val_preds = pipeline.predict(x_val)
        val_probs = pipeline.predict_proba(x_val)
        acc = float(accuracy_score(y_val, val_preds))
        macro_f1 = float(f1_score(y_val, val_preds, average="macro"))
        loss = float(log_loss(y_val, val_probs, labels=list(pipeline.classes_)))
        results.append(
            {
                "model": name,
                "val_accuracy": round(acc, 4),
                "val_macro_f1": round(macro_f1, 4),
                "val_log_loss": round(loss, 4),
            }
        )
        candidate_key = (round(macro_f1, 4), -loss)
        if candidate_key > (best_score[0], -best_score[1]):
            best_score = (round(macro_f1, 4), loss)
            best_name = name
            best_model = pipeline

    assert best_model is not None
    return best_name, best_model, results


def build_price_preprocessor() -> ColumnTransformer:
    text_svd = Pipeline(
        [
            (
                "tfidf",
                TfidfVectorizer(ngram_range=(1, 2), min_df=2, max_features=8000, sublinear_tf=True),
            ),
            ("svd", TruncatedSVD(n_components=48, random_state=42)),
        ]
    )
    return ColumnTransformer(
        transformers=[
            ("text", text_svd, 0),
            ("cat_urg", OneHotEncoder(handle_unknown="ignore", sparse_output=False), [1, 2]),
        ]
    )


def evaluate_price_preds(y_true: np.ndarray, y_pred_log: np.ndarray) -> dict[str, float]:
    y_pred = np.expm1(y_pred_log)
    mae = float(mean_absolute_error(y_true, y_pred))
    rmse = float(math.sqrt(mean_squared_error(y_true, y_pred)))
    mape = float(np.mean(np.abs((y_true - y_pred) / np.maximum(y_true, 1.0))) * 100.0)
    r2 = float(r2_score(y_true, y_pred))
    return {
        "mae_vnd": round(mae, 0),
        "rmse_vnd": round(rmse, 0),
        "mape_pct": round(mape, 2),
        "r2": round(r2, 4),
    }


def compare_regressors(
    x_train: np.ndarray,
    y_train_vnd: np.ndarray,
    x_val: np.ndarray,
    y_val_vnd: np.ndarray,
) -> tuple[str, Pipeline, list[dict[str, object]]]:
    y_train_log = np.log1p(y_train_vnd)

    candidates: list[tuple[str, Pipeline]] = [
        (
            "Ridge Regression (Log-Price)",
            Pipeline(
                [
                    ("prep", build_price_preprocessor()),
                    ("reg", Ridge(alpha=2.0)),
                ]
            ),
        ),
        (
            "Random Forest Regressor (Log-Price)",
            Pipeline(
                [
                    ("prep", build_price_preprocessor()),
                    (
                        "reg",
                        RandomForestRegressor(
                            n_estimators=160,
                            max_depth=16,
                            min_samples_leaf=2,
                            n_jobs=-1,
                            random_state=42,
                        ),
                    ),
                ]
            ),
        ),
        (
            "HistGradientBoosting Regressor (Log-Price)",
            Pipeline(
                [
                    ("prep", build_price_preprocessor()),
                    (
                        "reg",
                        MultiOutputRegressor(
                            HistGradientBoostingRegressor(
                                max_iter=180,
                                max_depth=8,
                                learning_rate=0.07,
                                random_state=42,
                            )
                        ),
                    ),
                ]
            ),
        ),
    ]

    results: list[dict[str, object]] = []
    best_name = ""
    best_model: Pipeline | None = None
    best_mae = float("inf")

    for name, pipeline in candidates:
        pipeline.fit(x_train, y_train_log)
        val_pred_log = pipeline.predict(x_val)
        metrics = evaluate_price_preds(y_val_vnd, val_pred_log)
        results.append({"model": name, **metrics})
        if metrics["mae_vnd"] < best_mae:
            best_mae = metrics["mae_vnd"]
            best_name = name
            best_model = pipeline

    assert best_model is not None
    return best_name, best_model, results


def format_vnd(value: float) -> str:
    return f"{int(round(value)):,}".replace(",", ".") + " đ"


def write_evaluation_report(
    report_path: Path,
    dataset_sizes: dict[str, int],
    cat_benchmark: list[dict[str, object]],
    cat_winner: str,
    cat_test_acc: float,
    cat_test_f1: float,
    cat_report_dict: dict[str, object],
    cat_cm: np.ndarray,
    urg_benchmark: list[dict[str, object]],
    urg_winner: str,
    urg_test_acc: float,
    urg_test_f1: float,
    price_benchmark: list[dict[str, object]],
    price_winner: str,
    price_test_metrics: dict[str, float],
) -> None:
    report_path.parent.mkdir(parents=True, exist_ok=True)
    lines: list[str] = [
        "# Báo cáo Huấn luyện & Đánh giá Mô hình AI — Homivo Issue & Price Assistant",
        "",
        "## 1. Tổng quan bộ dữ liệu",
        f"- **Tổng số mẫu:** `{dataset_sizes['total']}` mô tả sự cố sửa chữa nhà cửa tiếng Việt (8 danh mục chuẩn của hệ thống).",
        f"- **Phân chia dữ liệu (Stratified Split, seed=42):** Train `{dataset_sizes['train']}` (70%) | Validation `{dataset_sizes['val']}` (15%) | Test `{dataset_sizes['test']}` (15%).",
        "- **Tiền xử lý tiếng Việt:** Chuẩn hóa Unicode NFC, mở rộng từ viết tắt phổ biến (`ko` → `không`, `cb` → `aptomat cb`, `wc` → `nhà vệ sinh`...), kết hợp đặc trưng `Word TF-IDF (1-2 gram)` và `Char-wb TF-IDF (3-5 gram)`.",
        "",
        "## 2. Bài toán 1 — Phân loại Danh mục dịch vụ (8 lớp)",
        "### So sánh thuật toán trên tập Validation",
        "| Mô hình | Validation Accuracy | Validation Macro-F1 |",
        "| --- | ---: | ---: |",
    ]
    for item in cat_benchmark:
        lines.append(f"| {item['model']} | {item['val_accuracy']:.4f} | {item['val_macro_f1']:.4f} |")

    lines.extend(
        [
            "",
            f"- **Mô hình được chọn:** **{cat_winner}**",
            f"- **Kết quả trên tập Test độc lập:** Accuracy = **`{cat_test_acc:.4f}`** | Macro-F1 = **`{cat_test_f1:.4f}`**",
            "",
            "### Chỉ số chi tiết từng danh mục (Test Set)",
            "| Danh mục | Precision | Recall | F1-score | Support |",
            "| --- | ---: | ---: | ---: | ---: |",
        ]
    )
    for cat in CATEGORIES:
        stats = cat_report_dict[cat]
        lines.append(
            f"| {cat} | {stats['precision']:.4f} | {stats['recall']:.4f} | {stats['f1-score']:.4f} | {int(stats['support'])} |"
        )

    lines.extend(
        [
            "",
            "### Ma trận nhầm lẫn (Confusion Matrix — Test Set)",
            "| Thực tế \\ Dự đoán | " + " | ".join(f"C{i+1}" for i in range(len(CATEGORIES))) + " |",
            "| --- | " + " | ".join("---:" for _ in CATEGORIES) + " |",
        ]
    )
    for idx, cat in enumerate(CATEGORIES):
        row_vals = " | ".join(str(int(v)) for v in cat_cm[idx])
        lines.append(f"| **C{idx+1}. {cat}** | {row_vals} |")

    lines.extend(
        [
            "",
            "## 3. Bài toán 2 — Đánh giá Mức độ khẩn cấp (`LOW` / `MEDIUM` / `HIGH`)",
            "| Mô hình | Validation Accuracy | Validation Macro-F1 |",
            "| --- | ---: | ---: |",
        ]
    )
    for item in urg_benchmark:
        lines.append(f"| {item['model']} | {item['val_accuracy']:.4f} | {item['val_macro_f1']:.4f} |")

    lines.extend(
        [
            "",
            f"- **Mô hình được chọn:** **{urg_winner}**",
            f"- **Kết quả trên tập Test độc lập:** Accuracy = **`{urg_test_acc:.4f}`** | Macro-F1 = **`{urg_test_f1:.4f}`**",
            "",
            "## 4. Bài toán 3 — Hồi quy Khoảng chi phí tham khảo (`price_min`, `price_max`)",
            "### So sánh thuật toán trên tập Validation",
            "| Mô hình | MAE (VNĐ) | RMSE (VNĐ) | MAPE (%) | R² |",
            "| --- | ---: | ---: | ---: | ---: |",
        ]
    )
    for item in price_benchmark:
        lines.append(
            f"| {item['model']} | {format_vnd(item['mae_vnd'])} | {format_vnd(item['rmse_vnd'])} | {item['mape_pct']:.2f}% | {item['r2']:.4f} |"
        )

    lines.extend(
        [
            "",
            f"- **Mô hình được chọn:** **{price_winner}**",
            f"- **Kết quả trên tập Test độc lập:** MAE = **`{format_vnd(price_test_metrics['mae_vnd'])}`** | RMSE = **`{format_vnd(price_test_metrics['rmse_vnd'])}`** | MAPE = **`{price_test_metrics['mape_pct']:.2f}%`** | R² = **`{price_test_metrics['r2']:.4f}`**",
            "",
        ]
    )
    report_path.write_text("\n".join(lines), encoding="utf-8")


def main() -> None:
    print("1. Generating / loading Vietnamese home-repair dataset...")
    generate_csv(DATA_PATH)
    rows = load_dataset(DATA_PATH)

    texts = [str(r["text"]) for r in rows]
    categories = [str(r["category"]) for r in rows]
    urgencies = [str(r["urgency"]) for r in rows]
    prices = np.array([[float(r["price_min"]), float(r["price_max"])] for r in rows], dtype=np.float64)

    indices = np.arange(len(rows))
    idx_train, idx_temp = train_test_split(
        indices, test_size=0.30, stratify=categories, random_state=42
    )
    temp_cats = [categories[i] for i in idx_temp]
    idx_val, idx_test = train_test_split(
        idx_temp, test_size=0.50, stratify=temp_cats, random_state=42
    )

    x_train = [texts[i] for i in idx_train]
    x_val = [texts[i] for i in idx_val]
    x_test = [texts[i] for i in idx_test]

    y_cat_train = [categories[i] for i in idx_train]
    y_cat_val = [categories[i] for i in idx_val]
    y_cat_test = [categories[i] for i in idx_test]

    y_urg_train = [urgencies[i] for i in idx_train]
    y_urg_val = [urgencies[i] for i in idx_val]
    y_urg_test = [urgencies[i] for i in idx_test]

    print(f"   Split sizes -> Train: {len(idx_train)}, Val: {len(idx_val)}, Test: {len(idx_test)}")

    print("2. Training & comparing Category Classifiers (8 classes)...")
    cat_winner, cat_model, cat_bench = compare_classifiers(x_train, y_cat_train, x_val, y_cat_val)
    cat_test_preds = cat_model.predict(x_test)
    cat_test_acc = float(accuracy_score(y_cat_test, cat_test_preds))
    cat_test_f1 = float(f1_score(y_cat_test, cat_test_preds, average="macro"))
    cat_report_dict = classification_report(
        y_cat_test, cat_test_preds, labels=CATEGORIES, output_dict=True, zero_division=0
    )
    cat_cm = confusion_matrix(y_cat_test, cat_test_preds, labels=CATEGORIES)
    print(f"   Winner: {cat_winner} | Test Acc: {cat_test_acc:.4f}, Macro-F1: {cat_test_f1:.4f}")

    print("3. Training & comparing Urgency Classifiers (3 classes)...")
    urg_winner, urg_model, urg_bench = compare_classifiers(x_train, y_urg_train, x_val, y_urg_val)
    urg_test_preds = urg_model.predict(x_test)
    urg_test_acc = float(accuracy_score(y_urg_test, urg_test_preds))
    urg_test_f1 = float(f1_score(y_urg_test, urg_test_preds, average="macro"))
    print(f"   Winner: {urg_winner} | Test Acc: {urg_test_acc:.4f}, Macro-F1: {urg_test_f1:.4f}")

    print("4. Training & comparing Price Range Regressors...")
    x_price_train = np.array(
        [[texts[i], categories[i], urgencies[i]] for i in idx_train], dtype=object
    )
    x_price_val = np.array([[texts[i], categories[i], urgencies[i]] for i in idx_val], dtype=object)
    x_price_test = np.array(
        [[texts[i], categories[i], urgencies[i]] for i in idx_test], dtype=object
    )

    p_train = prices[idx_train]
    p_val = prices[idx_val]
    p_test = prices[idx_test]

    price_winner, price_model, price_bench = compare_regressors(
        x_price_train, p_train, x_price_val, p_val
    )
    price_test_metrics = evaluate_price_preds(p_test, price_model.predict(x_price_test))
    print(
        f"   Winner: {price_winner} | Test MAE: {price_test_metrics['mae_vnd']:.0f} VND, "
        f"MAPE: {price_test_metrics['mape_pct']:.2f}%, R2: {price_test_metrics['r2']:.4f}"
    )

    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    metadata = {
        "model_version": "1.0.0",
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "categories": CATEGORIES,
        "urgency_labels": URGENCY_LABELS,
        "dataset_sizes": {
            "total": len(rows),
            "train": len(idx_train),
            "val": len(idx_val),
            "test": len(idx_test),
        },
        "selected_models": {
            "category_classifier": cat_winner,
            "urgency_classifier": urg_winner,
            "price_regressor": price_winner,
        },
        "test_metrics": {
            "category_accuracy": round(cat_test_acc, 4),
            "category_macro_f1": round(cat_test_f1, 4),
            "urgency_accuracy": round(urg_test_acc, 4),
            "urgency_macro_f1": round(urg_test_f1, 4),
            "price": price_test_metrics,
        },
    }

    bundle = {
        "category_model": cat_model,
        "urgency_model": urg_model,
        "price_model": price_model,
        "metadata": metadata,
    }
    joblib.dump(bundle, MODELS_DIR / "assistant_bundle.joblib")
    (MODELS_DIR / "metadata.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    write_evaluation_report(
        REPORTS_DIR / "evaluation.md",
        metadata["dataset_sizes"],
        cat_bench,
        cat_winner,
        cat_test_acc,
        cat_test_f1,
        cat_report_dict,
        cat_cm,
        urg_bench,
        urg_winner,
        urg_test_acc,
        urg_test_f1,
        price_bench,
        price_winner,
        price_test_metrics,
    )
    print(f"5. Saved models to {MODELS_DIR} and report to {REPORTS_DIR / 'evaluation.md'}")


if __name__ == "__main__":
    main()
