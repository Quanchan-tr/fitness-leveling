# FitTrack AI Mobile — Báo cáo Hoàn thiện Refactor (P0–P11)

## 1. Tổng quan & Kiến trúc được giữ nguyên

Toàn bộ đợt refactor P0–P11 tuân thủ nghiêm ngặt ràng buộc công nghệ và Backend Approval Gate:

- **Công nghệ giữ nguyên:** Android Native, Kotlin 2.1.0, JDK 17, Android SDK 35, XML Layout + ViewBinding, Material Design 3, Jetpack Navigation (Auth), Multi-Activity (Dashboard & 5 hub screens), Retrofit `/api/v1`. Không chuyển sang Jetpack Compose/Flutter/React Native.
- **Backend Approval Gate:** **0 file** trong `backend/` (Laravel 11, migrations, PostgreSQL schema, API contract, seeders) bị chỉnh sửa (`git status -s backend/` trống hoàn toàn). Các điểm phụ thuộc Backend được tổng hợp tại Mục 5 (`B1–B6`) để chờ phê duyệt.
- **Quy tắc dữ liệu thật:** Đã xóa các dữ liệu mẫu Push/Pull, bài tập fallback, số đo vòng `98/78/36/56 cm`, bữa ăn mẫu, combo preset giả, `99%` loading giả và các fallback `45` phút / `12` tuần rỗng.

---

## 2. Tổng hợp thay đổi theo từng giai đoạn (P0–P11)

### P0 — Full Project Audit
- Rà soát 13 màn hình chính, 18 nhóm endpoint Laravel `/api/v1`, PostgreSQL migrations, danh sách hardcode (phân loại A/B/C/D) và tài nguyên 3D Avatar.
- Báo cáo chi tiết lưu tại `docs/MOBILE_REFACTOR_AUDIT.md`.

### P1 — Registration & Input Controls
- `OnboardingInputValidator.kt`: 12 tháng đầy đủ theo tiếng Việt (`Tháng 1`..`Tháng 12`), tính số ngày hợp lệ kể cả năm nhuận, chuẩn hóa/kiểm tra cân nặng (`20.0–250.0 kg`) và chiều cao (`80.0–250.0 cm`) chính xác 1 chữ số thập phân (ví dụ `61.8 kg` không bị làm tròn).
- `OnboardingWeightActivity.kt`, `OnboardingHeightActivity.kt`: Material `Slider` dùng thang số nguyên phần mười (tránh crash float `stepSize`) đồng bộ hai chiều với `EditText`, hỗ trợ kéo chạm và nhập trực tiếp từ bàn phím.
- `OnboardingBirthdayActivity.kt`: hiển thị tên tháng đầy đủ, không cắt chữ và giữ đúng ràng buộc ngày tối đa theo tháng/năm.
- `OnboardingStyleHelper.kt` & `bg_card_selected_orange.xml` / `bg_segment_selected_orange.xml`: chuẩn hóa trạng thái chọn nền cam `#FF5722` + chữ trắng độ tương phản rõ trên các màn hình Onboarding.
- `SignUpFragment.kt`: kiểm tra định dạng email bằng `Patterns.EMAIL_ADDRESS` và độ dài mật khẩu tối thiểu 8 ký tự.
- `SessionManager.kt`: bổ sung lưu chuỗi số thập phân chính xác (`userWeightKg`, `userHeightCm`, `obWeightKg`, `obHeightCm`).

### P2 & P3 — Exercise Database, Multi-Filter & Weekly Schedule
- `ExerciseFilterHelper.kt`: chuẩn hóa bộ lọc 19 nhóm dụng cụ + 16 nhóm cơ, phân biệt cơ chính và cơ phụ (`secondary_muscles`), áp dụng logic **OR trong cùng nhóm / AND giữa hai nhóm** và tìm kiếm nhiều từ khóa.
- `ExercisePickerModalActivity.kt` + `activity_modal_exercise_picker.xml`: hộp thoại chọn nhiều dụng cụ & nhóm cơ, nút xóa tìm kiếm, nút đặt lại bộ lọc, trạng thái chọn nổi bật cam/trắng; mỗi bài tập thêm vào trả về mặc định 1 hiệp với trọng lượng/reps rỗng (`null`).
- `WorkoutsActivity.kt` + `activity_workouts.xml` + `dialog_day_schedule.xml`:
  - Loại bỏ `fallbackExercises`, loại bỏ thẻ Push/Pull/Hôm nay hardcode.
  - Hiển thị lịch tuần thật từ `GET /api/v1/routines`, gắn nhãn `"Hôm nay"` động theo ngày hiện tại, hộp thoại chi tiết theo ngày (`dialog_day_schedule.xml`) và trạng thái rỗng khi chưa có lịch.
  - Hỗ trợ nhấn giữ chọn nhiều buổi tập để xóa qua `DELETE /api/v1/routines/{id}`.
  - Bổ sung tạo bài tập tùy chỉnh thật qua `POST /api/v1/exercises`.

### P4 — Workout Builder (`CreateRoutineActivity`)
- Cập nhật tiêu đề gọn `"Tạo lịch tập"`, bộ chọn 7 ngày (`T2..CN`), nút bật/tắt `"Ngày nghỉ phục hồi"` (`is_rest_day` trong `routine_data`), nút Ghi chú dạng icon bo tròn.
- Mỗi bài tập khởi tạo với 1 hiệp trống (`weightKg: Float? = null`, `reps: Int? = null`), hỗ trợ di chuyển lên/xuống, xóa bài tập, cài thời gian nghỉ.
- Kích hoạt `windowSoftInputMode="adjustResize"` trong `AndroidManifest.xml`, loại bỏ lưu hardcode Thứ 2/4/6 và từ `"giáo án"`.

### P5 — Exercise Detail, Routine Detail & Active Workout Player
- `activity_routine_detail.xml` & `RoutineDetailActivity.kt` + `dialog_routine_actions.xml`:
  - Thay nút text cam `"< Luyện tập"` bằng icon `<` (`ic_back`).
  - Xóa 5 thẻ bài tập Push Day hardcode (`card_exercise_1..5`), hiển thị container động `ll_dynamic_exercises`, bổ sung Empty State (`tv_routine_empty`) và nút `btn_ai_pose_check` mở `AiPoseCoachActivity`.
  - Menu 3 chấm mở dialog bo tròn rõ phân cấp: `"Đổi tên lịch tập"` (`PUT /api/v1/routines/{id}`), `"Chỉnh sửa bài tập & ngày tập"`, `"Chia sẻ lịch tập"`, `"Đóng"`.
  - Khi bấm vào bài tập, đối chiếu DTO thật từ `/exercises` để mở `ExerciseDetailBottomSheet`.
- `ActiveWorkoutActivity.kt`: xóa 5 bài tập Push Day fallback, đọc danh sách bài tập thật từ `SessionManager.getRoutineExercises` hoặc `extractRoutineExercises(routineData)` và xử lý an toàn `weightKg`/`reps` nullable.

### P6 — AI Workout Planner
- `activity_ai_workout_planner.xml`: đổi nội dung sang `"Tạo lịch tập với AI ngay"` / `"Lịch tập AI đề xuất"`, bỏ chữ `"giáo án"` và xóa summary hardcode.
- `AiWorkoutPlannerActivity.kt`:
  - Tải thư viện thật `/api/v1/exercises?per_page=2000` để ánh xạ từng bài tập AI sang `ExerciseDto.id` thật; bài chưa khớp được gắn nhãn `[Chưa khớp thư viện]` thay vì gán ID giả.
  - Hiển thị từng ngày thành thẻ bo tròn riêng với nhãn cam/trắng cho ngày tập và xám cho ngày nghỉ.
  - Khi bấm áp dụng: gọi `GET /api/v1/routines` phát hiện trùng ngày, hiện `AlertDialog` xác nhận ghi đè; cập nhật/xóa lịch trùng (`PUT`/`DELETE /routines/{id}`), rồi tạo **1 routine độc lập cho mỗi ngày tập** qua `POST /api/v1/routines` và đồng bộ lại `SessionManager`.

### P7 — Modular 3D Avatar & Wardrobe
- `AvatarOutfitBridge.kt`: cầu nối chuẩn hóa dữ liệu từ `AvatarData` (`gender`, 7 slot `HEADWEAR`, `HAIR`, `TOP`, `BOTTOM`, `SHOES`, `ACCESSORIES`, `SPECIAL`, `colors`, `hides_hair`) sang JS `window.applyModularOutfit(...)`, đồng thời kiểm tra điều kiện mở khóa (`inventory`, `DEFAULT`, `LEVEL`, `STREAK`).
- `mobile/app/src/main/assets/character3d.html`: nâng cấp Three.js voxel character với bộ dựng hình học 3D riêng theo `item_code` khớp `AvatarItemSeeder.php` (đủ các biến thể mũ/nón, 10 kiểu tóc nam/nữ, 13 áo/áo khoác/giáp, 10 quần/váy/quần đùi, 10 giày/ủng/giày thể thao, 9 phụ kiện gắn đầu/cổ/lưng/eo/cổ tay, 6 hiệu ứng cánh/hào quang), hỗ trợ thân hình nam/nữ và `hides_hair`.
- `WardrobeModalActivity.kt`, `activity_modal_wardrobe.xml`, `DashboardActivity.kt`, `CharacterViewerActivity.kt`: thêm nút chuyển giới tính `Nam`/`Nữ` (`btn_toggle_gender`), cập nhật xem trước 3D ngay lập tức không spam Toast, hoàn tác khi Đóng/Hủy, lưu và đồng bộ qua `POST /api/v1/avatar/equip` và `GET /api/v1/avatar`.

### P8 & P9 — Nutrition, Food Combo Builder & Body Metrics
- `NutritionCalculator.kt`: tính BMR/TDEE theo công thức Mifflin-St Jeor và mục tiêu (`lose_weight`/`gain_muscle`/`maintain`), suy ra mục tiêu Calories, Protein, Carbs, Fat và quy đổi khẩu phần `scaleMacros`.
- `FoodRepository.kt`: gọi trực tiếp API `GET /api/v1/foods?q=...&item_type=...` để tìm kiếm trên toàn bộ danh mục món ăn (`DISH`) và nguyên liệu (`RAW`); chỉ dùng `assets/nutrition_dataset.json` khi mất mạng.
- `LogMealModalActivity.kt`: nhận extra `MEAL_TYPE` theo từng bữa, chặn luồng báo thành công giả khi chưa đăng nhập, chỉ `finish()` sau khi `POST /api/v1/nutrition-logs` trả về 2xx.
- `dialog_create_combo.xml`: thiết kế lại màn `"Tạo combo món ăn mới"` với hai tab `"Có sẵn"` / `"Tự nhập"`, tìm kiếm món ăn & nguyên liệu thật, chọn nhiều món màu cam nổi bật, `Material Slider` thang phần mười (`10..20` -> `1.0x..2.0x`), bảng macro trực tiếp (`Món/Nguyên liệu | Kcal | P | C | F`).
- `activity_body_metrics.xml` & `BodyMetricsActivity.kt`:
  - Nutrition: bỏ chữ `"Hôm nay"`, bỏ toàn bộ bữa ăn và 3 combo mẫu hardcode; hiển thị đủ 4 thanh tiến độ (Calories, Protein, Carbs, Fat với đã nạp / mục tiêu / đơn vị / %), 4 bữa ăn với Empty State + `"+ Thêm món"`, nhấn giữ chọn nhiều món để xóa qua `DELETE /api/v1/nutrition-logs/{id}`, lưu mẫu combo cục bộ trong `SessionManager` và ghi nhận bữa ăn thật qua `POST /api/v1/nutrition-logs`.
  - Body Metrics: sắp xếp theo thời gian và loại trùng theo ngày cho dữ liệu `GET /api/v1/body-metrics`; xóa số đo vòng `98/78/36/56 cm` và dòng lịch sử mẫu, thay bằng Empty State + hộp thoại nhập số đo vòng (`dialog_circumference_input.xml`, lưu cục bộ theo Proposal B1).

### P10 — Community, Profile & Gamification Sync
- `GamificationProgressHelper.kt`: thống nhất công thức Backend (`level = floor(sqrt(xp / 100)) + 1`, ngưỡng mức dưới `(level - 1)^2 * 100`, ngưỡng kế tiếp `level^2 * 100`) trên `DashboardActivity`, `UserProfileActivity` và `BadgesAchievementsActivity`.
- `CommunityActivity.kt`, `activity_community.xml`, `sheet_community_post_composer.xml`, `item_community_post.xml`:
  - Xóa subtitle `"Chia sẻ lịch tập & Kết nối gymer"`.
  - Thu gọn khung đăng bài thành thanh ngang gọn (`card_create_post` -> mở `BottomSheetDialog`), loại bỏ nút chọn ảnh/video cục bộ giả lập, giữ đính kèm buổi tập và bữa ăn thật qua `POST /api/v1/community/posts`.
  - Thêm nút xóa bài cho chính tác giả (`DELETE /api/v1/community/posts/{id}`).
- `UserProfileActivity.kt`, `activity_user_profile.xml`, `EditProfileActivity.kt`:
  - Xóa subtitle, bio mẫu, `card_static_log_1..3` và `user_post_item_1..4`.
  - Tổng hợp biểu đồ theo tuần thực tế từ `GET /api/v1/workout-logs` (không điền giả 12 tuần rỗng và không gán mặc định `45` phút).
  - Chuẩn hóa mục tiêu qua `OnboardingInputValidator.normalizeGoalForApi` và chỉ lưu/đóng `EditProfileActivity` khi `PUT /api/v1/auth/profile` thành công 2xx.

### P11 — Global UX, Swipe Navigation & Polish
- Thêm `androidx.swiperefreshlayout:swiperefreshlayout:1.1.0` vào `mobile/app/build.gradle.kts` và bọc `SwipeRefreshLayout` (spinner màu cam) cho 5 màn hình chính (`Dashboard`, `Workouts`, `BodyMetrics`, `Community`, `UserProfile`).
- Tạo `SwipeTabNavigationHelper.kt` và 4 hiệu ứng chuyển trang trượt ngang mượt không bounce (`slide_in_left.xml`, `slide_out_right.xml`, `slide_in_right.xml`, `slide_out_left.xml`), có bộ lọc chống xung đột cử chỉ cho `WebView`, `HorizontalScrollView`, `RecyclerView` cuộn ngang, `Slider` và `SeekBar`.
- `OnboardingLoadingActivity.kt` & `activity_onboarding_loading.xml`: thay số cứng `99%` bằng tiến trình thật `0% -> 10% -> 55% -> 100%` gắn với các bước gọi API, kèm nút `"Thử lại"` / `"Vào trang chủ"` khi lỗi mạng.
- `DailyQuestsModalActivity.kt`: phân biệt màu nền và huy hiệu XP trung tính cho nhiệm vụ chưa hoàn thành so với trạng thái hoàn thành.

---

## 3. Danh sách file đã tạo và chỉnh sửa (từ `git status -s`)

### File tạo mới
- Tài liệu: `docs/MOBILE_REFACTOR_AUDIT.md`, `docs/MOBILE_REFACTOR_FINAL_REPORT.md`
- Logic / Helper Kotlin:
  - `mobile/app/src/main/java/com/fittrack/app/ui/onboarding/OnboardingInputValidator.kt`
  - `mobile/app/src/main/java/com/fittrack/app/ui/onboarding/OnboardingStyleHelper.kt`
  - `mobile/app/src/main/java/com/fittrack/app/util/AvatarOutfitBridge.kt`
  - `mobile/app/src/main/java/com/fittrack/app/util/ExerciseFilterHelper.kt`
  - `mobile/app/src/main/java/com/fittrack/app/util/GamificationProgressHelper.kt`
  - `mobile/app/src/main/java/com/fittrack/app/util/NutritionCalculator.kt`
  - `mobile/app/src/main/java/com/fittrack/app/util/SwipeTabNavigationHelper.kt`
- Layout / Drawable / Animation:
  - `mobile/app/src/main/res/drawable/bg_card_selected_orange.xml`
  - `mobile/app/src/main/res/drawable/bg_segment_selected_orange.xml`
  - `mobile/app/src/main/res/layout/dialog_circumference_input.xml`
  - `mobile/app/src/main/res/layout/dialog_day_schedule.xml`
  - `mobile/app/src/main/res/layout/dialog_routine_actions.xml`
  - `mobile/app/src/main/res/layout/sheet_community_post_composer.xml`
  - `mobile/app/src/main/res/anim/slide_in_left.xml`, `slide_in_right.xml`, `slide_out_left.xml`, `slide_out_right.xml`
- Unit Test JVM:
  - `mobile/app/src/test/java/com/fittrack/app/OnboardingInputValidatorTest.kt`
  - `mobile/app/src/test/java/com/fittrack/app/ExerciseFilterHelperTest.kt`
  - `mobile/app/src/test/java/com/fittrack/app/NutritionCalculatorTest.kt`
  - `mobile/app/src/test/java/com/fittrack/app/AvatarOutfitBridgeTest.kt`
  - `mobile/app/src/test/java/com/fittrack/app/GamificationProgressTest.kt`

### File chỉnh sửa chính
- Build & Manifest & Assets: `mobile/app/build.gradle.kts`, `mobile/app/src/main/AndroidManifest.xml`, `mobile/app/src/main/assets/character3d.html`, `mobile/app/src/main/res/values/ids.xml`
- Data & Network: `ApiService.kt`, `AppDomainModels.kt`, `FoodRepository.kt`, `SessionManager.kt`
- Auth & Onboarding (13 file): `SignUpFragment.kt`, 12 `Onboarding*Activity.kt` + `activity_onboarding_{birthday,height,weight,loading}.xml`
- Workout, Schedule & AI Planner: `WorkoutsActivity.kt`, `ExercisePickerModalActivity.kt`, `CreateRoutineActivity.kt`, `RoutineDetailActivity.kt`, `ActiveWorkoutActivity.kt`, `AiWorkoutPlannerActivity.kt` + 5 layout XML tương ứng
- Avatar 3D: `WardrobeModalActivity.kt`, `CharacterViewerActivity.kt`, `DashboardActivity.kt` + `activity_modal_wardrobe.xml`, `activity_dashboard.xml`
- Nutrition & Body Metrics: `BodyMetricsActivity.kt`, `LogMealModalActivity.kt` + `activity_body_metrics.xml`, `dialog_create_combo.xml`
- Community, Profile & Quests: `CommunityActivity.kt`, `UserProfileActivity.kt`, `EditProfileActivity.kt`, `BadgesAchievementsActivity.kt`, `DailyQuestsModalActivity.kt` + `activity_community.xml`, `item_community_post.xml`, `activity_user_profile.xml`

---

## 4. Kết quả Build & Unit Test đã xác minh

Chạy Gradle thông qua ánh xạ ổ đĩa ASCII tạm thời (`subst`) để tránh lỗi ký tự Unicode trên Windows tại đường dẫn workspace:

```powershell
$drv = ((70..90 | ForEach-Object { [char]$_ }) | Where-Object { -not (Test-Path "${_}:") } | Select-Object -Last 1) + ":"
subst $drv (Get-Location).Path
try { & "$drv\mobile\gradlew.bat" -p "$drv\mobile" assembleDebug testDebugUnitTest --no-daemon } finally { subst $drv /D }
```

- **Kết quả tổng thể:** `BUILD SUCCESSFUL in 9m 15s` (45 actionable tasks: 13 executed, 32 up-to-date).
- **Trạng thái Backend:** `git status -s backend/` không có thay đổi nào.
- **Kết quả JUnit XML (`mobile/app/build/test-results/testDebugUnitTest/`):** **29 / 29 tests PASSED** (0 failures, 0 errors, 0 skipped):
  - `com.fittrack.app.AdminModelsSerializationTest`: 1 passed
  - `com.fittrack.app.NetworkSerializationTest`: 9 passed
  - `com.fittrack.app.OnboardingInputValidatorTest`: 7 passed
  - `com.fittrack.app.UiDataFormattingTest`: 3 passed
  - `com.fittrack.app.util.AvatarOutfitBridgeTest`: 2 passed
  - `com.fittrack.app.util.ExerciseFilterHelperTest`: 3 passed
  - `com.fittrack.app.util.GamificationProgressTest`: 2 passed
  - `com.fittrack.app.util.NutritionCalculatorTest`: 2 passed

---

## 5. Đề xuất Backend đang chờ phê duyệt (Chưa áp dụng)

Chi tiết schema/request-response xem thêm tại `docs/MOBILE_REFACTOR_AUDIT.md` Mục 9:
1. **B1 — Body Metrics Circumferences & Delete API:** Thêm cột `chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm` vào bảng `body_metrics` và endpoint `DELETE /api/v1/body-metrics/{id}`. Hiện số đo vòng trên Mobile lưu cục bộ và hiển thị ghi chú rõ ràng.
2. **B2 — Profile & Workout Stats Aggregation:** Bổ sung `social_stats` (`followers_count`, `following_count`, `posts_count`) và `workout_stats` vào `GET /api/v1/auth/me` hoặc endpoint `/auth/stats`.
3. **B3 — Community Media Upload:** Bổ sung `media_url` + endpoint upload ảnh nếu muốn cho phép đăng ảnh trực tiếp trong Bottom Sheet composer.
4. **B4 — Exercises Multi-Filter Query & `FitnessGoal::GAIN_STRENGTH`:** Cho phép lọc đa giá trị `equipment`/`muscle_groups` phía server và mở rộng enum mục tiêu nếu cần lưu riêng `gain_strength`.
5. **B5 — Daily Quest XP & Pose Upload UUID:** Khắc phục cấp XP thật khi log bữa ăn / pose check và sửa `$fillable` `'id'` cho `PoseCheckSession`.
6. **B6 — Bổ sung món ăn phổ biến & cơ chế mở khóa item `FITCOIN`:** Bổ sung món như `Phở tái`, `Ức gà`, `Rau cải` theo dữ liệu dinh dưỡng chuẩn nếu cần tìm kiếm chính xác tên rút gọn, và làm rõ luồng đổi thưởng `FITCOIN`.

---

## 6. Checklist QA thủ công trên thiết bị / Emulator

1. Đăng ký tài khoản mới -> kiểm tra chọn đủ 12 tháng sinh tiếng Việt, kéo/nhập `61.8 kg`, kéo/nhập chiều cao `172.5 cm`, kiểm tra nút cam/trắng và tiến trình `OnboardingLoadingActivity` từ `0% -> 100%`.
2. Vào **Luyện tập** -> chọn nhiều dụng cụ & nhóm cơ trong thư viện bài tập, tạo bài tập tùy chỉnh, tạo lịch tập theo ngày cụ thể + ngày nghỉ phục hồi, kiểm tra nhấn giữ xóa nhiều lịch tập.
3. Mở **Chi tiết lịch tập** -> thử icon `<`, nút `⋯` đổi tên/chỉnh sửa, mở **AI Pose Check**, và chạy **Tạo lịch AI** kiểm tra cảnh báo ghi đè ngày trùng.
4. Mở **Phòng thay đồ 3D** -> đổi giới tính `Nam`/`Nữ`, thử trang bị ở đủ 7 slot, bấm `Lưu trang phục`, kiểm tra đồng bộ lên Dashboard và `CharacterViewerActivity`.
5. Mở **Dinh dưỡng & Chỉ số** -> kiểm tra 4 thanh macro, `"+ Thêm món"`, nhấn giữ xóa nhiều món, tạo combo từ danh sách món ăn/nguyên liệu thật với thanh trượt `1.0x–2.0x` và log vào bữa ăn; nhập số đo vòng ở tab Chỉ số.
6. Mở **Cộng đồng** và **Hồ sơ** -> mở Bottom Sheet đăng bài kèm buổi tập/bữa ăn, xóa bài viết của mình, vuốt kéo xuống để làm mới (`SwipeRefreshLayout`) và vuốt ngang chuyển giữa 5 tab chính.
