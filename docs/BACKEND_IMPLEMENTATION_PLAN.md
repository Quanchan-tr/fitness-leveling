# FitTrack AI — Backend Completion & Implementation Plan (B1–B12)

**Ngày lập:** 2026-11-30  
**Trạng thái:** **CHỜ PHÊ DUYỆT (Backend Approval Gate)** — Chưa sửa bất kỳ file Backend, Migration, Schema, Route hoặc Seeder nào.  
**Nguyên tắc:** Giữ nguyên kiến trúc Laravel 11 + PostgreSQL 16 + Sanctum + FastAPI Pose Worker, tương thích ngược hoàn toàn với cả **Mobile Android** và **Web Frontend (`frontend/`)**, không tạo bảng thừa, không chạy migration phá hủy dữ liệu cũ.

---

## Bảng phân loại ưu tiên tổng thể (Đã chốt quyết định thiết kế)

| Mức độ | Nhóm | Nội dung chính | Ghi chú quyết định đã thống nhất |
|---|---|---|---|
| **MUST FIX** | **B5** | Daily Quest XP + `xp_events` Ledger + Pose Check Upload/Job verification + Atomic `addXp()` | Dùng bảng `xp_events` (`UNIQUE(user_id, event_key)`) + `DB::transaction` + `lockForUpdate()`. |
| **MUST FIX** | **B4** | Exercise Multi-Filter (`equipment`, `muscle_groups`, `secondary_muscles`, `q`) + Sửa nhánh chết `FitnessGoal` | Giữ nguyên 3 enum chuẩn (`lose_weight`, `gain_muscle`, `maintain`), sửa `'strength'`/`'lose_fat'` trong Rule Engine & Seeder. |
| **MUST FIX** | **Sec/Data** | Vá IDOR `CommunityController::store`, transaction `toggleLike`, `IdempotencyMiddleware` try/catch, cho phép `schedule_days: []` ở `PUT /routines/{id}` | Khắc phục lỗi bảo mật/dữ liệu thực tế phát hiện ở Giai đoạn 0. |
| **HIGH PRIORITY** | **B1** | Body Metrics 5 cột số đo vòng nullable (Phương án A) + `DELETE /api/v1/body-metrics/{id}` | Chọn Phương án A (1 bảng `body_metrics`, tương thích ngược 100% Web & Mobile). |
| **HIGH PRIORITY** | **B2** | Profile & Workout Statistics (`GET /api/v1/auth/stats`) | Endpoint riêng, giữ `/auth/me` gọn nhẹ. |
| **DESIGN FIRST** | **B7** | AI Schedule Transaction (`POST /api/v1/routines/apply-ai-schedule`) | Thay thế chuỗi `DELETE`/`PUT`/`POST` rời rạc bằng 1 `DB::transaction`. |
| **DESIGN FIRST** | **B8** | Giữ `workout_routines` + Bổ sung cột hoàn thành vào `workout_logs` (`routine_id`, `duration_sec`, `completed_at`) | Không tách bảng `schedules` thừa; mở khóa dữ liệu thật cho `complete` và biểu đồ Thời lượng B2. |
| **DESIGN FIRST** | **B9** | `xp_events` Ledger + Hardening `IdempotencyMiddleware` + Thiết kế tương lai FITCOIN Ledger | Không triển khai ví/shop FITCOIN ở đợt này. |
| **DEFER** | **B3** | Community Media Upload | Tạm hoãn — chỉ ghi đặc tả thiết kế, không tạo migration/endpoint. |
| **DEFER** | — | Shop / Ví FITCOIN | Tạm hoãn (`AvatarItemSeeder` hiện có `0` item dùng `unlock_type='FITCOIN'`). |
| **OPTIONAL** | **B6** | Bổ sung 3 món Nutrition thiếu (`Phở tái`, `Ức gà` RAW, `Rau cải` RAW) & chuẩn hóa lọc JSON fallback | Tạm hoãn thêm 3 món trong dataset cho đến khi có nguồn trích dẫn được duyệt; sửa tokenization JSON fallback. |
| **OPTIONAL** | **B10–B12** | Avatar Error Contract, API Error Envelope thống nhất, Pagination & Query Performance | Đặc tả tham khảo; triển khai sau nếu có nhu cầu. |

---

## Phần I — MUST FIX

### [B5] Daily Quest XP Awards, Atomic XP Update & Pose Check Upload Pipeline

#### 1. Vấn đề thực tế
1. Hai nhiệm vụ hằng ngày `quest_nutrition` (`+50 XP`) và `quest_pose_check` (`+75 XP`) chỉ hiển thị tiến độ đọc từ DB, không bao giờ cộng XP khi người dùng log bữa ăn hoặc hoàn thành Pose Check.
2. `GamificationService::addXp()` đọc `$user->xp` rồi ghi đè không khóa dòng DB, dễ mất XP khi nhiều request `addSet` chạy đồng thời.
3. Chưa có cơ chế ledger chống cộng trùng XP khi retry request, nhấn nhiều lần hoặc Queue Worker chạy lại `ProcessPoseCheckJob`.
4. Luồng `PoseCheckController::upload` -> `ProcessPoseCheckJob` -> `PoseWorkerClient` chưa có Feature/Unit test kiểm chứng UUID session, chưa dọn file video nếu DB lỗi, và sai chính tả URL trong docblock.

#### 2. File hiện tại liên quan
- `backend/app/Services/GamificationService.php` (`lines 15-81, 163-212`)
- `backend/app/Http/Controllers/Api/V1/NutritionLogController.php` (`lines 29-56`)
- `backend/app/Http/Controllers/Api/V1/PoseCheckController.php` (`lines 50-107`)
- `backend/app/Jobs/ProcessPoseCheckJob.php` (`lines 41-105`)
- `backend/app/Models/PoseCheckSession.php` (`lines 48-67`)
- `backend/app/Models/User.php`, `backend/database/migrations/2026_11_04_000001_add_gamification_columns_to_users_table.php`

#### 3. Nguyên nhân đã xác minh
- `NutritionLogController::store` chỉ gọi `NutritionLog::create(...)` và trả `{data: $log}`, không gọi `GamificationService`.
- `PoseCheckController::realtimeResult` và `ProcessPoseCheckJob::handle` không gọi `GamificationService`.
- `GamificationService::addXp()` dùng `$user->update(['xp' => $newXp, 'level' => $newLevel])` không dùng `DB::transaction` / `lockForUpdate()`.
- `PoseCheckController::upload` vượt `$fillable` bằng cách gán trực tiếp `$session->id = $sessionId`, dễ gãy nếu refactor sang `create([...])`, và không xóa file video private trong block `catch` nếu insert DB thất bại.

#### 4. API hiện tại
- `POST /api/v1/nutrition-logs` (`IdempotencyMiddleware`): trả `201 { data: NutritionLog }`.
- `POST /api/v1/pose-check/realtime/result` (không có `IdempotencyMiddleware`): trả `201 { data: PoseCheckSession }`.
- `POST /api/v1/pose-check/upload` (`IdempotencyMiddleware`): trả `202 { data: { session_id, status: "pending" } }`.

#### 5. API đề xuất
- Giữ nguyên path, method và middleware trên các endpoint hiện có (không ép `Idempotency-Key` lên `realtime/result` để giữ tương thích Web).
- Tự động thưởng XP tối đa 1 lần/ngày cho mỗi quest thông qua bảng `xp_events` (`UNIQUE(user_id, event_key)`):
  - `NutritionLogController::store`: gọi `grantXpOnce($user, "quest:nutrition:{$today}", 50, 'quest_nutrition', $log->id)` và trả thêm trường `gamification` trong `data` (hoặc meta phụ tương thích ngược).
  - `PoseCheckController::realtimeResult` & `ProcessPoseCheckJob::handle` (chỉ khi `status === 'completed'` và `rep_count > 0 || score > 0`): gọi `grantXpOnce($user, "quest:pose_check:{$today}", 75, 'quest_pose_check', $session->id)`.
- Đưa `WorkoutLogController::store` và `addSet` sử dụng cùng hàm cộng XP nguyên tử / ledger (`grantXpOnce` hoặc khóa `lockForUpdate()`).
- Bổ sung `'id'` vào `PoseCheckSession::$fillable` (an toàn khi có cả gán trực tiếp và `create`), dọn file video nếu DB exception trong `upload()`, sửa docblock `/sessions` -> `/upload`.

#### 6. Request / Response
- **Request:** Không đổi request từ client (XP được tính 100% tại Backend, **từ chối/bỏ qua mọi giá trị XP client gửi**).
- **Response `POST /api/v1/nutrition-logs` (`201`):**
```json
{
  "data": {
    "id": "uuid",
    "log_date": "2026-11-30",
    "meal_type": "lunch",
    "food_name": "Cơm tấm",
    "calories": 650,
    "xp_awarded": 50,
    "gamification": {
      "level": 2,
      "xp": 150,
      "current_streak": 1
    }
  }
}
```
- **Response `POST /api/v1/pose-check/realtime/result` (`201`):** trả `{ "data": { ...PoseCheckSession, "xp_awarded": 75, "gamification": { ... } } }`.

#### 7. Database schema hiện tại
- `users`: `xp (int)`, `level (int)`, `current_streak (int)`, `last_active_date (date)`.
- `pose_check_sessions`: `id (uuid PK)`, `user_id`, `exercise_id`, `mode`, `video_path`, `status`, `rep_count`, `score`, `feedback_json`, `completed_at`.
- Chưa có bảng `xp_events`.

#### 8. Migration cần thêm hoặc sửa
Tạo migration mới `create_xp_events_table.php` (gắn chung với thiết kế ledger B9):
- `id`: `uuid()->primary()`
- `user_id`: `foreignUuid('user_id')->constrained('users')->cascadeOnDelete()`
- `event_key`: `string('event_key', 120)` — ví dụ `quest:nutrition:2026-11-30`, `quest:pose_check:2026-11-30`, `workout_log:{id}`, `workout_set:{id}`
- `source_type`: `string('source_type', 40)`
- `source_id`: `uuid('source_id')->nullable()`
- `xp_delta`: `integer('xp_delta')`
- `created_at`: `timestamp('created_at')->useCurrent()`
- Constraint: `unique(['user_id', 'event_key'])`, index `['user_id', 'created_at']`.
- `down()`: `Schema::dropIfExists('xp_events')`.

#### 9. Tác động tới dữ liệu cũ
- Không chỉnh sửa dữ liệu cũ; bảng `users.xp` và `users.level` hiện hữu giữ nguyên. User cũ nhận thưởng quest kể từ ngày triển khai mà không cần backfill mạo hiểm.

#### 10. Tác động tới Mobile
- Sau khi triển khai B5, cập nhật nhẹ `LogMealModalActivity` / `AiPoseActiveSessionActivity` để đọc tùy chọn `gamification` / `xp_awarded` và làm mới XP hiển thị trên Dashboard/Daily Quests (không phá vỡ code Mobile hiện tại nếu bỏ qua các field mới).

#### 11. Cách tương thích ngược
- Giữ nguyên toàn bộ key gốc trên `NutritionLog` và `PoseCheckSession`. Cả Web (`frontend/src/hooks/useFoodLog.ts`, `frontend/src/app/ai-coach`) và Mobile hiện tại đều bỏ qua các thuộc tính JSON bổ sung một cách an toàn.

#### 12. Test cases (`backend/tests/Feature/GamificationXpAndPoseTest.php`)
1. Log bữa ăn đầu tiên trong ngày cộng đúng `+50 XP`; log bữa thứ 2 hoặc retry cùng ngày cộng `0 XP`.
2. Gửi `realtimeResult` lần 1 cộng `+75 XP`; gửi lặp lại 2 lần đồng thời hoặc tuần tự chỉ cộng 1 lần duy nhất trong `xp_events`.
3. `addXp()` chạy song song nhiều `addSet` không bị mất XP.
4. `POST /pose-check/upload` với `Queue::fake()` lưu đúng `$sessionId` UUID, dispatch `ProcessPoseCheckJob($sessionId)`.
5. `ProcessPoseCheckJob::handle()` với mock `PoseWorkerClient` cập nhật `status = 'completed'` và cộng `+75 XP` 1 lần duy nhất ngay cả khi job chạy lại lần 2; thất bại (`failed()`) không cộng XP và set `status = 'failed'`.
6. Kiểm tra cleanup file video khi mô phỏng lỗi DB lúc upload.

#### 13. Rollback plan
- `php artisan migrate:rollback --step=1` để gỡ bảng `xp_events`.
- Revert `GamificationService.php`, `NutritionLogController.php`, `PoseCheckController.php`, `ProcessPoseCheckJob.php`, `PoseCheckSession.php`.

#### 14. Thứ tự triển khai
- **Bước 1 trong Giai đoạn 3** (ưu tiên cao nhất).

---

### [B4] Exercise Multi-Filter Query & Sửa nhánh `FitnessGoal`

#### 1. Vấn đề thực tế
1. `GET /api/v1/exercises` chỉ lọc được **1** `equipment` và **1** `muscle_group` bằng phép `=`, chưa hỗ trợ lọc đa lựa chọn (`(equipment A OR B) AND (muscle A OR B)`), chưa lọc được trong `secondary_muscles`, và `q` chỉ tìm trên cột `name`.
2. `App\Enums\FitnessGoal` chỉ có 3 giá trị (`lose_weight`, `gain_muscle`, `maintain`), trong khi `WorkoutPlanRuleEngine.php` vẫn kiểm tra `'strength'` và `'lose_fat'` (nhánh chết), và `DatabaseSeeder.php` seed `'muscle_gain'` / `'very_active'`. *(Theo quyết định đã chốt: giữ 3 giá trị chuẩn trên Backend, sửa nhánh chết trong Rule Engine/Seeder, không thêm enum thứ 4).*

#### 2. File hiện tại liên quan
- `backend/app/Http/Controllers/Api/V1/ExerciseController.php` (`lines 16-86`)
- `backend/app/Enums/FitnessGoal.php` (`lines 7-12`)
- `backend/app/Services/Ai/WorkoutPlanRuleEngine.php` (`lines 403-406`)
- `backend/database/seeders/DatabaseSeeder.php` (`lines 28-31`)

#### 3. Nguyên nhân đã xác minh
- `ExerciseController.php:21-58`: chuỗi `if ($category) ... elseif ($bodyPart) ... elseif ($muscleGroup)` khiến các filter loại trừ lẫn nhau; không tách dấu `,` hoặc đọc mảng `[]`; không kiểm tra `secondary_muscles`. `lines 66-69` chỉ dùng `LOWER(name) LIKE ?`.
- `WorkoutPlanRuleEngine.php:403,406` viết sai tên case so với `FitnessGoal::cases()`.

#### 4. API hiện tại
- `GET /api/v1/exercises?q=&category=&body_part=&muscle_group=&equipment=&has_ai=&per_page=&page=`

#### 5. API đề xuất
- Mở rộng `GET /api/v1/exercises` hỗ trợ song song tham số đơn cũ và tham số đa giá trị mới:
  - `equipment` (string comma-separated hoặc `equipment[]` array, ví dụ `dumbbell,barbell`).
  - `muscle_groups` hoặc `muscle_group` (string comma-separated hoặc `[]`, ví dụ `chest,triceps`). Áp dụng `(LOWER(equipment) IN (...)) AND (LOWER(muscle_group) IN (...) OR LOWER(target_muscle) IN (...) OR LOWER(body_part) IN (...) OR EXISTS jsonb secondary_muscles match)`.
  - `q`: tách từ khóa hoặc tìm `ILIKE`/`LOWER LIKE` trên `name`, `equipment`, `muscle_group`, `target_muscle`, `CAST(secondary_muscles AS TEXT)` (hỗ trợ đa token ngăn cách bởi khoảng trắng).
- Sửa `WorkoutPlanRuleEngine.php` map đúng `'gain_muscle'` và `'lose_weight'`; sửa `DatabaseSeeder.php` về `'gain_muscle'` và `'active'`.

#### 6. Request / Response
- **Request:** `GET /api/v1/exercises?equipment=dumbbell,barbell&muscle_groups=chest,shoulders&q=press&per_page=50&page=1`
- **Response (`200`):** Giữ nguyên hoàn toàn cấu trúc `{ data: Exercise[], current_page, last_page, per_page, total, meta: { page, per_page, total, last_page } }`.

#### 7. Database schema hiện tại
- Bảng `exercises`: `muscle_group`, `category`, `body_part`, `target_muscle`, `secondary_muscles (json)`, `equipment`, `status`. Không đổi cấu trúc cột.

#### 8. Migration cần thêm hoặc sửa
- **Không bắt buộc migration schema.** (Tùy chọn ở B12: thêm B-tree/GIN index nếu query `exercises` chậm trên dataset lớn; với 1.324 dòng hiện tại query PostgreSQL < 5ms).

#### 9. Tác động tới dữ liệu cũ
- Không thay đổi dữ liệu trong `exercises`. Sửa `DatabaseSeeder.php` chỉ ảnh hưởng tài khoản mẫu khi chạy seed mới.

#### 10. Tác động tới Mobile
- `ExercisePickerModalActivity` và `WorkoutsActivity` Tab 2 có thể chuyển từ lọc toàn bộ 2.000 item ở client sang gọi API phân trang server kèm multi-filter `equipment` + `muscle_groups`.
- Mobile giữ `OnboardingInputValidator.normalizeGoalForApi()` map `gain_strength -> gain_muscle` (hoặc điều chỉnh nhãn UI Onboarding/Profile cho khớp 3 mục tiêu Backend).

#### 11. Cách tương thích ngược
- Nếu client cũ (Web `frontend/src/lib/api.ts:120-154`) gửi 1 giá trị `equipment=barbell` hoặc `muscle_group=chest` hoặc `body_part=legs`, logic tách mảng 1 phần tử cho kết quả tương đương hoặc đầy đủ hơn (với `secondary_muscles` khớp đúng nghĩa hơn) và giữ nguyên JSON response keys.

#### 12. Test cases (`backend/tests/Feature/ExerciseFilterTest.php`)
1. Filter đơn `equipment=barbell` và `category=chest` vẫn hoạt động như cũ.
2. Multi-filter `equipment=barbell,dumbbell&muscle_groups=chest,triceps` trả về bài tập thỏa mãn `(barbell OR dumbbell) AND (chest OR triceps)`.
3. Bài tập có `target_muscle = 'chest'` và `secondary_muscles = ['triceps']` xuất hiện khi lọc `muscle_groups=triceps`.
4. Tìm kiếm `q` khớp theo tên, dụng cụ (`dumbbell`) và nhóm cơ.
5. `WorkoutPlanRuleEngine` tạo lịch khác biệt rõ cho `lose_weight`, `gain_muscle`, `maintain` (không rơi vào nhánh chết).

#### 13. Rollback plan
- Revert `ExerciseController.php`, `WorkoutPlanRuleEngine.php`, `DatabaseSeeder.php`. Không có migration phải rollback.

#### 14. Thứ tự triển khai
- **Bước 2 trong Giai đoạn 3** (ngay sau B5).

---

### [Security & Data Integrity Fixes] Vá lỗi xác thực, transaction và rule validation

1. **`CommunityController::store` (`lines 59-63`):** Kiểm tra `workout_log_id` phải thuộc `user_id = $request->user()->id` và `pose_check_session_id` phải thuộc `user_id = $request->user()->id` (trả `422` hoặc `403` nếu không phải của chính chủ).
2. **`CommunityController::toggleLike` (`lines 88-114`):** Bọc trong `DB::transaction()` + kiểm tra tồn tại an toàn và dùng `GREATEST(likes_count - 1, 0)` để tránh âm hoặc race condition `UniqueConstraintViolationException`.
3. **`IdempotencyMiddleware::handle` (`lines 111-127`):** Bọc `$next($request)` trong `try { ... } catch (\Throwable $e)` để xóa bản ghi `in_progress` trước khi rethrow `ValidationException`/`ModelNotFoundException`/exception khác, tránh khóa key `409` suốt 24h.
4. **`WorkoutRoutineController::update` (`line 74`):** Đổi `'schedule_days' => 'sometimes|required|array'` thành `'schedule_days' => 'sometimes|array'` để cho phép bỏ chọn ngày tập cuối cùng trên Mobile mà không bị `422`.

---

## Phần II — HIGH PRIORITY

### [B1] Body Metrics Circumferences (Phương án A) & Delete API

#### 1. Vấn đề thực tế
- Bảng `body_metrics` chỉ lưu `weight_kg`, `body_fat_pct`, `height_cm`; chưa lưu 5 số đo vòng (`chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`).
- Mobile hiện lưu số đo vòng cục bộ trong `SessionManager` và nút xóa lịch sử chỉ ẩn ở local vì chưa có `DELETE /api/v1/body-metrics/{id}`.

#### 2. File hiện tại liên quan
- `backend/database/migrations/2026_09_20_000006_create_body_metrics_table.php`
- `backend/app/Models/BodyMetric.php`
- `backend/app/Http/Requests/StoreBodyMetricRequest.php`
- `backend/app/Http/Controllers/Api/V1/BodyMetricController.php`
- `backend/routes/api.php` (`lines 108-109`)

#### 3. Nguyên nhân đã xác minh
- Thiết kế ban đầu MVP chỉ phục vụ cân nặng/% mỡ/chiều cao; thiếu migration mở rộng cột và endpoint `destroy()`.

#### 4. API hiện tại
- `GET /api/v1/body-metrics` (`per_page` 1..100)
- `POST /api/v1/body-metrics`: bắt buộc `log_date`, `weight_kg`; tùy chọn `body_fat_pct`, `height_cm`; upsert theo `(user_id, log_date)` và đồng bộ `users.weight_kg`.

#### 5. API đề xuất (Phương án A đã chốt)
- Giữ 1 bảng `body_metrics` với 5 cột decimal nullable mới: `chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`.
- `POST /api/v1/body-metrics`:
  - Chấp nhận thêm `chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm` (`sometimes|nullable|numeric|min:10|max:300`).
  - Xử lý thông minh khi chỉ cập nhật số đo vòng trong ngày: nếu `weight_kg` không truyền lên, tìm `BodyMetric` cùng `(user_id, log_date)` hoặc bản ghi gần nhất / `$user->weight_kg`; nếu có thì kế thừa (tránh ghi đè cân nặng đang có của ngày đó thành null), nếu hoàn toàn chưa có cân nặng nào mới trả `422`.
  - Khi upsert theo `(user_id, log_date)`, chỉ ghi đè các cột thực sự có mặt trong request (tránh làm mất `chest_cm`/`waist_cm` đã nhập trước đó trong ngày khi Web chỉ gửi `{log_date, weight_kg}`!).
- Thêm `DELETE /api/v1/body-metrics/{id}` (`auth:sanctum`, `EnsureUserNotBanned`): chỉ cho phép xóa bản ghi có `user_id === $request->user()->id` (trả `404` nếu không tồn tại hoặc thuộc user khác), cập nhật lại `users.weight_kg` theo bản ghi mới nhất còn lại (nếu có).

#### 6. Request / Response
- **Request `POST /api/v1/body-metrics`:**
```json
{
  "log_date": "2026-11-30",
  "weight_kg": 68.5,
  "body_fat_pct": 16.2,
  "height_cm": 173.0,
  "chest_cm": 96.5,
  "waist_cm": 77.0,
  "arm_cm": 35.5,
  "thigh_cm": 55.0,
  "hip_cm": 94.0
}
```
- **Response `POST` (`201`):** trả `{ "data": { ...BodyMetric với đầy đủ 5 cột *_cm nullable... } }`.
- **Response `DELETE /api/v1/body-metrics/{id}` (`200`):** `{ "data": { "message": "Body metric deleted." } }`.

#### 7. Database schema hiện tại
- `body_metrics`: `id (uuid)`, `user_id (uuid FK)`, `log_date (date)`, `weight_kg (decimal 5,2)`, `body_fat_pct (decimal 4,1 nullable)`, `height_cm (decimal 5,2 nullable)`, `timestamps`, `unique(user_id, log_date)`.

#### 8. Migration cần thêm hoặc sửa
Tạo migration `add_circumferences_to_body_metrics_table.php`:
- Thêm 5 cột `decimal(..., 5, 2)->nullable()->after('height_cm')`: `chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`.
- `down()`: `dropColumn(['chest_cm', 'waist_cm', 'arm_cm', 'thigh_cm', 'hip_cm'])`.

#### 9. Tác động tới dữ liệu cũ
- Không mất dữ liệu; các dòng cũ tự động có giá trị `null` cho 5 cột mới.

#### 10. Tác động tới Mobile
- Bổ sung 5 field nullable vào `BodyMetricDto` & `LogBodyMetricRequest`, cập nhật `BodyMetricsActivity` bỏ lưu số đo vòng local-only và bỏ `hidden_metric_ids`, gọi thật `DELETE /api/v1/body-metrics/{id}`.

#### 11. Cách tương thích ngược
- Web Frontend (`FitnessContext.tsx`) vẫn gọi `GET /body-metrics?per_page=7` và `POST /body-metrics` với `{log_date, weight_kg}` bình thường; đặc biệt rule giữ nguyên các cột cũ khi key không được gửi lên giúp Web log cân nặng không vô tình xóa số đo vòng người dùng vừa nhập trên Mobile trong cùng ngày.

#### 12. Test cases (`backend/tests/Feature/BodyMetricTest.php`)
1. Tạo body metric chỉ có cân nặng (tương thích Web/cũ) thành công `201`, 5 cột vòng là `null`.
2. Cập nhật thêm 5 số đo vòng trong cùng ngày mà không gửi `weight_kg` -> giữ nguyên `weight_kg` cũ.
3. Web gửi lại `{log_date, weight_kg}` trong ngày -> không xóa mất `chest_cm`..`hip_cm` đã lưu.
4. Validation reject số đo vòng ngoài biên `< 10` hoặc `> 300` (`422`).
5. `DELETE /api/v1/body-metrics/{id}` xóa đúng bản ghi của chủ sở hữu (`200`), trả `404` khi user B xóa bản ghi của user A.

#### 13. Rollback plan
- `php artisan migrate:rollback --step=1`; revert `BodyMetric.php`, `StoreBodyMetricRequest.php`, `BodyMetricController.php`, `routes/api.php`.

#### 14. Thứ tự triển khai
- **Bước 3 trong Giai đoạn 3** (sau B5, B4).

---

### [B2] Profile & Workout Statistics (`GET /api/v1/auth/stats`)

#### 1. Vấn đề thực tế
- `GET /api/v1/auth/me` không trả `followers_count`, `following_count`, `posts_count` và thống kê tổng hợp tập luyện.
- Mobile Profile phải tự tải tối đa 100 workout logs và 20 community posts để tự cộng ở client, bị sai lệch số liệu khi người dùng có nhiều log hơn và luôn hiển thị `0` followers/following.

#### 2. File hiện tại liên quan
- `backend/app/Http/Controllers/Api/V1/AuthController.php` (`me()`)
- `backend/routes/api.php` (`lines 45-48`)
- `backend/app/Models/User.php`, `WorkoutLog.php`, `WorkoutLogSet.php`, `CommunityPost.php`, `UserFollow.php`

#### 3. Nguyên nhân đã xác minh
- Thiếu endpoint tổng hợp chuyên biệt bên Backend; bảng `workout_logs` thiếu cột `duration_sec`/`completed_at` (sẽ đồng thời bổ sung ở B8).

#### 4. API hiện tại
- Chỉ có `GET /api/v1/auth/me` (`user + gamification`) và `GET /api/v1/workout-logs?per_page=100`.

#### 5. API đề xuất
Thêm route protected: `GET /api/v1/auth/stats` (middleware `auth:sanctum`, `EnsureUserNotBanned`).
- Query params tùy chọn:
  - `tz`: timezone IANA hợp lệ, mặc định `Asia/Ho_Chi_Minh`.
  - `weeks`: số tuần cho `weekly_breakdown`, integer `1..52`, mặc định `12`.
- **Quy tắc nghiệp vụ bắt buộc (Query SQL tổng hợp trực tiếp trên PostgreSQL):**
  1. **Buổi tập hợp lệ (Completed workout):** `workout_logs.deleted_at IS NULL` VÀ (`workout_logs.completed_at IS NOT NULL` HOẶC tồn tại ít nhất 1 `workout_log_sets` hợp lệ) — đảm bảo tương thích với các log cũ tạo trước khi có cột `completed_at` nhưng loại bỏ log rỗng chưa tập.
  2. **Set hợp lệ:** `reps > 0 OR duration_sec > 0` (loại bỏ set rỗng hoặc chưa hoàn thành; nếu cột `workout_log_sets` bổ sung soft/cancel sau này thì lọc thêm).
  3. **Công thức Volume:** `total_volume_kg = ROUND(COALESCE(SUM(GREATEST(reps, 0) * GREATEST(weight_kg, 0)), 0), 2)`.
  4. **Công thức Duration:** Không bao giờ mặc định `45` phút. Với mỗi buổi tập, ưu tiên `workout_logs.duration_sec` nếu `> 0`, ngược lại lấy `COALESCE(SUM(workout_log_sets.duration_sec), 0)`; tổng phút = `FLOOR(total_sec / 60)` hoặc `ROUND(total_sec / 60)`.
  5. **Weekly breakdown:** Cắt theo tuần ISO (Thứ Hai `00:00` – Chủ Nhật `23:59:59`) tại timezone `$tz`, chỉ trả dữ liệu thực tế cho các tuần trong cửa sổ `weeks` tuần gần nhất (gồm `week_start`, `week_end`, `label`, `workouts_count`, `total_reps`, `total_volume_kg`, `total_duration_min`).
  6. **Social stats:** `followers_count` & `following_count` join `users` với điều kiện `users.deleted_at IS NULL AND users.banned_at IS NULL` (PK tổng hợp trên `user_follows` đã chống trùng); `posts_count` đếm `community_posts` có `deleted_at IS NULL`.

#### 6. Request / Response
- **Request:** `GET /api/v1/auth/stats?tz=Asia/Ho_Chi_Minh&weeks=12`
- **Response (`200`):**
```json
{
  "data": {
    "social_stats": {
      "followers_count": 3,
      "following_count": 5,
      "posts_count": 2
    },
    "workout_stats": {
      "total_workouts": 14,
      "total_reps": 1240,
      "total_volume_kg": 18500.0,
      "total_duration_min": 620
    },
    "weekly_breakdown": [
      {
        "week_start": "2026-11-23",
        "week_end": "2026-11-29",
        "workouts_count": 3,
        "total_reps": 240,
        "total_volume_kg": 3600.0,
        "total_duration_min": 135
      }
    ]
  }
}
```

#### 7. Database schema hiện tại
- Dùng `workout_logs`, `workout_log_sets`, `user_follows`, `community_posts`, `users` (kết hợp `duration_sec`, `completed_at` bổ sung ở B8).

#### 8. Migration cần thêm hoặc sửa
- Không cần migration riêng ngoài phần cột `duration_sec`/`completed_at` của B8 (vì đã xử lý fallback tương thích ngược ở tầng query).

#### 9. Tác động tới dữ liệu cũ
- Log tập cũ (`completed_at IS NULL` nhưng đã có sets) vẫn được tính vào thống kê tổng hợp.

#### 10. Tác động tới Mobile
- `ApiService` thêm `getAuthStats()`, `UserProfileActivity` và `BadgesAchievementsActivity` đọc số liệu thật từ `/auth/stats` thay cho vòng lặp 12 tuần và truncation 50/100 logs.

#### 11. Cách tương thích ngược
- `GET /api/v1/auth/me` giữ nguyên payload nhẹ, không làm chậm mỗi lần mở app hoặc phá type Web. Endpoint mới `/auth/stats` chỉ là phần mở rộng thuần túy.

#### 12. Test cases (`backend/tests/Feature/AuthStatsTest.php`)
1. User mới chưa có dữ liệu trả về toàn bộ `0` và `weekly_breakdown` hợp lệ (không có số 45 phút giả).
2. Chỉ đếm `workout_logs` đã hoàn thành hoặc có sets; không đếm log đã `softDelete`.
3. Không đếm follower/following từ tài khoản đã bị ban hoặc soft-delete; không đếm bài viết đã xóa.
4. Kiểm tra ranh giới tuần theo timezone `Asia/Ho_Chi_Minh` (buổi tập 01:00 sáng Thứ Hai giờ VN thuộc tuần mới, không rơi về Chủ Nhật UTC).
5. Kiểm tra công thức `total_volume_kg = SUM(reps * weight_kg)`.

#### 13. Rollback plan
- Xóa route `GET /auth/stats` và controller method tương ứng.

#### 14. Thứ tự triển khai
- **Bước 4 trong Giai đoạn 3** (có thể triển khai song song/ngay trước khi B8 hoàn thiện để sẵn endpoint, rồi B8 điền `duration_sec` + `completed_at`).

---

## Phần III — DESIGN FIRST

### [B7] AI Schedule Atomic Transaction (`POST /api/v1/routines/apply-ai-schedule`)

#### 1. Vấn đề thực tế
- Mobile `AiWorkoutPlannerActivity` tạo/sửa/xóa từng ngày tập bằng nhiều HTTP request rời rạc. Nếu request thứ 3 gặp lỗi mạng/422/500, lịch cũ đã bị xóa vĩnh viễn và lịch mới chỉ lưu một phần, không thể rollback.
- `AiOrchestrationService::attachSavedRoutine()` khi `auto_save=true` cũng thực hiện deactivate lịch cũ + tạo lịch mới ngoài `DB::transaction()`.

#### 2. File hiện tại liên quan
- `backend/app/Http/Controllers/Api/V1/WorkoutRoutineController.php`
- `backend/app/Services/Ai/AiOrchestrationService.php` (`lines 437-477`)
- `backend/routes/api.php` (`lines 86-90`)

#### 3. Nguyên nhân đã xác minh
- Chưa có endpoint batch ghi toàn bộ lịch tuần trong một PostgreSQL `DB::transaction()`.

#### 4. API hiện tại
- `POST /api/v1/routines`, `PUT /api/v1/routines/{id}`, `DELETE /api/v1/routines/{id}` (từng item riêng lẻ).

#### 5. API đề xuất
- Thêm endpoint mới: `POST /api/v1/routines/apply-ai-schedule` (middleware: `auth:sanctum`, `EnsureUserNotBanned`, `IdempotencyMiddleware`).
- Quy trình xử lý bắt buộc:
  1. Validate **toàn bộ** payload trước khi chạm DB (`routines`: required array min:1 max:7, từng item validate `title`, `target_split`, `schedule_days.*` thuộc `monday..sunday`, không trùng ngày giữa các routine mới trong cùng batch khi cùng ngày kích hoạt).
  2. Mở `DB::transaction()`:
     - Khóa `lockForUpdate()` các `workout_routines` đang active của `$request->user()->id`.
     - Nếu `conflict_strategy === 'overwrite'`: lọc bỏ các ngày trùng khỏi routine cũ; nếu routine cũ không còn ngày nào thì soft-delete (`delete()`), ngược lại cập nhật `schedule_days` mới. Nếu `conflict_strategy === 'reject'` mà phát hiện trùng ngày -> ném lỗi `409 SCHEDULE_CONFLICT` kèm danh sách ngày trùng (rollback toàn phần, không sửa gì).
     - Tạo toàn bộ các `WorkoutRoutine` mới từ danh sách đã validate.
  3. Trả về danh sách routine vừa tạo, danh sách routine đã cập nhật ngày, và IDs routine đã xóa.
- Đồng thời bọc `AiOrchestrationService::attachSavedRoutine()` trong `DB::transaction()`.

#### 6. Request / Response
- **Request:**
```json
{
  "conflict_strategy": "overwrite",
  "routines": [
    {
      "title": "AI - Thứ 2: Push (Ngực & Vai)",
      "description": "Kế hoạch AI",
      "target_split": "push_pull_legs",
      "schedule_days": ["monday"],
      "routine_data": {
        "is_rest_day": false,
        "exercises": [
          { "exerciseId": "uuid", "name": "Barbell Bench Press", "sets": [{ "setNumber": 1, "weightKg": null, "reps": 10 }] }
        ]
      },
      "is_active": true
    }
  ]
}
```
- **Response (`201`):**
```json
{
  "data": {
    "created": [ ...WorkoutRoutine[] ],
    "updated": [ ...WorkoutRoutine[] ],
    "deleted_ids": [ "uuid-1" ]
  }
}
```

#### 7. Database schema hiện tại
- Sử dụng bảng `workout_routines` hiện có (`schedule_days` jsonb, `routine_data` jsonb, `softDeletes`).

#### 8. Migration cần thêm hoặc sửa
- **Không cần migration.**

#### 9. Tác động tới dữ liệu cũ
- An toàn; chỉ soft-delete routine cũ bị trùng hết ngày khi người dùng chọn `conflict_strategy = "overwrite"`.

#### 10. Tác động tới Mobile
- Sau khi triển khai B7, `AiWorkoutPlannerActivity.executeApplySchedule()` chuyển sang gọi 1 request duy nhất `applyAiSchedule` với 1 `Idempotency-Key` cố định cho thao tác đó (loại bỏ hoàn toàn vòng lặp xóa/tạo từng cái).

#### 11. Cách tương thích ngược
- Giữ nguyên toàn bộ endpoint `/api/v1/routines` CRUD cũ cho Web và `CreateRoutineActivity`.

#### 12. Test cases (`backend/tests/Feature/ApplyAiScheduleTest.php`)
1. Payload hợp lệ tạo đủ N routines (1 ngày/routine) thành công `201`.
2. Payload lỗi ở routine thứ 3 (VD: sai tên thứ hoặc vượt độ dài title) trả `422` và **0 routine cũ bị sửa/xóa, 0 routine mới được tạo**.
3. Mô phỏng exception DB giữa chừng -> rollback toàn bộ (lịch cũ còn nguyên vẹn 100%).
4. `conflict_strategy = "reject"` trả `409` khi trùng ngày; `"overwrite"` tách ngày hoặc soft-delete routine trùng của chính user, không đụng routine của user khác.
5. Gửi lặp với cùng `Idempotency-Key` replay đúng response `201`, không nhân bản routine.

#### 13. Rollback plan
- Xóa route `POST /routines/apply-ai-schedule` và method controller; rollback `DB::transaction` nếu cần.

#### 14. Thứ tự triển khai
- **Bước 5b trong Giai đoạn 3** (cùng nhóm với B8).

---

### [B8] Mô hình Routine, Schedule và Workout Log Completion

#### 1. Vấn đề thực tế
- Hệ thống hiện tại biểu diễn **Routine + Schedule** trong `workout_routines` (`title`, `routine_data`, `schedule_days`), cấu trúc này đã đủ biểu diễn lịch tuần (kể cả `is_rest_day`) nếu sửa `schedule_days: []` trên `PUT`.
- Tuy nhiên bảng `workout_logs` đang thiếu `routine_id`, `duration_sec`, `completed_at`, và `POST /workout-logs/{id}/complete` chỉ là hàm đọc no-op -> không thể phân biệt buổi tập đang dở vs đã hoàn thành và làm biểu đồ Thời lượng Profile luôn bằng `0`.

#### 2. File hiện tại liên quan
- `backend/database/migrations/2026_09_20_000003_create_workout_logs_table.php`
- `backend/database/migrations/2026_11_04_000002_create_workout_routines_table.php`
- `backend/app/Models/WorkoutLog.php`
- `backend/app/Http/Requests/StoreWorkoutLogRequest.php`
- `backend/app/Http/Controllers/Api/V1/WorkoutLogController.php` (`lines 91-107`)

#### 3. Nguyên nhân đã xác minh
- Schema MVP `workout_logs` chỉ có `(id, user_id, log_date, notes, idempotency_key)` nên thiếu liên kết về `workout_routines` và metadata hoàn thành buổi tập.

#### 4. API hiện tại
- `POST /api/v1/workout-logs`: nhận `log_date`, `notes`.
- `POST /api/v1/workout-logs/{id}/complete`: không nhận body, không ghi DB, chỉ trả `{ data: { log, gamification, message } }`.

#### 5. API đề xuất (Theo phương án đã chốt)
- **Giữ nguyên** bảng `workout_routines` (không tách bảng `schedules` thừa).
- Mở rộng `workout_logs` thêm 3 cột nullable: `routine_id`, `duration_sec`, `completed_at`.
- `POST /api/v1/workout-logs`: nhận thêm tùy chọn `routine_id` (kiểm tra tồn tại và thuộc `$request->user()->id`).
- `POST /api/v1/workout-logs/{id}/complete`: nhận tùy chọn `duration_sec` (`integer|min:0|max:86400`), `routine_id`, `notes`; lưu `duration_sec`, `completed_at = $log->completed_at ?? now()`, trả về đúng cấu trúc `{ data: { log, gamification, message } }` như cũ.

#### 6. Request / Response
- **Request `POST /api/v1/workout-logs/{id}/complete`:**
```json
{
  "routine_id": "uuid-optional",
  "duration_sec": 2400,
  "notes": "Hoàn thành tốt"
}
```
- **Response (`200`):**
```json
{
  "data": {
    "log": {
      "id": "uuid",
      "routine_id": "uuid-optional",
      "log_date": "2026-11-30",
      "duration_sec": 2400,
      "completed_at": "2026-11-30T10:30:00Z",
      "sets": [...]
    },
    "gamification": { ... },
    "message": "Workout completed!"
  }
}
```

#### 7. Database schema hiện tại
- `workout_logs`: `id (uuid)`, `user_id (uuid FK)`, `log_date (date)`, `notes (text nullable)`, `idempotency_key (uuid nullable)`, `timestamps`, `softDeletes`.

#### 8. Migration cần thêm hoặc sửa
Tạo migration `add_completion_fields_to_workout_logs_table.php`:
- `routine_id`: `foreignUuid('routine_id')->nullable()->after('user_id')->constrained('workout_routines')->nullOnDelete()`
- `duration_sec`: `unsignedInteger('duration_sec')->nullable()->after('notes')`
- `completed_at`: `timestamp('completed_at')->nullable()->after('duration_sec')`
- Index: `index(['user_id', 'completed_at'])` phục vụ query thống kê B2.
- `down()`: drop index, dropForeign `['routine_id']`, dropColumn `['routine_id', 'duration_sec', 'completed_at']`.

#### 9. Tác động tới dữ liệu cũ
- Các dòng `workout_logs` cũ giữ `routine_id = null`, `duration_sec = null`, `completed_at = null` và không bị mất dữ liệu.

#### 10. Tác động tới Mobile
- `ActiveWorkoutActivity` & `WorkoutSummaryModalActivity` gửi `duration_sec` thực tế của đồng hồ bấm giờ và `routine_id` (nếu tập theo routine) lên `/workout-logs/{id}/complete`, đồng thời sửa DTO hứng đúng `{ data: { log, gamification, message } }`.

#### 11. Cách tương thích ngược
- **Tương thích 100% với Web Frontend** (`FitnessContext.tsx` gọi `complete` với body rỗng): khi không truyền `duration_sec`, Backend giữ `null` hoặc suy từ `sets.duration_sec`, vẫn set `completed_at` và trả về đúng cấu trúc `{ data: { log, gamification } }`.

#### 12. Test cases (`backend/tests/Feature/WorkoutLogCompletionTest.php`)
1. `POST /workout-logs/{id}/complete` với body rỗng (luồng Web cũ) hoạt động `200`, ghi `completed_at`.
2. Gửi kèm `duration_sec = 1800` và `routine_id` hợp lệ của chính user -> lưu chính xác và phản ánh vào `GET /auth/stats`.
3. Gửi `routine_id` thuộc user khác bị từ chối `422`.
4. User B gọi `complete` trên `workout_log` của User A bị trả `404`.

#### 13. Rollback plan
- `php artisan migrate:rollback --step=1`; revert `WorkoutLog.php`, `StoreWorkoutLogRequest.php`, `WorkoutLogController.php`.

#### 14. Thứ tự triển khai
- **Bước 5a trong Giai đoạn 3** (trước hoặc cùng với B7, phối hợp với B2).

---

### [B9] Idempotency Hardening & XP Ledger (Chống trùng lặp + Thiết kế ví tương lai)

#### 1. Vấn đề thực tế
1. `IdempotencyMiddleware` không có `try/catch` giải phóng bản ghi `in_progress` khi Controller throw Exception -> kẹt khóa `409` suốt 24h.
2. Re-use `Idempotency-Key` đã `completed` trên endpoint/payload khác sẽ replay nhầm response cũ.
3. Gửi `Idempotency-Key` mới liên tục vào `POST /workout-logs` hoặc gọi `realtimeResult` liên tục có thể farm XP nếu không có ledger `xp_events`.

#### 2. File hiện tại liên quan
- `backend/app/Http/Middleware/IdempotencyMiddleware.php`
- `backend/app/Models/IdempotencyRecord.php`
- `backend/app/Services/GamificationService.php`
- `backend/database/migrations/2026_09_20_000012_create_idempotency_records_table.php`

#### 3. Nguyên nhân đã xác minh
- `IdempotencyMiddleware.php:111` gọi `$next($request)` trần; chưa lưu fingerprint request; chưa có bảng `xp_events`.

#### 4. API hiện tại
- 7 route mutating bắt buộc header UUID `Idempotency-Key`.

#### 5. API đề xuất
- **XP Ledger (`xp_events` đã gộp thiết kế tại B5):** Dùng `UNIQUE(user_id, event_key)` cho mọi nguồn cộng XP (`quest:nutrition:{date}`, `quest:pose_check:{date}`, `quest:workout:{date}`, `workout_log:{id}`, `workout_set:{id}`), tính và khóa `users.xp` trong transaction. Chặn giới hạn hợp lý chống tạo hàng loạt log rỗng trong ngày (ví dụ tối đa nhận XP `workout_log` khởi tạo khi log có ít nhất 1 set hoặc giới hạn theo ngày).
- **Hardening `IdempotencyMiddleware`:**
  - Bọc `$next($request)` trong `try/catch (\Throwable $e)` để dọn lock `in_progress` rồi ném tiếp exception.
  - Tính `request_hash = hash('sha256', $request->method().'|'.$request->path().'|'.json_encode($request->all()))`: nếu replay đúng `Idempotency-Key` nhưng khác endpoint/payload -> trả `422 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD` (chỉ áp dụng khi cột `request_hash` không null).
- **Thiết kế tương lai cho FITCOIN (chưa triển khai):** Nếu bổ sung FITCOIN sau này, tạo bảng `wallet_transactions (id, user_id, delta, balance_after, reason, reference_type, reference_id, event_key UNIQUE)` và `users.fitcoin_balance` luôn cập nhật qua transaction + `lockForUpdate()`, **không** sửa trực tiếp số dư không có sổ cái.

#### 6–11. Chi tiết kỹ thuật & tương thích
- **Migration tùy chọn thêm vào `idempotency_records`:** thêm `request_hash string(64) nullable`; nếu null (bản ghi cũ) bỏ qua so sánh hash -> **tương thích ngược 100%** với mọi client và bản ghi đang chờ hết hạn 24h.
- **Không** tự ý thêm `IdempotencyMiddleware` vào các route Web hiện không gửi header (`POST /body-metrics`, `POST /pose-check/realtime/result`, `POST /avatar/equip`).
- **Tác động Mobile:** Mobile sửa logic giữ nguyên 1 `Idempotency-Key` suốt các lần retry của cùng một thao tác tạo/lưu thay vì tạo UUID mới mỗi lần nhấn Retry.

#### 12. Test cases (`backend/tests/Feature/IdempotencyMiddlewareTest.php`)
1. Replay cùng `Idempotency-Key` + cùng payload trả response cache `201` mà không chạy Controller lần 2.
2. Controller throw `ValidationException` (`422`) giải phóng lock `in_progress` để client gửi lại cùng key sau khi sửa input thành công.
3. Gửi cùng `Idempotency-Key` tới endpoint/payload khác trả `422`.

#### 13. Rollback plan
- `php artisan migrate:rollback --step=1` (nếu thêm `request_hash`); revert `IdempotencyMiddleware.php`.

#### 14. Thứ tự triển khai
- Phần `xp_events` làm ngay ở **Bước 1 (B5)**; phần hardening `IdempotencyMiddleware` làm ở **Bước 6 trong Giai đoạn 3**.

---

## Phần IV — DEFER (Chưa triển khai ở giai đoạn này)

### [B3] Community Media Upload (Thiết kế tương lai — DEFER)
- **Trạng thái:** Tạm hoãn theo quy định Phần 4 & Phần 5. Mobile giữ Community chỉ đăng văn bản + đính kèm Workout Log/Pose Session thật (không hiển thị nút upload ảnh/video giả).
- **Đặc tả thiết kế tương lai khi được yêu cầu:**
  - Endpoint upload riêng: `POST /api/v1/community/uploads` (`auth:sanctum`, `throttle:10,1`, multipart `image`, `mimes:jpg,jpeg,png,webp`, `max:5120` 5MB, chuẩn hóa kích thước/lưu vào disk riêng kèm serve route kiểm soát tên UUID).
  - Migration bổ sung `media_url string(500) nullable` vào `community_posts`.
  - Xóa media: chỉ tác giả bài viết hoặc admin khi xóa bài / thay ảnh; dọn file vật lý hoặc đánh dấu qua cleanup job.

### Shop / Ví FITCOIN (DEFER)
- `AvatarItemSeeder.php` hiện có `0` item đặt `unlock_type = 'FITCOIN'`. Không tạo shop/tiền ảo hay mở khóa lụi khi chưa có yêu cầu sản phẩm và sổ cái giao dịch (B9).

---

## Phần V — OPTIONAL (Không bắt buộc triển khai ngay)

### [B6] Nutrition Dataset & Avatar Unlock Audit
- **Dữ liệu Nutrition (theo quyết định đã chốt — OPTIONAL / Hoãn thêm 3 món):**
  - Đã kiểm chứng `nutrition_dataset.json` có 4.422 mục (`3.897 DISH`, `525 RAW`): đã có `Phở Bò Tái Bò Viên` (`dish_1806`), 6 món `Ức gà` (`DISH`), 14 loại `Cải` (`RAW`).
  - Nếu sau này cần bổ sung 3 mục lẻ (`Phở tái` DISH, `Ức gà` RAW, `Rau cải` RAW), bắt buộc đối chiếu trực tiếp **Bảng Thành phần Thực phẩm Việt Nam (Viện Dinh dưỡng Quốc gia)** và **USDA FoodData Central** (ví dụ `Chicken, broiler or fryers, breast, skinless, boneless, raw` FDC ID 171077) và điền đủ `serving_size`, `serving_weight_g`, `calories`, `protein`, `carbs`, `fat`, `source`.
  - **Lỗi thực tế cần sửa trước ở `FoodController.php:138-150`:** Khi bảng `foods` chưa seed và rơi vào JSON fallback, chuẩn hóa bộ lọc tìm kiếm tách từng token tiếng Việt (như nhánh PostgreSQL) và sắp xếp theo tên.
- **Avatar Unlock:** Giữ nguyên kiểm tra `DEFAULT` / `LEVEL` / `STREAK` / `user_inventories` trên server; không mở khóa chui item `FITCOIN`.

### [B10–B12] Cải tiến bổ sung (Thiết kế tham khảo — OPTIONAL)
- **B10 (Avatar Inventory Contract):** Khi `POST /avatar/equip` hoàn công, cân nhắc bổ sung gender compatibility validation nếu sản phẩm yêu cầu khóa giới tính item (hiện Mobile xử lý đổi đồ theo giới tính trên UI draft). Guard `AvatarController::createDefaultConfig` tránh lỗi FK nếu `AvatarItemSeeder` chưa chạy.
- **B11 (API Error Standard):** Chuẩn hóa `AvatarController::equip` (`lines 99-102, 138, 152`) trả về `{ "error": { "code": "...", "message": "...", "details": ... } }` khớp với `bootstrap/app.php` và Web `api.ts`.
- **B12 (Pagination & Query Performance):** Bổ sung phân trang cho `GET /api/v1/community/posts/{id}/comments` (hiện trả toàn bộ `->get()`), chuẩn hóa `per_page` mặc định giữa Mobile và Backend, xem xét index GIN trên `exercises.secondary_muscles` (ép sang `jsonb`) nếu mở rộng thư viện bài tập.
