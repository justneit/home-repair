"""Vietnamese text preprocessing and safety advice helpers for Home Repair AI."""

from __future__ import annotations

import re
import unicodedata

ABBREVIATIONS: list[tuple[re.Pattern[str], str]] = [
    (re.compile(r"\bko\b|\bkhg\b|\bhok\b|\bkhong\b", re.IGNORECASE), "không"),
    (re.compile(r"\bdc\b|\bđc\b|\bduoc\b", re.IGNORECASE), "được"),
    (re.compile(r"\bcb\b|\bát\b|\baptomat\b", re.IGNORECASE), "aptomat cb"),
    (re.compile(r"\bwc\b|\btoilet\b|\btoalet\b", re.IGNORECASE), "nhà vệ sinh"),
    (re.compile(r"\bđh\b", re.IGNORECASE), "điều hòa"),
    (re.compile(r"\bnl\b", re.IGNORECASE), "nóng lạnh"),
    (re.compile(r"\bvs\b", re.IGNORECASE), "vệ sinh"),
    (re.compile(r"\btrl\b|\btl\b", re.IGNORECASE), "tủ lạnh"),
    (re.compile(r"\bmg\b", re.IGNORECASE), "máy giặt"),
]

WHITESPACE_RE = re.compile(r"\s+")
PUNCT_RE = re.compile(r"[^\w\sàáảãạăắằẳẵặâấầẩẫậèéẻẽẹêếềểễệìíỉĩịòóỏõọôốồổỗộơớờởỡợùúủũụưứừửữựỳýỷỹỵđ/+-]", re.IGNORECASE)

ELECTRIC_HAZARD_RE = re.compile(
    r"(tia lửa|bốc khói|mùi khét|chập điện|cháy ổ|rò điện|tê tay|giật điện|nổ lách tách|nóng ran|nhảy aptomat|nhảy cb)",
    re.IGNORECASE,
)
WATER_HAZARD_RE = re.compile(
    r"(vỡ ống|bể ống|phun mạnh|ngập sàn|tràn lênh láng|chảy xối xả|xì nước mạnh)",
    re.IGNORECASE,
)
APPLIANCE_HAZARD_RE = re.compile(
    r"(rò điện|mùi khét|bốc khói|kêu nổ|xì gas|rò gas|chạm vỏ tê)",
    re.IGNORECASE,
)
LOCK_HAZARD_RE = re.compile(
    r"(kẹt trong phòng|nhốt trong|em bé bên trong|người già bên trong|mất chìa không vào được nhà|khóa trái từ bên trong)",
    re.IGNORECASE,
)
STRUCTURAL_HAZARD_RE = re.compile(
    r"(rơi vữa|sập trần|thạch cao võng|bong mảng lớn|nứt toác)",
    re.IGNORECASE,
)


def normalize_vn_text(text: str) -> str:
    """Normalize Unicode NFC, expand common Vietnamese repair abbreviations, and clean tokens."""
    normalized = unicodedata.normalize("NFC", text or "").strip().lower()
    for pattern, replacement in ABBREVIATIONS:
        normalized = pattern.sub(replacement, normalized)
    normalized = PUNCT_RE.sub(" ", normalized)
    normalized = WHITESPACE_RE.sub(" ", normalized).strip()
    return normalized


def detect_safety_advice(raw_text: str, category: str, urgency: str) -> str | None:
    """Return immediate Vietnamese safety advice when hazard symptoms are present."""
    normalized = normalize_vn_text(raw_text)

    if ELECTRIC_HAZARD_RE.search(normalized):
        return (
            "Ngắt ngay CB/cầu dao khu vực gặp sự cố, không chạm tay ướt hoặc tự tháo ổ cắm/dây điện "
            "cho đến khi thợ kiểm tra."
        )
    if WATER_HAZARD_RE.search(normalized):
        return (
            "Khóa ngay van nước tổng hoặc van nhánh gần nhất, đồng thời rút điện các thiết bị đặt sát sàn "
            "để tránh chập điện."
        )
    if LOCK_HAZARD_RE.search(normalized):
        return (
            "Không dùng vật cứng cạy ổ khóa tránh làm gãy chốt bên trong; nếu có người mắc kẹt bên trong, "
            "giữ thông thoáng và gọi hỗ trợ khẩn cấp."
        )
    if STRUCTURAL_HAZARD_RE.search(normalized):
        return (
            "Di chuyển đồ đạc và hạn chế đứng dưới khu vực trần/tường đang bong tróc hoặc võng nặng."
        )
    if category in ("Sửa chữa điện gia dụng", "Sửa chữa máy lạnh") and APPLIANCE_HAZARD_RE.search(
        normalized
    ):
        return "Rút phích cắm hoặc ngắt aptomat riêng của thiết bị ngay, không tiếp tục bật thử."

    if urgency == "HIGH":
        if category == "Điện dân dụng":
            return "Tạm ngắt nhánh điện khu vực hư hỏng và tránh sử dụng ổ cắm liên quan trước khi thợ tới."
        if category == "Sửa chữa đường nước":
            return "Tạm khóa van cấp nước khu vực rò rỉ và lau khô sàn để tránh trơn trượt."
        if category in ("Sửa chữa máy lạnh", "Sửa chữa điện gia dụng"):
            return "Tắt thiết bị và ngắt nguồn cấp điện riêng để tránh hư hỏng nặng hơn."

    return None
