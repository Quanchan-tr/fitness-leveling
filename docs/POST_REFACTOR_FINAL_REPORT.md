# FitTrack AI — Post-Refactor Validation, Backend Completion & Mobile Stabilization Final Report

**Ngày hoàn thành:** 2026-11-30  
**Branch Git:** `main`  
**Tài liệu liên quan:**
- [POST_REFACTOR_VALIDATION.md](file:///c:/Users/PC/Downloads/QuanTran_download/YEAR-3-first-seme/IS207%20Ph%C3%A1t%20tri%E1%BB%83n%20%E1%BB%A9ng%20d%E1%BB%A5ng%20web/Fitness-tracking-3d/docs/POST_REFACTOR_VALIDATION.md)
- [BACKEND_IMPLEMENTATION_PLAN.md](file:///c:/Users/PC/Downloads/QuanTran_download/YEAR-3-first-seme/IS207%20Ph%C3%A1t%20tri%E1%BB%83n%20%E1%BB%A9ng%20d%E1%BB%A5ng%20web/Fitness-tracking-3d/docs/BACKEND_IMPLEMENTATION_PLAN.md)
- [MOBILE_REFACTOR_AUDIT.md](file:///c:/Users/PC/Downloads/QuanTran_download/YEAR-3-first-seme/IS207%20Ph%C3%A1t%20tri%E1%BB%83n%20%E1%BB%A9ng%20d%E1%BB%A5ng%20web/Fitness-tracking-3d/docs/MOBILE_REFACTOR_AUDIT.md)
- [MOBILE_REFACTOR_FINAL_REPORT.md](file:///c:/Users/PC/Downloads/QuanTran_download/YEAR-3-first-seme/IS207%20Ph%C3%A1t%20tri%E1%BB%83n%20%E1%BB%A9ng%20d%E1%BB%A5ng%20web/Fitness-tracking-3d/docs/MOBILE_REFACTOR_FINAL_REPORT.md)

---

## 1. Tổng quan thực hiện & Tuân thủ kiến trúc

Toàn bộ công việc được thực hiện nối tiếp từ kết quả P0–P11 hiện có trên workspace mà không viết lại các phần đã ổn định và giữ nguyên hoàn toàn stack công nghệ:
- **Mobile Android:** Android Native (Kotlin 2.1.0, JDK 17, Android SDK 35), XML Layout + ViewBinding, Material Design 3, Jetpack Navigation cho Auth, Multi-Activity cho Dashboard và các hub chính, Retrofit REST API, giữ định hướng giao diện cam chủ đạo của FitTrack AI.
- **Backend:** Laravel 11 REST API prefix `/api/v1`, PostgreSQL 16, Laravel Sanctum, FastAPI Pose Worker, giữ nguyên tương thích ngược cho cả Android Mobile và Web Frontend (`frontend/`).
- **Quy tắc dữ liệu:** Không sử dụng mock data hoặc fallback giả mạo dữ liệu server trong luồng production; sửa các chỗ ép giá trị mặc định (`0f`/`10`) và âm thầm thay lỗi mạng bằng dữ liệu mẫu.

---

## 2. Trạng thái Git & Phạm vi file đã thay đổi / tạo mới

### 2.1. Tóm tắt `git status -s`
Trên branch `main`, toàn bộ các thay đổi (bao gồm cả phần P0–P11 trước đó và phần bổ sung/sửa lỗi đợt này) đang ở trạng thái uncommitted trên working tree (không chạy `git reset`/`checkout`/`revert`):
- **Docs (`docs/`):** tạo mới `POST_REFACTOR_VALIDATION.md`, `BACKEND_IMPLEMENTATION_PLAN.md`, `POST_REFACTOR_FINAL_REPORT.md` (cùng `MOBILE_REFACTOR_AUDIT.md`, `MOBILE_REFACTOR_FINAL_REPORT.md` trước đó).
- **Backend (`backend/`):**
  - Chỉnh sửa 22 file PHP (Controllers, Models, FormRequests, Middleware, Jobs, Services, Seeder, `routes/api.php`).
  - Tạo mới 4 migration (`2026_11_30_000001..000004`) và 1 model `XpEvent.php`.
  - Tạo mới 8 file test PHPUnit trong `backend/tests/` (`TestCase.php`, 1 Unit test, 6 Feature tests).
- **Mobile (`mobile/`):**
  - Chỉnh sửa các tầng API/DTO/Session, Auth/Onboarding, Workouts/AI Planner/Routines/ActiveWorkout, 3D Avatar/Wardrobe, Nutrition/BodyMetrics, Dashboard/Profile/Community/BottomNav, XML layouts & `ids.xml`.
  - Tạo mới trong đợt này: `ApiErrorParser.kt`, `AiScheduleHelper.kt`, `RoutineExtractionAndAiScheduleTest.kt`, `ContractDtosAndErrorParserTest.kt` (cùng các helper/validator/test đã có từ P0–P11).

> **Lưu ý Git quan trọng:** File `.gitignore` dòng `106` có rule `*/tests/`, khiến `git status -s` mặc định ẩn 8 file vừa tạo trong `backend/tests/`. Không tự ý chỉnh sửa `.gitignore`; đã ghi nhận ở mục Rủi ro & Bước tiếp theo để người dùng quyết định thêm ngoại lệ `!backend/tests/`.

---

## 3. Kết quả xác minh lại P0–P11 & Sửa lỗi P0/P1/P2

Trong Giai đoạn 0 ([POST_REFACTOR_VALIDATION.md](file:///c:/Users/PC/Downloads/QuanTran_download/YEAR-3-first-seme/IS207%20Ph%C3%A1t%20tri%E1%BB%83n%20%E1%BB%A9ng%20d%E1%BB%A5ng%20web/Fitness-tracking-3d/docs/POST_REFACTOR_VALIDATION.md)), đã kiểm tra trực tiếp 11 module P0–P11 và 11 nhóm API, phát hiện 24 lỗi thực tế (7 P0, 10 P1, 7 P2). Các lỗi trọng yếu đã được xử lý trong đợt này:

| Nhóm lỗi | Vấn đề gốc đã xác minh | Biện pháp xử lý đã thực hiện |
|---|---|---|
| **P0 #1** | `AiWorkoutPlannerActivity.dayKeyToIso()` gửi `"1".."7"` gây HTTP `422` sau khi đã `DELETE` routine cũ (mất lịch tập). | Tạo `AiScheduleHelper` chuẩn hóa `"T2".."CN"` / `"1".."7"` -> `"monday".."sunday"`; chuyển `executeApplySchedule()` sang endpoint transaction mới `POST /api/v1/routines/apply-ai-schedule`; thêm `isApplyingSchedule` guard & persistent `pendingApplyIdempotencyKey`; giữ nút Undo/Retry an toàn. |
| **P0 #2** | `LogMealModalActivity` gửi `PROTEIN`/`CARB`/`VEGGIE`/`WHEY` không khớp 23 danh mục tiếng Việt -> luôn trả `0` món. | Tạo `FoodCategoryMapper` map sang `"Thịt"`, `"Cơm"`, `"Rau củ"`, `"Sữa & chế phẩm"`; tách từ khóa JSON fallback đồng bộ giữa Backend (`FoodController`) và Mobile (`FoodRepository`), expose `FoodSearchResult` metadata. |
| **P0 #3** | `extractRoutineExercises()` tự điền `weightKg = 0f`, `reps = 10`, làm mất `note` và lệch camelCase/snake_case. | Sửa `extractRoutineExercises()` đọc cả snake_case & camelCase, giữ `null` cho hiệp trống, parse đầy đủ `note`; sửa `CreateRoutineActivity` giữ đúng `0f` khi re-render. |
| **P0 #4** | `ActiveWorkoutActivity` ép `null -> 0`, `ExerciseDetailBottomSheet` thiếu `EXERCISE_ID`, `completeWorkoutLog` sai wrapper DTO nên luôn báo `+0 XP`. | Cho phép `weightKg`/`reps` nullable trên `ActiveWorkoutSet` (bài đơn khởi tạo 1 hiệp trống với hint `"Nhập kg"`/`"Nhập reps"`), truyền `EXERCISE_ID`, `ROUTINE_ID`, `DURATION_SEC`, kiểm tra lỗi `addWorkoutSet`, tạo `CompleteWorkoutLogRequest`/`CompleteWorkoutLogData` đọc đúng `{ log, gamification, message }`. |
| **P0 #5** | `PUT /routines/{id}` với `schedule_days: []` bị HTTP `422` khi bỏ chọn ngày tập cuối cùng. | Sửa rule thành `'schedule_days' => 'sometimes|array'` ở `WorkoutRoutineController::update`. |
| **P0 #6 & B5** | Quest Dinh dưỡng (`+50 XP`) và Pose Check (`+75 XP`) chưa từng thưởng XP; `addXp()` chưa khóa dòng DB. | Bổ sung bảng `xp_events` (`UNIQUE(user_id, event_key)`), khóa `lockForUpdate()` trong `DB::transaction()` tại `GamificationService`, tích hợp vào `NutritionLogController::store`, `PoseCheckController::realtimeResult`, `ProcessPoseCheckJob`, `WorkoutLogController::addSet` & `complete`. |
| **P0 #7 (Security)** | IDOR trong `CommunityController::store` (`workout_log_id`/`pose_check_session_id` không kiểm tra ownership). | Ràng buộc `Rule::exists(...)->where('user_id', $user->id)` ở `CommunityController::store`; bọc `toggleLike()` trong `DB::transaction()` + `lockForUpdate()`. |
| **P1 #8–#17** | Chưa đọc `errorBody()`, rò rỉ `SessionManager` khi đổi tài khoản, `401` chưa logout, cắt chuỗi equipment giữa token, mục tiêu AI `"hypertrophy"` cứng, leak material 3D & lỗi unequip, lệch `INITIAL_TAB`/`DEFAULT_TAB`, `onResume()` gọi trùng API, `IdempotencyMiddleware` khóa vĩnh viễn khi exception, nhánh chết Rule Engine/Seeder. | Bổ sung `ApiErrorParser`, interceptor `401 -> SESSION_EXPIRED`, `SessionManager.clearSession()` xóa toàn bộ khóa user-scoped + thêm `hydrateFromUserDto`/`hydrateFromUserProfile`, sửa `normalizeEquipmentForApi()` cắt theo ranh giới token `<= 50` ký tự, sửa `SHARED_MATS` & unequip ở `character3d.html`/`WardrobeModalActivity`, đồng bộ `INITIAL_TAB`/`DEFAULT_TAB`, giới hạn Back hijack chỉ ở root tabs trong `BottomNavHelper` với `R.id.tag_back_callback_registered`, TTL throttle `onResume()` ở 5 hub, vá `IdempotencyMiddleware` (`request_hash` + `try/catch`), sửa `WorkoutPlanRuleEngine` & `DatabaseSeeder`. |
| **P2 #18–#24** | `ExerciseFilterHelper` match `"lưng dưới"` vào `"Back"` trước `"Lower Back"`; `WorkoutsActivity` & XML còn text mẫu; `RoutineDetailActivity` refetch thừa; Dashboard cứng `2200 kcal` & `routines.first()`; `BodyMetricsActivity` lưu số đo vòng local-only, chưa có DELETE API, lọc trùng đảo ngược; Profile thiếu `workout_stats` & `social_stats`; Community like không rollback & comment không cuộn. | Đảo ưu tiên `"lưng dưới"` -> `"Lower Back"`; xử lý `is_rest_day` & bỏ text mẫu XML; `RoutineDetailActivity` gọi `getRoutineDetail`; Dashboard dùng `NutritionCalculator` + lọc routine theo thứ hôm nay; tích hợp B1 (5 cột số đo vòng + `DELETE /body-metrics/{id}`), B2 (`GET /auth/stats` + `perPage`), B8 (`duration_sec`, `routine_id`, `completed_at`); Community bổ sung rollback like, `ScrollView` comment và error/retry. |

---

## 4. Hoàn thiện Backend (`backend/`)

### 4.1. Các hạng mục đã triển khai theo Kế hoạch được duyệt
1. **B5 + B9 (`xp_events` Ledger & Gamification Atomic):**
   - Migration `2026_11_30_000001_create_xp_events_table.php` + Model `XpEvent`.
   - `GamificationService.php`: `WORKOUT_QUEST_XP = 100`, `NUTRITION_QUEST_XP = 50`, `POSE_CHECK_QUEST_XP = 75`, `addXp()` và `grantXpOnce()` dùng `DB::transaction()` + `lockForUpdate()`.
   - Tích hợp vào `NutritionLogController::store`, `PoseCheckController::realtimeResult`, `ProcessPoseCheckJob::handle`, `WorkoutLogController::addSet` (`workout_set:{id}`) & `complete()`.
   - `PoseCheckSession::$fillable` thêm `'id'`; `PoseCheckController::upload` dọn file video private trong `catch (\Throwable)` khi lưu DB thất bại và sửa docblock URL.
2. **B4 (Exercise Multi-Filter & Sửa `FitnessGoal` chết):**
   - `ExerciseController.php`: `parseMultiParam()` hỗ trợ đa giá trị cho `equipment` và `muscle_groups`/`muscle_group`/`category`/`body_part` (khớp cả `secondary_muscles`), giữ tương thích tham số đơn cũ; hỗ trợ tách đa từ khóa `q`.
   - `WorkoutPlanRuleEngine.php`: sửa `'strength'` -> `'gain_muscle'` và `'lose_fat'` -> `'lose_weight'`.
   - `DatabaseSeeder.php`: sửa `'muscle_gain'` -> `'gain_muscle'`, `'very_active'` -> `'active'`.
   - `FoodController.php`: chuẩn hóa tách từ khóa tiếng Việt không dấu cho nhánh JSON fallback và sắp xếp theo `name`.
3. **Security & Idempotency Hardening:**
   - `CommunityController.php`: khóa IDOR attachment ở `store()` bằng `Rule::exists(...)->where('user_id', ...)`; đồng bộ `toggleLike()` trong transaction + `lockForUpdate()`.
   - `IdempotencyMiddleware.php` + migration `2026_11_30_000004_add_request_hash_to_idempotency_records_table.php` + `IdempotencyRecord.php`: lưu `request_hash` chống dùng nhầm key khác payload (`422`), giải phóng lock trong `catch (\Throwable)` khi controller throw exception.
4. **B1 (Body Metrics Circumferences & Delete):**
   - Migration `2026_11_30_000002_add_circumferences_to_body_metrics_table.php`: thêm 5 cột nullable `decimal(5,2)` (`chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`) kèm `down()`.
   - `BodyMetric.php`, `StoreBodyMetricRequest.php`, `BodyMetricController.php`: validate và lưu số đo vòng (cho phép log chỉ có số đo vòng bằng fallback cân nặng hiện tại), giữ nguyên các field không gửi khi update cùng ngày, bổ sung `DELETE /api/v1/body-metrics/{id}` đồng bộ lại cân nặng mới nhất về `users.weight_kg`.
5. **B2 (User Statistics Endpoint):**
   - `AuthController::stats` (`GET /api/v1/auth/stats`): tính `social_stats` (followers, following, posts), `workout_stats`, `weekly_breakdown` (loại bỏ fallback `45` phút giả, lọc user không bị ban/xóa).
6. **B7 & B8 (Atomic AI Schedule & Workout Log Completion):**
   - Migration `2026_11_30_000003_add_completion_fields_to_workout_logs_table.php`: thêm nullable `routine_id`, `duration_sec`, `completed_at` + index trên `workout_logs`.
   - `WorkoutRoutineController::applyAiSchedule` (`POST /api/v1/routines/apply-ai-schedule` có `IdempotencyMiddleware`): xóa routine trùng ngày được xác nhận và tạo/cập nhật danh sách routine mới trong một `DB::transaction()`. `AiOrchestrationService::attachSavedRoutine` cũng bọc transaction với `lockForUpdate()`.
   - `WorkoutLogController::store` & `complete`, `StoreWorkoutLogRequest`, `WorkoutLog`: lưu `routine_id`, `duration_sec`, `completed_at` và trả về đúng cấu trúc `{ data: { log, gamification, message } }`.

### 4.2. Các hạng mục KHÔNG triển khai (`NOT IMPLEMENTED / DEFERRED`) theo quyết định đã chốt
- **B3 (Community Media Upload):** Hoãn triển khai theo phê duyệt (`NOT IMPLEMENTED`).
- **Shop / Ví FITCOIN:** Hoãn triển khai theo phê duyệt (`NOT IMPLEMENTED`).
- **B6 (Thêm 3 món đơn lẻ trong `nutrition_dataset.json`):** Giữ nguyên bộ dữ liệu gốc theo lựa chọn hoãn (`NOT IMPLEMENTED` — chỉ sửa tokenization tìm kiếm trong `FoodController` và `FoodCategoryMapper` ở Mobile).

---

## 5. Kiểm thử tự động đã bổ sung & Kết quả thực tế

### 5.1. Mobile JVM Unit Tests (`mobile/app/src/test/`)
Bổ sung mới trong đợt này:
- `RoutineExtractionAndAiScheduleTest.kt` (2 tests): kiểm tra `extractRoutineExercises()` giữ nguyên set `null`, parse `note`, hỗ trợ snake_case & camelCase; kiểm tra `AiScheduleHelper` chuẩn hóa `"T2".."CN"` / `"1".."7"` -> `"monday".."sunday"`.
- `ContractDtosAndErrorParserTest.kt` (4 tests): kiểm tra `ApiErrorParser` đọc `{error:{code,message,details}}` & `{message,errors}`, `FoodCategoryMapper`, deserialization `CompleteWorkoutLogData` & `AuthStatsData`.

**Kết quả chạy thực tế sau lần chỉnh sửa cuối cùng:**
- Lệnh chạy qua ổ đĩa ánh xạ ASCII tạm (`subst`) do đường dẫn workspace có ký tự tiếng Việt Unicode:
  `gradlew.bat -p <drive>:\mobile assembleDebug testDebugUnitTest --no-daemon`
- **Kết quả Gradle:** `BUILD SUCCESSFUL in 2m 31s` (`Command exited with code 0`).
- **APK Build Artifact:** `mobile/app/build/outputs/apk/debug/app-debug.apk` (`12,133,442` bytes).
- **Tổng hợp JUnit XML (`mobile/app/build/test-results/testDebugUnitTest/TEST-*.xml`):** **10 file test, `35/35 PASSED`, `0` skipped, `0` failures, `0` errors**:
  - `AdminModelsSerializationTest`: 1/1
  - `ContractDtosAndErrorParserTest`: 4/4
  - `NetworkSerializationTest`: 9/9
  - `OnboardingInputValidatorTest`: 7/7
  - `RoutineExtractionAndAiScheduleTest`: 2/2
  - `UiDataFormattingTest`: 3/3
  - `AvatarOutfitBridgeTest`: 2/2
  - `ExerciseFilterHelperTest`: 3/3
  - `GamificationProgressTest`: 2/2
  - `NutritionCalculatorTest`: 2/2

### 5.2. Backend PHPUnit Tests (`backend/tests/`)
Đã viết sẵn 8 file (chỉ mới kiểm tra tĩnh cấu trúc PHP):
- `backend/tests/TestCase.php`
- `backend/tests/Unit/GamificationServiceTest.php`
- `backend/tests/Feature/GamificationXpAndPoseTest.php`
- `backend/tests/Feature/ExerciseFilterTest.php`
- `backend/tests/Feature/BodyMetricTest.php`
- `backend/tests/Feature/AuthStatsTest.php`
- `backend/tests/Feature/ApplyAiScheduleAndCompletionTest.php`
- `backend/tests/Feature/IdempotencyAndCommunitySecurityTest.php`

**Kết quả kiểm tra thực tế trên máy host:**
- `where.exe php` không tìm thấy PHP CLI; `docker info --format '{{.ServerVersion}}'` báo lỗi không kết nối được `//./pipe/dockerDesktopLinuxEngine` (Docker Desktop daemon chưa bật).
- Đã chạy kiểm tra tĩnh bằng Python trên 35 file PHP tạo mới/chỉnh sửa trong `backend/`: tất cả 35/35 file tồn tại và mở đầu bằng `<?php` hợp lệ (ghi nhận `AiOrchestrationService.php:490` có `}` bên trong chuỗi regex `([\}\]])`, đã đọc trực tiếp xác nhận cú pháp đúng).
- **Thực thi `php artisan test` & `php artisan migrate`:** **`BLOCKED`** do thiếu PHP runtime/Docker daemon đang tắt — chưa được kiểm chứng lúc runtime.

---

## 6. Bảng phân loại trạng thái tổng thể

| Hạng mục / Module | Trạng thái | Căn cứ xác minh |
|---|---|---|
| Build Android Debug APK (`assembleDebug`) | `VERIFIED` | Chạy Gradle sau edit cuối cùng: `BUILD SUCCESSFUL`, tạo `app-debug.apk` (`12,133,442` bytes). |
| Mobile JVM Unit Tests (10 suites, 35 tests) | `VERIFIED` | Chạy `testDebugUnitTest` sau edit cuối cùng: `35/35 PASSED`, `0` skipped/failed/error. |
| Mobile Code Refactor & API Contract Integration | `PARTIALLY VERIFIED` | Biên dịch Kotlin/Java pass sạch và unit test DTO/helper pass; chưa chạy instrumentation UI test / emulator / thiết bị vật lý. |
| Backend B1, B2, B4, B5, B7, B8, B9 & Security Fixes | `BLOCKED` | Đã viết đầy đủ code, migration, seeder fix, route và 8 file PHPUnit test, kiểm tra tĩnh 35 file; chưa thể chạy `php artisan migrate` / `php artisan test` vì Docker Desktop engine tắt và máy host không có PHP. |
| UI Runtime: Three.js WebView, CameraX Pose WS, Swipe/Keyboard | `BLOCKED` | Chưa kiểm thử trên Emulator hoặc thiết bị Android thật trong phiên này. |
| B3 (Community Media Upload), Shop/Ví FITCOIN, thêm 3 món B6 | `NOT IMPLEMENTED` | Đã chốt hoãn (`DEFERRED`) trong kế hoạch được duyệt. |

---

## 7. Rủi ro còn tồn tại & Lưu ý tương thích

1. **Migration & PHPUnit Backend chưa chạy runtime:** Toàn bộ 4 migration mới và 7 bộ PHPUnit Feature/Unit tests cần được chạy thực tế trong container Laravel/PostgreSQL (hoặc SQLite test env theo `phpunit.xml`) trước khi merge/deploy. Lưu ý nếu chạy PostgreSQL vs SQLite (`phpunit.xml`), kiểm tra các truy vấn `ilike` hoặc `jsonb` trong môi trường test của CI/Docker.
2. **Android Multi-Activity Back/Lifecycle & WebView trên thiết bị thật:** Chức năng dọn `SHARED_MATS` trong `character3d.html`, camera Pose Check, vuốt ngang trên các màn hình có RecyclerView/ScrollView và bàn phím `adjustResize` mới được kiểm tra qua code + compile, chưa test UI thực tế trên thiết bị.
3. **Rule `*/tests/` trong `.gitignore:106`:** 8 file trong `backend/tests/` đang bị `.gitignore` bỏ qua nếu chạy `git add` thông thường.
4. **Đường dẫn workspace tiếng Việt trên Windows:** Chạy Gradle trực tiếp trên đường dẫn có dấu tiếng Việt gặp lỗi JVM classpath của Gradle wrapper; cần tiếp tục dùng ánh xạ `subst` ổ đĩa ASCII tạm như bên dưới khi build trên máy Windows này.
5. **Tương thích Web Frontend:** Giữ nguyên cấu trúc `{ data, meta, error }`, không gắn thêm `IdempotencyMiddleware` bắt buộc lên `POST /body-metrics`, `POST /pose-check/realtime/result`, `POST /avatar/equip`, `POST /community/posts/{id}/comments`, và giữ song song query params cũ tại `GET /exercises`.

---

## 8. Các bước chạy kiểm chứng Backend & Build Mobile tiếp theo

### Bước 1: Khởi động Docker Desktop và chạy Migration + PHPUnit cho Backend
```powershell
# 1. Mở Docker Desktop và chờ Linux engine sẵn sàng, sau đó kiểm tra:
docker info

# 2. Khởi động stack container và chạy migration + test (kiểm tra tên service app trong docker-compose.yml nếu khác "backend"):
docker compose up -d
docker compose exec backend php artisan migrate --status
docker compose exec backend php artisan migrate
docker compose exec backend php artisan test
```

### Bước 2: (Tùy chọn) Cho phép Git theo dõi `backend/tests/`
Kiểm tra `git status -s -u backend/tests/` hoặc thêm ngoại lệ `!backend/tests/` và `!backend/tests/**` vào `.gitignore` nếu muốn commit bộ test Laravel vừa tạo.

### Bước 3: Lệnh build & test Mobile Android trên máy Windows (với `subst` ASCII)
```powershell
$drv = ((70..90 | ForEach-Object { [char]$_ }) | Where-Object { -not (Test-Path "${_}:") } | Select-Object -Last 1) + ":"
subst $drv (Get-Location).Path
try { & "$drv\mobile\gradlew.bat" -p "$drv\mobile" assembleDebug testDebugUnitTest --no-daemon } finally { subst $drv /D }
```
