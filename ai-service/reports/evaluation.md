# Báo cáo Huấn luyện & Đánh giá Mô hình AI — Homivo Issue & Price Assistant

## 1. Tổng quan bộ dữ liệu
- **Tổng số mẫu:** `2894` mô tả sự cố sửa chữa nhà cửa tiếng Việt (8 danh mục chuẩn của hệ thống).
- **Phân chia dữ liệu (Stratified Split, seed=42):** Train `2025` (70%) | Validation `434` (15%) | Test `435` (15%).
- **Tiền xử lý tiếng Việt:** Chuẩn hóa Unicode NFC, mở rộng từ viết tắt phổ biến (`ko` → `không`, `cb` → `aptomat cb`, `wc` → `nhà vệ sinh`...), kết hợp đặc trưng `Word TF-IDF (1-2 gram)` và `Char-wb TF-IDF (3-5 gram)`.

## 2. Bài toán 1 — Phân loại Danh mục dịch vụ (8 lớp)
### So sánh thuật toán trên tập Validation
| Mô hình | Validation Accuracy | Validation Macro-F1 |
| --- | ---: | ---: |
| Multinomial Naive Bayes (Word TF-IDF) | 0.9839 | 0.9832 |
| Logistic Regression (Word+Char TF-IDF) | 0.9862 | 0.9856 |
| Calibrated Linear SVM (Word+Char TF-IDF) | 0.9885 | 0.9888 |

- **Mô hình được chọn:** **Calibrated Linear SVM (Word+Char TF-IDF)**
- **Kết quả trên tập Test độc lập:** Accuracy = **`0.9747`** | Macro-F1 = **`0.9736`**

### Chỉ số chi tiết từng danh mục (Test Set)
| Danh mục | Precision | Recall | F1-score | Support |
| --- | ---: | ---: | ---: | ---: |
| Điện dân dụng | 1.0000 | 0.9714 | 0.9855 | 70 |
| Sửa chữa đường nước | 0.9855 | 0.9444 | 0.9645 | 72 |
| Sửa chữa máy lạnh | 1.0000 | 1.0000 | 1.0000 | 57 |
| Sửa chữa điện gia dụng | 0.9828 | 1.0000 | 0.9913 | 57 |
| Sửa khóa | 1.0000 | 0.9767 | 0.9882 | 43 |
| Sơn và sửa chữa nhà | 1.0000 | 0.9091 | 0.9524 | 44 |
| Mộc và nội thất | 0.9200 | 1.0000 | 0.9583 | 46 |
| Dịch vụ sửa chữa khác | 0.9020 | 1.0000 | 0.9485 | 46 |

### Ma trận nhầm lẫn (Confusion Matrix — Test Set)
| Thực tế \ Dự đoán | C1 | C2 | C3 | C4 | C5 | C6 | C7 | C8 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **C1. Điện dân dụng** | 68 | 1 | 0 | 1 | 0 | 0 | 0 | 0 |
| **C2. Sửa chữa đường nước** | 0 | 68 | 0 | 0 | 0 | 0 | 4 | 0 |
| **C3. Sửa chữa máy lạnh** | 0 | 0 | 57 | 0 | 0 | 0 | 0 | 0 |
| **C4. Sửa chữa điện gia dụng** | 0 | 0 | 0 | 57 | 0 | 0 | 0 | 0 |
| **C5. Sửa khóa** | 0 | 0 | 0 | 0 | 42 | 0 | 0 | 1 |
| **C6. Sơn và sửa chữa nhà** | 0 | 0 | 0 | 0 | 0 | 40 | 0 | 4 |
| **C7. Mộc và nội thất** | 0 | 0 | 0 | 0 | 0 | 0 | 46 | 0 |
| **C8. Dịch vụ sửa chữa khác** | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 46 |

## 3. Bài toán 2 — Đánh giá Mức độ khẩn cấp (`LOW` / `MEDIUM` / `HIGH`)
| Mô hình | Validation Accuracy | Validation Macro-F1 |
| --- | ---: | ---: |
| Multinomial Naive Bayes (Word TF-IDF) | 0.9171 | 0.9187 |
| Logistic Regression (Word+Char TF-IDF) | 0.9654 | 0.9667 |
| Calibrated Linear SVM (Word+Char TF-IDF) | 0.9631 | 0.9640 |

- **Mô hình được chọn:** **Logistic Regression (Word+Char TF-IDF)**
- **Kết quả trên tập Test độc lập:** Accuracy = **`0.9747`** | Macro-F1 = **`0.9753`**

## 4. Bài toán 3 — Hồi quy Khoảng chi phí tham khảo (`price_min`, `price_max`)
### So sánh thuật toán trên tập Validation
| Mô hình | MAE (VNĐ) | RMSE (VNĐ) | MAPE (%) | R² |
| --- | ---: | ---: | ---: | ---: |
| Ridge Regression (Log-Price) | 94.433 đ | 160.593 đ | 15.80% | 0.8719 |
| Random Forest Regressor (Log-Price) | 73.033 đ | 134.380 đ | 12.20% | 0.9110 |
| HistGradientBoosting Regressor (Log-Price) | 63.232 đ | 111.796 đ | 10.74% | 0.9338 |

- **Mô hình được chọn:** **HistGradientBoosting Regressor (Log-Price)**
- **Kết quả trên tập Test độc lập:** MAE = **`67.057 đ`** | RMSE = **`129.178 đ`** | MAPE = **`11.21%`** | R² = **`0.9007`**
