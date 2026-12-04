# FitTrack AI Workout Planner — Master Baseline Specification & Checknote (v2.0.1)

**Ngày cập nhật:** 2026-12-03  
**Trạng thái:** `ready_for_validation_testing` (Đã vá đủ 5 điểm thiếu sót từ v2.0.0-draft)  
**Kho dữ liệu bài tập:** `https://github.com/hasaneyldrm/exercises-dataset` (1,324 bài tập trong `data/exercises.json`)

---

## 1. Tổng quan tiến trình & Nguyên tắc cốt lõi

### Nguyên tắc kiến trúc bất biến
* **AI là Scaler, KHÔNG phải Creator:** LLM không tự bịa bài tập hay ước lượng khối lượng cảm tính. Backend lọc trước bài tập hợp lệ từ Dataset và nạp khung quy chuẩn JSON; AI chỉ lắp ghép (`scale & schedule`) vào các buổi tập.
* **Phân tách 3 mức độ tin cậy:** Mọi thông số trong hệ thống bắt buộc gắn nhãn:
  * `E1 / E2` (**Evidence-based**): Position Stand, Systematic Review, Meta-analysis.
  * `P1` (**Practical Guideline**): Giáo trình thực hành chuyên gia (RP, Eric Helms).
  * `H1` (**Engineering Heuristic**): Giá trị kỹ thuật khởi điểm để chạy test, **không được trình bày như kết luận khoa học tuyệt đối**.

### Phạm vi sản phẩm v2.0 (Đã chốt)
1. **Mục tiêu hỗ trợ (Training Goals):** **Hybrid (Hypertrophy + Strength)**. Tạm loại trừ Endurance và Calisthenics Skills khỏi mô hình `Weekly Hard Sets`.
2. **Đối tượng người dùng (Target Users):** Người tập phổ thông, có hỗ trợ khai báo giới hạn & chấn thương.
3. **Chính sách chấn thương (Injury Policy):** **Safety Exclusion Only** — chỉ lọc bỏ bài tạo áp lực lên vùng đau và hiển thị cảnh báo y tế; tuyệt đối không chẩn đoán, không kê bài phục hồi chức năng (rehab). Bài không rõ nhãn rủi ro được đẩy sang `NEEDS_REVIEW` / chặn.
4. **Tiêu chuẩn nghiên cứu:** Kết hợp Nghiên cứu tổng hợp (ACSM 2026, Bayesian NMA 2023, Pelland 2026, Robinson 2024, Schoenfeld 2019) + Giáo trình thực hành (Eric Helms, RP) + Engineering Heuristics (`H1`).

---

## 2. Tổng hợp 11 Quyết định Kiến trúc & 3 Quyết định Chốt cuối (A–B–C)

| # | Hạng mục | Quyết định đã chốt (v2.0.1) | Lý do chọn / Điểm nâng cấp so với v1.0 |
| :---: | :--- | :--- | :--- |
| **1** | **Phân loại trình độ** | Thời gian tập + khả năng thực hiện (`training_months`, `weekly_consistency`, `movement_competency`, `progression_history`, `rir_familiarity`, `assessment_confidence`) | Khắc phục lỗi chỉ nhìn số tháng tập ở v1.0; tránh bài toán cold-start khi user chưa có lịch sử. |
| **2** | **Volume theo trình độ** | Bảng khoảng volume riêng theo từng cặp `(level, muscle_group)` (gắn `H1`, `pending`) | Bỏ hệ số nhân phẳng `0.65x / 1.2x` thiếu căn cứ; dễ cập nhật từng nhóm cơ về sau. |
| **3** | **Cách tính Weekly Sets** | Tách riêng `direct_sets` và `indirect_sets` (`conversion_multiplier: disabled`) | `direct_sets` dùng kiểm tra ngưỡng MEV; `direct + indirect` dùng cảnh báo tải tích lũy ở nhóm cơ nhỏ (`front_delts`, `biceps`, `triceps`). |
| **4** | **Sub-muscle Matrix** | Tỷ lệ linh hoạt (`flexible_ratio`) theo mục tiêu & ưu tiên | Bỏ tỷ lệ cứng (vd: `upper_chest >= 30%`) để tránh phạt oan lịch tập tốt. |
| **5** | **Hồi phục (Recovery)** | Bỏ luật cứng 48 giờ; theo dõi tải chồng lấn + RIR + hiệu suất | Không chặn oan lịch Full Body / tần suất cao; cảnh báo khi tải tích lũy vượt ngưỡng. |
| **6** | **Validation Engine** | 3 lớp độc lập: `Safety & Feasibility` (Hard Gate) + `Data Integrity` (100% Required) + `Program Quality` (Weighted Score) | Không để điểm trung bình che giấu lỗi an toàn; tách lỗi map ID khỏi lỗi chuyên môn. |
| **7** | **Dataset Enrichment** | Keyword mapping + kiểm duyệt thủ công (~150–200 bài cốt lõi gắn `verified: true`) | Metadata 3 trường gọn nhẹ: `value`, `source`, `verified`. Không mặc định nhãn keyword là đã xác minh. |
| **8** | **RPE / RIR** | Lưu `target_rir` / `actual_rir` làm đơn vị chính ở Backend | Trực quan hơn cho người dùng; tránh sai số quy đổi cứng `10 - RIR`. |
| **9** | **Estimated Time** | Tính theo từng bài: `Warmup + sum(sets * (exec + rest)) + transition` | Chính xác hơn con số thô `3 phút/set`, phân biệt rõ bài Heavy Compound (180s) và Isolation (60s). |
| **10** | **Entity Resolution** | Fuzzy chỉ tìm ứng viên; bắt buộc qua Hard Constraints; không chắc chắn -> `NEEDS_REVIEW` | Chặn tuyệt đối lỗi đổi nhầm dụng cụ hoặc sai nhóm cơ con. |
| **11** | **Decision Threshold** | Hard Gate + hiệu chỉnh ngưỡng `Program Quality` qua bộ 15 Test Cases | Không hard-code ngưỡng cảm tính `85 / 70` trước khi chạy kiểm thử thực nghiệm. |
| **A** | **Bảng Volume 10 nhóm cơ** | Giữ số v1.0 làm mốc khởi điểm `H1` (`verification_status: pending`) | Có dữ liệu ngay để chạy test, dễ sửa trong JSON sau khi đối chiếu từng bài RP. |
| **B** | **Strength Track RIR & Load** | `rep_range: [1, 6]` + `target_rir: [2, 4]` (`H1`); `%1RM` là trường tùy chọn | Không chặn việc sinh lịch khi user không biết 1RM. |
| **C** | **Phân bổ Hybrid** | Cân bằng theo cấu trúc **Powerbuilding** (1–2 compound đầu buổi cho Strength, bài sau cho Hypertrophy) | Trực quan, dễ code; chưa làm periodization tự động trong v2.0. |

---

## 3. Kiến trúc Hybrid Training Engine & Validation 3 lớp

### Hai nhánh mục tiêu dùng chung lõi dữ liệu
* **Hypertrophy Track:** `priority_rep_range: [6, 15]`, `extended_rep_range: [5, 30]`, `rir_target: [2, 3]`, đánh giá `direct_sets` vs MEV và độ phủ `sub_muscle`.
* **Strength Track:** `priority_rep_range: [1, 6]`, `extended_rep_range: [1, 15]`, `target_rir: [2, 4]` (`H1`), `load_percent_1rm` tùy chọn, kiểm tra có bài compound chính (Main Lift Exposure) đặt đầu buổi.

### Công thức Program Quality (Khởi điểm H1 — Chờ hiệu chỉnh)
`Program_Quality = 0.40 * Volume_and_Track_Alignment + 0.30 * Structure_and_SubMuscle_Coverage + 0.30 * Recovery_and_Time`

### Luồng ra quyết định (Decision Flow)
1. **Layer 1 (`Safety & Feasibility`):** FAIL -> `REJECT` ngay (không chấm điểm bù).
2. **Layer 3 (`Data Integrity`):** Yêu cầu 100% (`exercise_id` tồn tại, mapping hợp lệ, không còn `NEEDS_REVIEW`). FAIL -> `REJECT` hoặc `NEEDS_REVIEW`.
3. **Layer 2 (`Program Quality`):** Chấm điểm 0–100. Trước khi hiệu chỉnh ngưỡng trả `QUALITY_THRESHOLD_PENDING`; sau hiệu chỉnh: Đạt -> `ACCEPT`, Dưới ngưỡng -> `RETRY` (tối đa 2 lần, bơm `failed_reasons[]` vào prompt), Hết retry -> `FALLBACK` (template tĩnh đã kiểm định) hoặc `NEEDS_REVIEW`.

---

## 4. Checknote kiểm tra toàn bộ 5 bản vá trong v2.0.1

- [x] **Vá #1 — `training_level_assessment` & `level_profiles`:** Đã bổ sung đầy đủ vào `baseline_knowledge_v2.json` kèm `level_starting_ranges_h1` riêng cho `beginner`, `intermediate`, `advanced` (không dùng hệ số nhân phẳng).
- [x] **Vá #2 — `retry_policy` & `audit_log_schema`:** Đã khai báo `max_retries: 2` và đầy đủ 17 trường Audit Log bắt buộc (`safety_status`, `data_integrity_status`, `score_breakdown`, `auto_substituted`, `needs_review`, `recovery_warnings`...).
- [x] **Vá #3 — Thông số mặc định H1 cho `estimated_time` & `accumulated_load_warning`:** Đã thêm `warmup_seconds: 600`, `working_set_duration_seconds: 45`, `transition_seconds_per_exercise: 90`, `default_rest_seconds_by_type` (`180/120/60`) và `warning_landmarks_h1` (`front_delts: 18, biceps: 18, triceps: 18`) để chạy được ngay **T10** và **T12**.
- [x] **Vá #4 — Hoàn thiện `evidence_registry.json` (10 nguồn):** Đã bổ sung đầy đủ *Eric Helms (P1)*, *Pelland et al. 2026 (E2)*, *Robinson et al. 2024 (E2)*, *RIR Accuracy Review 2025 (E2)*, *Schoenfeld et al. 2019 (E2)* và *Recovery Review 2024 (E2)* vào `sources` và `parameter_evidence_map`.
- [x] **Vá #5 — Bộ `input_payload` chạy được cho 15 Test Cases:** Đã thêm `mock_exercise_catalog` (8 bài mẫu chuẩn hóa theo `hasaneyldrm/exercises-dataset`) và `input_payload` (`user_profile` + `ai_plan_output`) + `expected_failure_reason` cho toàn bộ **T01–T15**.

---

## 5. Lộ trình triển khai tiếp theo (Next Steps)

1. **Bước 1 — ETL Dataset:** Viết script đọc `data/exercises.json` từ `hasaneyldrm/exercises-dataset`, chạy keyword labeling tạo `master_exercises_enriched.json`, sau đó duyệt tay ~150–200 bài cốt lõi (`verified: true`).
2. **Bước 2 — Code Validation Engine:** Đọc trực tiếp `baseline_knowledge_v2.json`, triển khai 3 lớp kiểm định + Entity Resolution + Estimated Time + Volume Accounting.
3. **Bước 3 — Chạy Suite 15 Test Cases:** Nạp `validation_test_cases_15.json`, xuất báo cáo PASS/FAIL/NEEDS_REVIEW và điểm từng thành phần để hiệu chỉnh ngưỡng ACCEPT chính thức.
4. **Bước 4 — Tích hợp LLM Planner & Audit Log:** Nối API Gemini/LLM với vòng lặp Retry (tối đa 2 lần) và bộ Fallback templates tĩnh.
