# FitTrack AI — Post-Refactor Validation Report (Giai đoạn 0)

**Ngày kiểm tra:** 2026-11-30  
**Phạm vi:** Kiểm tra độc lập trên source code hiện tại (`mobile/`, `backend/`, `frontend/`, `pose-worker/`, `docs/`).  
**Chế độ thực thi:** Read-only audit — **0 file source code Mobile, Backend, Frontend hoặc migration bị chỉnh sửa** trong Giai đoạn 0.

---

## 1. Trạng thái Git & Môi trường kiểm thử thực tế

### 1.1. Trạng thái Git (`git branch --show-current`, `git status -s`)
- **Branch hiện tại:** `main`.
- **Thay đổi chưa commit từ đợt Mobile Refactor P0–P11:**
  - `mobile/`: **59 file chỉnh sửa** (`build.gradle.kts`, `AndroidManifest.xml`, `character3d.html`, `ApiService.kt`, `AppDomainModels.kt`, `FoodRepository.kt`, `SessionManager.kt`, `SignUpFragment.kt`, 12 `Onboarding*Activity.kt`, các hub/modal Activities & layout XML) và **18 file tạo mới** (7 helper/validator Kotlin, 7 layout/drawable/anim XML, 5 unit test JVM).
  - `docs/`: Đã có `docs/MOBILE_REFACTOR_AUDIT.md` và `docs/MOBILE_REFACTOR_FINAL_REPORT.md` (untracked).
  - `backend/`: `git status -s backend/` **trống hoàn toàn** (0 file Backend bị chỉnh sửa).

### 1.2. Hiện trạng môi trường & Test Suite
- **Mobile (`mobile/app/src/test/`):** Có **8 file unit test JVM** (`29` phương thức `@Test`: `OnboardingInputValidatorTest` 7, `ExerciseFilterHelperTest` 3, `AvatarOutfitBridgeTest` 2, `NutritionCalculatorTest` 2, `GamificationProgressTest` 2, `NetworkSerializationTest` 9, `UiDataFormattingTest` 3, `AdminModelsSerializationTest` 1). Kết quả ghi nhận ở lần chạy cuối của đợt P0–P11 là `29/29 PASSED` (không chạy lại build/test trong Giai đoạn 0 chỉ đọc). Chưa có instrumentation UI test (`androidTest`).
- **Backend (`backend/tests/`):** Thư mục `backend/tests/` **chưa tồn tại** (0 test PHPUnit/Pest dù `backend/phpunit.xml` và `backend/composer.json` đã khai báo PHPUnit 11 với bộ test `Unit` và `Feature`).
- **Runtime trên máy host:** Không có `php` và `composer` trên `PATH`; `docker` CLI có cài đặt (`DockerDesktop`), nhưng `docker ps` trả về 0 container đang chạy nên chưa thể thực thi integration test API/DB/Queue/Pose Worker trực tiếp ở Giai đoạn 0.

---

## 2. Những phần P0–P11 đã xác minh hoạt động trong code (Static Verification)

Đối chiếu trực tiếp code thực tế với `docs/MOBILE_REFACTOR_FINAL_REPORT.md`:

| # | Module | Trạng thái xác minh trong code | Chi tiết đã kiểm chứng |
|---|---|---|---|
| 1 | **Auth & Onboarding** | **Xác minh phần lõi** | `SignUpFragment.kt:74,84` kiểm tra email `Patterns.EMAIL_ADDRESS` và mật khẩu `>= 8` ký tự (khớp Backend `min:8`). `OnboardingInputValidator.kt:13-26,52-55,107-119` có đủ 12 tháng tiếng Việt, tính năm nhuận qua `YearMonth.lengthOfMonth()`, giữ 1 chữ số thập phân (`61.8 kg`) qua chuỗi `user_weight_exact` / `ob_weight_exact` (`SessionManager.kt`). `OnboardingWeightActivity.kt:61-87` dùng Material `Slider` thang phần mười (`200..2000`, `stepSize="1"`) đồng bộ hai chiều với `EditText`. `OnboardingLoadingActivity.kt:42-125` thay thế số cứng `99%` bằng tiến trình `10% -> 55% -> 100%` kèm Retry/Skip. *(Khác với báo cáo cũ: `MAX_WEIGHT_KG = 300.0` khớp Backend, và slider chiều cao `activity_onboarding_height.xml:169-172` dùng `80..250` cm step `1`.)* |
| 2 | **Exercise DB & Multi-Filter** | **Xác minh phần lõi** | `ExerciseFilterHelper.kt:12-51,141-179` chuẩn hóa 19 nhóm dụng cụ + 16 nhóm cơ, đọc cả cơ chính và `secondary_muscles`, áp dụng logic OR trong nhóm / AND giữa nhóm và tìm đa từ khóa. `ExercisePickerModalActivity.kt:93-108,145-203` có dialog chọn nhiều, nút xóa tìm kiếm/đặt lại bộ lọc, khởi tạo 1 hiệp `RoutineSetLocal(1, null, null)`. |
| 3 | **Workout Builder** | **Xác minh một phần** | `CreateRoutineActivity.kt:214-220,599` có 7 chip ngày `T2..CN`, nút bật/tắt `"Ngày nghỉ phục hồi"` (`is_rest_day`), đổi thứ tự lên/xuống, xóa bài, hẹn giờ nghỉ, nút ghi chú icon, manifest `adjustResize` (`AndroidManifest.xml:53`). *(Xem bug #3 về `extractRoutineExercises()` khi tải/sửa lại).* |
| 4 | **Weekly Schedule** | **Xác minh một phần** | `WorkoutsActivity.kt` đọc lịch từ `GET /api/v1/routines` (không còn `fallbackExercises` và thẻ Push/Pull giả trong logic Kotlin), gắn `"Hôm nay"` động theo `Calendar.DAY_OF_WEEK` (`lines 689-728`), chọn nhiều để xóa qua `DELETE /routines/{id}` (`lines 650-685`). *(Xem bug #5 & #19).* |
| 5 | **Workout Detail & Active Workout** | **Xác minh một phần** | `RoutineDetailActivity.kt` render động `llDynamicExercises`, có empty state `tvRoutineEmpty`, `btnAiPoseCheck`, menu 3 chấm (`dialog_routine_actions.xml`) đổi tên qua `PUT /routines/{id}`. `ActiveWorkoutActivity.kt:155-160` đã bỏ 5 bài Push Day mẫu. *(Xem bug #4 về null sets, `EXERCISE_ID` và `completeWorkoutLog`).* |
| 6 | **AI Workout Planner** | **Không đạt luồng lưu** | Giao diện từng ngày/nghỉ, tải `/exercises?per_page=2000`, gắn nhãn `[Chưa khớp thư viện]` (`lines 688-696`), hộp thoại cảnh báo trùng ngày (`showConflictConfirmDialog`) đã có. **Tuy nhiên luồng lưu bị lỗi HTTP 422 nghiêm trọng** do `dayKeyToIso()` (`lines 751-760`) gửi `"1".."7"` thay vì `"monday".."sunday"` (xem bug #1). |
| 7 | **Avatar Modular** | **Xác minh phần lớn** | `AvatarOutfitBridge.kt` chuẩn hóa `gender` và 7 slot + `hides_hair`; `WardrobeModalActivity.kt` có nút đổi `Nam`/`Nữ`, xem trước 3D không spam Toast, hoàn tác khi hủy, lưu qua `POST /avatar/equip`; `character3d.html` dựng hình học 3D theo `item_code` và xử lý `hides_hair`. *(Xem bug #11 về memory leak material và unequip 4 slot chính).* |
| 8 | **Nutrition & Food Combo** | **Xác minh một phần** | `NutritionCalculator.kt` tính BMR/TDEE + `scaleMacros`; `LogMealModalActivity.kt` nhận `MEAL_TYPE` và chỉ `finish()` sau 2xx `POST /nutrition-logs`; `BodyMetricsActivity.kt` hiển thị 4 thanh macro, 4 bữa với empty state + `"+ Thêm món"`, xóa nhiều qua `DELETE /nutrition-logs/{id}`, Combo Builder có tab `Có sẵn`/`Tự nhập`, lọc `DISH`/`RAW`, `Slider` `10..20`. *(Xem bug #2 về chip category & #22 về pagination/fallback).* |
| 9 | **Body Metrics** | **Xác minh hiện trạng local** | Xóa số đo tĩnh `98/78/36/56 cm`, thay bằng empty state + `dialog_circumference_input.xml` và chú thích `(lưu cục bộ)` (`BodyMetricsActivity.kt:299`). *(Xem bug #23 về toast & KPI refresh).* |
| 10 | **Community & Profile** | **Xác minh một phần** | `GamificationProgressHelper.kt:19-43` khớp công thức `GamificationService.php:25-53`; `CommunityActivity.kt` dùng thanh composer gọn + `BottomSheetDialog`, bỏ picker media giả, có xóa bài chính chủ (`DELETE /community/posts/{id}`), follow gợi ý. `EditProfileActivity.kt:244,266-274` chuẩn hóa `goal` qua `normalizeGoalForApi` và chỉ lưu khi 2xx. *(Xem bug #24).* |
| 11 | **Global UX & Quests** | **Xác minh một phần** | Đã gắn `SwipeRefreshLayout` (cam) cho 5 màn hình chính. `DailyQuestsModalActivity.kt:69-77` phân biệt màu xanh (hoàn thành) vs xám trung tính (chưa hoàn thành). *(Xem bug #13, #14, #15).* |

### Sai lệch phát hiện giữa tài liệu audit/report cũ và code thực tế
1. `docs/MOBILE_REFACTOR_FINAL_REPORT.md:20-21` ghi giới hạn cân nặng `250.0 kg` và thanh kéo chiều cao phần mười, nhưng thực tế `OnboardingInputValidator.kt:33` dùng `MAX_WEIGHT_KG = 300.0` và `activity_onboarding_height.xml:169-172` kéo theo bước nguyên `1 cm` (`80..250`).
2. `docs/MOBILE_REFACTOR_AUDIT.md` (B5) nhận định `PoseCheckController::upload` gán `'id' => $sessionId` trong `create()` bị `$fillable` chặn; thực tế `PoseCheckController.php:85-96` khởi tạo `new PoseCheckSession([...])` rồi gán trực tiếp `$session->id = $sessionId; $session->save();` nên vượt qua `$fillable` và hoạt động với `HasUuids` (dù vẫn thiếu test tự động, dọn file khi DB lỗi, và chưa thưởng XP).
3. `AvatarItemSeeder.php` không tạo item nào có `unlock_type = 'FITCOIN'` (trong 66 item: `26 DEFAULT`, `38 LEVEL`, `2 STREAK`, `0 FITCOIN`; 40 item chỉ có giá trị tham khảo `fitcoin_price > 0`).

---

## 3. Những phần chỉ có Unit Test nhưng chưa có Integration / UI Test

### Đã có Unit Test JVM (chỉ kiểm tra logic thuần, chưa test qua HTTP/UI)
- `OnboardingInputValidatorTest.kt` (7 tests)
- `ExerciseFilterHelperTest.kt` (3 tests)
- `AvatarOutfitBridgeTest.kt` (2 tests)
- `NutritionCalculatorTest.kt` (2 tests)
- `GamificationProgressTest.kt` (2 tests)
- `NetworkSerializationTest.kt` (9 tests), `UiDataFormattingTest.kt` (3 tests), `AdminModelsSerializationTest.kt` (1 test)

### Các luồng trọng yếu hiện có 0 Unit Test và 0 Integration/UI Test (nguyên nhân khiến bug P0/P1 lọt qua)
1. `AppDomainModels.kt` — `extractRoutineExercises()` (serialization/deserialization camelCase vs snake_case, nullable sets, `note`).
2. `AiWorkoutPlannerActivity.kt` — chuyển đổi ngày `dayKeyToIso()`, phát hiện trùng lịch, hủy/lỗi giữa chừng khi áp dụng lịch.
3. `WorkoutSummaryModalActivity.kt` & `ApiService.completeWorkoutLog()` — map JSON `{ data: { log, gamification, message } }`.
4. `FoodRepository.kt` & `LogMealModalActivity.kt` — bộ lọc `category` đối chiếu `nutrition_dataset.json`, phân trang 4.422 món, xử lý lỗi mạng.
5. `SessionManager.clearSession()` & các màn hình hydrate lại dữ liệu user sau khi đăng nhập lại / đổi tài khoản.
6. `SwipeTabNavigationHelper.kt`, `BottomNavHelper.kt` (back stack trên sub-activity), `character3d.html` (WebView disposal & unequip).
7. Toàn bộ Laravel Backend API, Validation, Authorization, IdempotencyMiddleware, `GamificationService`, `ProcessPoseCheckJob` (**0 PHPUnit/Pest tests**).

---

## 4. Những lỗi thực tế phát hiện được

### 4.1. P0 — Nghiêm trọng (Mất dữ liệu / Hỏng luồng chính)
1. **[Mobile + Backend] AI Workout Planner luôn lỗi HTTP 422 và làm mất lịch cũ (`AiWorkoutPlannerActivity.kt:445-454,501,751-760`):**
   - `dayKeyToIso()` và `normalizeDayToIso()` chuyển `"T2".."CN"` thành `"1".."7"` và gửi lên `PUT/POST /api/v1/routines`.
   - `WorkoutRoutineController.php:33,75` bắt buộc `schedule_days.*` thuộc `monday..sunday`.
   - Hậu quả: Bước 1 trong `executeApplySchedule()` xóa thành công các routine trùng ngày trước (`DELETE /routines/{id}`), sau đó `PUT/POST` thất bại `422` -> người dùng mất sạch lịch tập cũ và không lưu được lịch mới. Kèm thêm rủi ro lưu dở dang nếu áp dụng nhiều ngày không có transaction (B7) và thiếu cờ chống double-tap `isApplying` sau dialog xác nhận (`line 388`).
2. **[Mobile] Lọc Category ở `LogMealModalActivity` luôn trả về 0 món (`LogMealModalActivity.kt:142-148`):**
   - Client gửi `category = "PROTEIN" | "CARB" | "VEGGIE" | "WHEY"` lên `GET /api/v1/foods`.
   - `FoodController.php:35-37` lọc chính xác `WHERE category = ?` trên 23 danh mục tiếng Việt (`"Thịt"`, `"Cơm"`, `"Rau củ"`, ...). Vì server trả `200 OK` với `data: []`, nhánh fallback JSON không chạy và giao diện luôn trống.
3. **[Mobile] `extractRoutineExercises()` tự điền `reps = 10`, `weightKg = 0f` và xóa mất `note` (`AppDomainModels.kt:369-437`):**
   - `parseRoutineExerciseObject()` gán mặc định `?: 0f` cho `weightKg` và `?: 10` cho `reps`, làm hỏng dữ liệu trống (`null`) ngay khi tải lịch từ server (`WorkoutsActivity:509-513` ghi đè cache, `CreateRoutineActivity:155,470` tự điền `10`). Đồng thời không parse field `note` và chỉ đọc camelCase `setNumber`/`weightKg` trong khi `AiWorkoutPlannerActivity.kt:469-473` lưu snake_case `set_number`/`weight_kg`.
4. **[Mobile] `ActiveWorkoutActivity` ép `null` thành `0`, mất `EXERCISE_ID`, và `completeWorkoutLog` luôn báo `+0 XP`:**
   - `ActiveWorkoutActivity.kt:31-37,108,112` dùng `ActiveWorkoutSet` non-null (`s.weightKg ?: 0f`, `s.reps ?: 0`), mở bài đơn lẻ vẫn hardcode 3 set (`0f/12`, `0f/10`, `0f/8`, `lines 145-147`).
   - `ExerciseDetailBottomSheet.kt:120-127` mở `ActiveWorkoutActivity` mà không truyền `EXERCISE_ID`, làm `WorkoutSummaryModalActivity.kt:119` bỏ qua toàn bộ set khi gửi lên server.
   - `WorkoutSummaryModalActivity.kt:120-147` nuốt lỗi `addWorkoutSet` và hứng `ApiService.completeWorkoutLog()` vào `WorkoutLogDto` (thiếu wrapper `{ log, gamification }`) nên `totalXpEarned` luôn bằng `0` (`"+0 XP"`).
5. **[Mobile + Backend] Bỏ chọn ngày cuối cùng của Routine bị lỗi HTTP 422 (`WorkoutsActivity.kt:931-953,1078-1092`, `RoutineDetailActivity.kt:395`):**
   - Mobile gửi `schedule_days: []` khi gỡ ngày tập cuối cùng, nhưng `WorkoutRoutineController.php:74` quy định `'schedule_days' => 'sometimes|required|array'` khiến Laravel từ chối mảng rỗng với `422`.
6. **[Backend] Daily Quest XP (`+50` / `+75 XP`) chưa bao giờ được thưởng & `addXp()` chưa nguyên tử (`GamificationService.php:58-81,163-212`, `NutritionLogController::store`, `PoseCheckController::realtimeResult`, `ProcessPoseCheckJob`):**
   - Không có logic cộng XP khi hoàn thành quest Dinh dưỡng (`+50`) hoặc Pose Check (`+75`). `addXp()` đọc-tính-ghi không khóa dòng DB nên dễ mất XP khi nhiều request `addSet` chạy song song.
7. **[Backend] Lỗ hổng phân quyền sở hữu IDOR ở `CommunityController::store` (`CommunityController.php:59-63`):**
   - Chỉ kiểm tra `exists:workout_logs,id` và `exists:pose_check_sessions,id` mà không kiểm tra `user_id === $request->user()->id`, cho phép đính kèm dữ liệu tập của người khác vào bài đăng.

### 4.2. P1 — Mức độ cao (Sai lệch đồng bộ, rò rỉ dữ liệu, hỏng UX chính)
8. **[Mobile] Không đọc `errorBody()` khi API trả 4xx/5xx (`SignUpFragment.kt:147`, `LoginFragment.kt:180`, `VerifyEmailFragment.kt:143,185`, `CreateRoutineActivity.kt:625`):** đọc `response.body()?.error?.message` vốn luôn `null` ở Retrofit khi non-2xx.
9. **[Mobile] Rò rỉ session khi đổi tài khoản & thiếu đồng bộ khi đăng nhập lại:**
   - `SessionManager.clearSession()` (`lines 558-587`) không xóa `user_weight_exact`, `user_height_exact`, `user_goal`, `user_gender`, `user_birth_date`, `saved_combos_json`, `hidden_metric_ids`, `routine_exercises_*`, `ob_*`.
   - `LoginFragment` & `DashboardActivity` không nạp lại `weightKg`, `heightCm`, `gender`, `birthDate`, `goal` từ `/auth/me`; `UserProfileActivity` bỏ sót `gender`, `birthDate`; `EditProfileActivity` quên cập nhật `session.userGender`; `BodyMetricsActivity.kt:469` tính macro theo `session.obGender` thay vì `session.userGender`.
10. **[Mobile] Cắt chuỗi dụng cụ làm hỏng key & sai mục tiêu AI onboarding:** `OnboardingEquipmentActivity.kt:35-40,83-86` + `OnboardingInputValidator.kt:193-197` cắt chuỗi `take(50)` ở giữa tên token (`"...squat_rack,flat_ben"`). `OnboardingLoadingActivity.kt:103-112` gửi cứng `fitnessGoal = "hypertrophy"` ngay cả khi mục tiêu là `lose_weight`, và bỏ qua kiểm tra HTTP error của `generateExercisePlan`.
11. **[Mobile] Avatar 3D `character3d.html` rò rỉ material & lỗi unequip (`lines 265-271,488,604,663,692`):** `clearGroup()` dispose geometry nhưng bỏ sót `THREE.MeshStandardMaterial` tạo mới mỗi lần bấm item; unequip `HAIR`/`TOP`/`BOTTOM`/`SHOES` (`spec === null`) vẫn tự fallback sang item mặc định thay vì tháo khỏi nhân vật.
12. **[Mobile] Lệch key Intent `INITIAL_TAB` vs `DEFAULT_TAB` (`DashboardActivity.kt:465-467` vs `BodyMetricsActivity.kt:102-103`):** Bấm thẻ biểu đồ cân nặng ở Dashboard luôn mở nhầm sang tab Dinh dưỡng.
13. **[Mobile] Lỗi cử chỉ vuốt tab & nút Back sai ngữ cảnh:** `SwipeTabNavigationHelper.kt:72-86` đặt `setOnTouchListener` trên `SwipeRefreshLayout` nên bị con cuộn dọc chặn mất sự kiện; `BottomNavHelper.kt:123-135` cướp nút Back ở `EditProfileActivity` và `BadgesAchievementsActivity` để nhảy về Dashboard thay vì quay lại `UserProfileActivity`.
14. **[Mobile] Chưa xử lý `401` hết hạn token & hỏng retry `Idempotency-Key`:** `ApiClient.kt:54-74` không xử lý `401 Unauthorized`; các caller tự sinh `UUID.randomUUID()` mới mỗi lần retry (`LogMealModalActivity.kt:349-354` có thể log trùng món trước điểm lỗi).
15. **[Mobile] Gọi API thừa 2 lần lúc mở màn hình và mỗi lần `onResume()` với `FLAG_ACTIVITY_REORDER_TO_FRONT`:** Toàn bộ 5 hub (`DashboardActivity`, `WorkoutsActivity`, `BodyMetricsActivity`, `CommunityActivity`, `UserProfileActivity`) đều gọi network loader ở cả `onCreate()` lẫn `onResume()` không điều kiện.
16. **[Backend] `IdempotencyMiddleware` khóa vĩnh viễn 24h nếu Controller throw exception (`IdempotencyMiddleware.php:111-127`):** Thiếu `try/catch` giải phóng bản ghi `in_progress` khi phát sinh exception. `CommunityController::toggleLike` (`88-114`) thiếu transaction nên có nguy cơ race condition / underflow `likes_count` trên PostgreSQL.
17. **[Backend] Nhánh logic chết ở `WorkoutPlanRuleEngine` & `DatabaseSeeder`:** `WorkoutPlanRuleEngine.php:403,406` kiểm tra `'strength'`/`'lose_fat'` (không tồn tại trong `FitnessGoal`); `DatabaseSeeder.php:28` seed `goal = 'muscle_gain'` và `activity_level = 'very_active'` trái với `UpdateProfileRequest`.

### 4.3. P2 — Mức độ trung bình (Giới hạn dữ liệu, UI fallback, đồng bộ chưa hoàn chỉnh)
18. **[Mobile] Thư viện bài tập Tab 2 giới hạn 120 view tĩnh & bài tập tùy chỉnh biến mất sau refresh (`WorkoutsActivity.kt:326,1009-1015`):** Không dùng `RecyclerView`/pagination; bài tập tùy chỉnh có `status = 'under_review'` nên không xuất hiện lại trên `GET /exercises` (`status = 'active'`). `ExerciseFilterHelper.kt:103-104` khớp nhầm `"lưng dưới"` vào `"Back"` trước `"Lower Back"`.
19. **[Mobile] Lịch tuần & XML còn sót hiển thị sai:** `WorkoutsActivity.kt:729-737` không kiểm tra `is_rest_day` nên ngày nghỉ hiện `"1 buổi"` màu cam; `CreateRoutineActivity.kt:443` ẩn `0 kg` khi re-render; `activity_workouts.xml:269,282` và `activity_user_profile.xml:587` (`"12 tuần"`) còn text mẫu tĩnh.
20. **[Mobile] `RoutineDetailActivity` tải toàn bộ `/routines` + `/exercises?per_page=2000` ở mọi `onCreate`/`onResume` và che lỗi thành Empty State (`lines 107-111,129-135`):** `ExerciseDetailBottomSheet.kt:25` giữ object trong bộ nhớ nên trắng thông tin khi recreate.
21. **[Mobile] Dashboard hardcode `targetCals = 2200` (`line 140`) và luôn hiển thị `routines.first()` (`line 301`) thay vì lọc theo thứ hôm nay.**
22. **[Mobile + Backend] Cắt ngắn dữ liệu Nutrition & Body Metrics:**
    - `FoodRepository.kt:27-28,59-75` chỉ tải 200/4.422 món khi miss cache, tìm kiếm không phân trang quá page 1, nuốt mọi HTTP/mạng error để âm thầm dùng JSON cục bộ. `FoodController.php:138-150` ở nhánh JSON fallback cũng không tách từ khóa như nhánh DB.
    - `ApiService.kt:136-137,151-152,161` bỏ qua `per_page` ở `getNutritionLogs`, `getBodyMetrics`, `getCommunityPosts` -> bị Laravel cắt ở 20 dòng.
    - `BodyMetricsActivity.kt:955-960` tạo coroutine debounce tìm kiếm không hủy job cũ; `line 1166` thiếu lựa chọn `"snack"` khi log combo.
23. **[Mobile] Body Metrics local vs server & suy giảm dữ liệu:** Toast lưu số đo vòng (`BodyMetricsActivity.kt:354`) chưa ghi rõ chỉ lưu trên máy; ẩn bản ghi mới nhất không cập nhật lại KPI cards (`lines 419-423`); lọc trùng theo thứ tự ngược để bản ghi cũ đè bản ghi mới (`lines 135-140`); `LogMetricsModalActivity.kt:51,75-76` ép `height.toInt()` và ghi `SessionManager` trước khi gọi API thành công.
24. **[Mobile + Backend] Profile & Community:**
    - Biểu đồ Thời lượng Profile luôn `0` vì `workout_logs` thiếu cột `duration_sec` và `WorkoutSummaryModalActivity` không gửi thời lượng buổi tập.
    - `Followers` / `Following` luôn `0`; `userPosts` chỉ lọc 20 bài mới nhất toàn hệ thống; tổng buổi tập bị cắt ở `100` (`BadgesAchievementsActivity` cắt ở `50`); `activity_user_profile.xml:587` còn nhãn `"12 tuần"`; Pull-to-refresh Profile bỏ qua `fetchFreshProfile()` và tắt xoay cứng sau `700ms`.
    - `CommunityActivity` thiếu màn Error/Retry feed, `toggleLike` không rollback khi lỗi, `btnAttachWorkout` đọc `getUserRoutinesList()` không được đồng bộ, popup comment dùng `LinearLayout` không cuộn và nuốt lỗi; `DailyQuestsModalActivity` để trống card khi đang tải hoặc lỗi mạng.

---

## 5. Tổng hợp đối chiếu API (Mobile ↔ Laravel `/api/v1` ↔ Web Frontend)

### 5.1. Ma trận 11 nhóm API theo Mục 2.3
| Nhóm API | Endpoint & Method | Auth / Idempotency | Phân trang | Khớp Mobile DTO & Validation |
|---|---|---|---|---|
| **Auth & User Profile** | `POST /auth/register`, `login`, `verify-email`, `resend-verification`, `forgot-password`, `verify-reset-code`, `reset-password`, `logout`, `change-password`; `GET /auth/me`, `PUT /auth/profile` | Public auth có `throttle:6,1`; `logout`/`change-password`/`me`/`profile` dùng `auth:sanctum` | Không | `/auth/me` trả flat user + `gamification`, thiếu `social_stats`/`workout_stats` (B2). Mobile `errorBody` chưa parse. |
| **Exercises** | `GET /exercises`, `GET /exercises/{id}`, `POST /exercises`, `POST /exercises/{id}/report` | `GET` public; `POST` `auth:sanctum` | `GET`: `per_page` (1–2000) | Mobile khai báo `@Query("search")` (sai, BE dùng `q`). BE thiếu lọc đa giá trị `equipment`/`muscle_groups` và `secondary_muscles` (B4). |
| **Routines** | `GET/POST /routines`, `GET/PUT/DELETE /routines/{id}` | `auth:sanctum`; `POST` có `IdempotencyMiddleware` | Không | Mobile AI Planner gửi `["1".."7"]` sai với `in:monday..sunday`; `PUT` chặn `schedule_days: []` (422); thiếu endpoint transaction (B7). |
| **Workout Logs & Sets** | `GET/POST /workout-logs`, `GET/DELETE /workout-logs/{id}`, `POST /workout-logs/{id}/sets`, `POST /workout-logs/{id}/complete` | `auth:sanctum`; `POST log` & `POST sets` có `Idempotency` | `GET`: `per_page` (≤100) | `completeWorkoutLog` trên Mobile sai DTO (`WorkoutLogDto` vs `{log, gamification, message}`). Bảng `workout_logs` thiếu `duration_sec`, `routine_id`, `completed_at` (B8). |
| **Foods & Nutrition Logs** | `GET /foods`, `GET /foods/{id}`, `GET/POST /nutrition-logs`, `DELETE /nutrition-logs/{id}` | `foods` public; `nutrition-logs` `auth:sanctum` + `Idempotency` (POST) | `foods` ≤500; `logs` ≤100 | `LogMealModalActivity` gửi sai `category` tiếng Anh; `ApiService.getNutritionLogs` thiếu `per_page`; `store` chưa thưởng XP (B5). |
| **Body Metrics** | `GET /body-metrics`, `POST /body-metrics` | `auth:sanctum` | `GET`: `per_page` (≤100) | Thiếu 5 cột số đo vòng và `DELETE /body-metrics/{id}` (B1). Ràng buộc `UNIQUE(user_id, log_date)` upsert đè trong ngày. `ApiService` thiếu `per_page`. |
| **Community** | `GET/POST /community/posts`, `POST .../like`, `GET/POST .../comments`, `DELETE /community/posts/{id}`, `GET .../suggested-athletes`, `POST .../users/{id}/follow` | `auth:sanctum`; `POST posts` có `Idempotency` | `posts` ≤50; `comments` không phân trang | Mobile gửi `media_url` (BE bỏ qua, thiếu B3); BE thiếu kiểm tra ownership `workout_log_id`/`pose_check_session_id`; `toggleLike` thiếu transaction. |
| **Avatar** | `GET /avatar`, `POST /avatar/equip` | `auth:sanctum` | Không | Mobile `equipAvatarItem` khai báo `ApiResponse<AvatarData>` nhưng BE chỉ trả `{gender, equipped}` (thiếu `inventory`, `catalog` -> nguy cơ NPE runtime). `POST /avatar/equip` trả format lỗi 422/403 khác chuẩn `{error:{code,message}}`. |
| **AI Workout Plans** | `POST /api/v1/ai/exercise-plan` | `auth:sanctum` + `Idempotency` + `throttle:30,1` | Không | Mobile `GenerateAiPlanRequest` gửi thừa `fitness_goal`/`split`, BE đọc `goal`/`split_type`. `WorkoutPlanRuleEngine.php` có nhánh chết `'strength'`/`'lose_fat'`. |
| **Pose Check** | `POST /pose-check/realtime/result`, `POST /pose-check/upload`, `GET /pose-check/sessions`, `GET /pose-check/sessions/{id}` | `auth:sanctum`; `upload` có `Idempotency` | `sessions`: `per_page` | Chưa thưởng Quest XP ở cả realtime & upload job (B5). Lệch docblock `/sessions` vs `/upload`; cần test `ProcessPoseCheckJob` end-to-end. |
| **Gamification & Daily Quests** | Nhúng trong `GET /auth/me`, `POST /workout-logs`, `POST /workout-logs/{id}/sets`, `POST /workout-logs/{id}/complete` | `auth:sanctum` | Không | `quest_nutrition` (+50 XP) và `quest_pose_check` (+75 XP) chỉ hiển thị, không có code cộng XP và không có ledger chống trùng (B5 + B9). |

### 5.2. Ràng buộc tương thích ngược với Web Frontend (`frontend/`)
Kiểm tra `frontend/src/types/fittrack.types.ts`, `frontend/src/lib/api.ts`, `auth.ts`, `FitnessContext.tsx`, `useAvatarStore.ts` cho thấy thay đổi Backend (B1–B9) bắt buộc phải:
1. Giữ nguyên format lỗi `{ error: { code, message, details? } }` (`bootstrap/app.php`).
2. **Không** gắn thêm `IdempotencyMiddleware` bắt buộc header `Idempotency-Key` vào các route Web đang gọi không kèm header (`POST /body-metrics`, `POST /pose-check/realtime/result`, `POST /avatar/equip`, `POST /community/posts/{id}/comments`).
3. Giữ nguyên cấu trúc top-level `current_page`, `last_page`, `per_page`, `total` và `meta` trên `GET /exercises` và `GET /foods`.
4. Giữ nguyên cấu trúc phẳng `{ data: { ...user, gamification } }` trên `GET /auth/me` và `{ data: { log, gamification, message } }` trên `POST /workout-logs/{id}/complete`.
5. Hỗ trợ tham số cũ (`equipment`, `muscle_group`) song song với tham số đa giá trị mới ở `GET /exercises`.

---

## 6. Những phần chưa thể kiểm chứng do thiếu môi trường hoặc dữ liệu

1. **Chạy thực tế Laravel API + PostgreSQL 16 + Queue Worker + Python Pose Worker:** Docker containers hiện tắt, máy host không có PHP/Composer, và chưa có test Laravel nên luồng thực thi runtime (`ProcessPoseCheckJob`, query PostgreSQL thực tế trên 1.324 bài tập và 4.422 món ăn, LLM OpenAI live) chưa thể kiểm chứng bằng thực nghiệm ở Giai đoạn 0.
2. **Chạy thực tế trên Android Emulator / Thiết bị vật lý:** Hiệu năng rendering WebView Three.js (`character3d.html`), CameraX + WebSocket Pose Worker, vuốt ngang trên các màn hình có `NestedScrollView`/`RecyclerView`, và hành vi bàn phím `adjustResize` chưa được kiểm thử trên thiết bị.
3. **Dữ liệu production trên `myfittrack.io.vn`:** Không truy cập hoặc kiểm tra dữ liệu thực trên server production.

---

## 7. Danh sách công việc ưu tiên tiếp theo

1. **Cổng phê duyệt Backend (Ngay sau Giai đoạn 0):** Người dùng rà soát và phê duyệt `docs/BACKEND_IMPLEMENTATION_PLAN.md` cùng các phương án thiết kế đã thống nhất.
2. **Giai đoạn 1 — Ổn định Mobile trong phạm vi API hiện tại (Ưu tiên P0/P1 Mobile):**
   - Sửa `dayKeyToIso` (`"monday".."sunday"`), chặn double-tap AI Planner, sửa `extractRoutineExercises` (giữ `null`, `note`, snake_case/camelCase), sửa `ActiveWorkoutActivity`/`ExerciseDetailBottomSheet`/`WorkoutSummaryModalActivity`, sửa mapping category Nutrition, sửa `INITIAL_TAB` vs `DEFAULT_TAB`, `errorBody()`, `SessionManager.clearSession()` + hydration khi relogin, `character3d.html` material disposal + unequip, `BottomNavHelper` Back stack + `SwipeTabNavigationHelper` touch intercept, tiết giảm gọi lại API trong `onResume()` khi `FLAG_ACTIVITY_REORDER_TO_FRONT`, thêm xử lý `401` + `per_page`, và bổ sung JVM unit test cho toàn bộ các điểm trên.
3. **Giai đoạn 3 — Triển khai Backend sau khi được phê duyệt theo thứ tự nghiêm ngặt:**
   - `B5` (XP Ledger `xp_events` + Daily Quest XP + Pose Job test & fix) -> `B4` (Exercise multi-filters + sửa nhánh chết `WorkoutPlanRuleEngine`/`DatabaseSeeder`) -> `B1` (`body_metrics` 5 cột nullable + `DELETE /body-metrics/{id}`) -> `B2` (`GET /api/v1/auth/stats`) -> `B8` (`workout_logs` `routine_id`/`duration_sec`/`completed_at`) + `B7` (`POST /routines/apply-ai-schedule` transaction & cho phép `schedule_days: []` ở `PUT`) -> `B9` (`IdempotencyMiddleware` try/catch & security `CommunityController`), kèm bộ PHPUnit Unit + Feature tests trong `backend/tests/`. *(Hoãn `B3`, shop `FITCOIN`, và giữ `B6` Nutrition dataset ở trạng thái OPTIONAL).*
4. **Giai đoạn 4 — Tích hợp Mobile–Backend & Kiểm thử toàn diện:** Cập nhật DTO/API Mobile cho các endpoint mới (`B1`, `B2`, `B4`, `B7`, `B8`), kiểm thử đủ happy path + error/retry/4xx/5xx/offline/401, chạy build/test cả Android & Laravel, và xuất `docs/POST_REFACTOR_FINAL_REPORT.md`.
