# FitTrack AI Workout Planner — Baseline v2.0.1 Complete Package

Gói tài liệu và cấu hình hoàn chỉnh cho hệ thống đánh giá lịch tập AI Planner (FitTrack).

## Danh sách file trong gói
1. `FitTrack_AI_Workout_Baseline_v2_Master_Spec.md` — Tài liệu tổng hợp toàn bộ dự án, quyết định kiến trúc, quy tắc khoa học/kỹ thuật và Checknote triển khai.
2. `baseline_knowledge_v2.json` — File cấu hình chuẩn (v2.0.1) để Backend & Validation Engine đọc trực tiếp (đã vá đủ `level_profiles`, `retry_policy`, `audit_log_schema`, `estimated_time` defaults và `warning_landmarks_h1`).
3. `evidence_registry.json` — Danh mục 10 nguồn khoa học & thực hành (`E1/E2/P1/H1`) ánh xạ tới từng tham số trong baseline.
4. `validation_test_cases_15.json` — Bộ 15 test cases (T01–T15) kèm `mock_exercise_catalog` và JSON `input_payload` sẵn sàng chạy test tự động.

## Lưu ý triển khai
- Mọi giá trị mang nhãn `H1` là giá trị kỹ thuật khởi điểm để chạy thử nghiệm và hiệu chỉnh ngưỡng, không phải ngưỡng sinh lý tuyệt đối.
- Các nguồn có ghi chú `verification_note` trong `evidence_registry.json` cần đối chiếu lại DOI trực tiếp trên PubMed nếu trích dẫn trong báo cáo học thuật.
