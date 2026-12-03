# FitTrack AI Mobile — Full Project Audit & Refactoring Plan (P0)

**Date:** 2026-11-30  
**Scope:** Native Android client (`mobile/`), Laravel 11 REST API (`backend/`), PostgreSQL 16 schema (`backend/database/migrations/`), FastAPI CV worker (`pose-worker/`), and shared datasets (`backend/database/data/`, `media/exercises/`).  
**Mode:** Strictly read-only inspection across existing source files. Zero backend, database, or UI code modified during P0.

---

## 1. Architecture Overview

- **Mobile Client (`mobile/`):**
  - Native Android, Kotlin `2.1.0`, JDK `17` (`jvmTarget = "17"`), `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`.
  - XML Layouts (61 layout files) + `ViewBinding` (`buildFeatures.viewBinding = true`), Material Design 3 (`com.google.android.material:material:1.12.0`).
  - **Auth Navigation:** Single-Activity (`MainActivity.kt`) + Jetpack Navigation `2.8.5` (`nav_graph.xml`) across 6 auth fragments.
  - **Onboarding Flow:** Linear 13-Activity pipeline (`OnboardingGenderActivity` → `OnboardingLoadingActivity`).
  - **Core Dashboard & Features:** Multi-Activity hub (`DashboardActivity`, `WorkoutsActivity`, `BodyMetricsActivity`, `CommunityActivity`, `UserProfileActivity`) synced via `BottomNavHelper.kt` (`FLAG_ACTIVITY_REORDER_TO_FRONT`), plus translucent modal Activities (`@style/Theme.FitTrack.Modal`) and `BottomSheetDialogFragment` sheets.
  - **Networking:** Retrofit `2.11.0` + OkHttp `4.12.0` + Gson converter, base URL via `BuildConfig.API_BASE_URL` (`https://myfittrack.io.vn/api/v1/`).
  - **3D Rendering:** `WebView` loading `mobile/app/src/main/assets/character3d.html` + `three.min.js` (procedural Three.js voxel character; zero `.glb`/`.gltf` files in repo).
  - **AI Pose:** CameraX `1.4.1` preview + WebSocket/HTTP integration with `pose-worker` (`wss://myfittrack.io.vn`) and `/api/v1/pose-check/*`.
- **Backend (`backend/`):**
  - Laravel `11` (`^11.0`) on PHP `^8.3`, Laravel Sanctum `^4.0`, PostgreSQL 16, route prefix `/api/v1`, `IdempotencyMiddleware` requiring UUID `Idempotency-Key` header on key POST endpoints.
- **AI Pose Worker (`pose-worker/`):**
  - FastAPI + MediaPipe landmark extraction (`app/main.py`, `app/cv/`, `app/rules/`).

---

## 2. Screen-to-File Mapping (All 13 Required Screens)

| # | Screen | Implementation Files | Working Features | Broken / Missing Features | Hardcoded / Mock Data | APIs Used | Dead / Stub Buttons | Loading / Empty / Error States | UI/UX Inconsistencies |
|---|---|---|---|---|---|---|---|---|---|
| 1 | **Registration & Onboarding** | `ui/auth/SignUpFragment.kt`, `VerifyEmailFragment.kt`, `ui/onboarding/Onboarding*.kt` (13 files), `res/layout/activity_sign_up.xml`, `activity_onboarding_*.xml` | Auth OTP flow, `POST /auth/register`, `POST /auth/verify-email`, `PUT /auth/profile` & `POST /ai/exercise-plan` on `OnboardingLoadingActivity` | Birthday `DatePicker` truncates Vietnamese months; Weight/Height sliders are non-interactive `TextView` containers (tap `+2` only, rounds `61.8` to int `Float`); `OnboardingGuideActivity` & `OnboardingDestinationActivity` discard selection; `OnboardingGoalActivity` sends `"gain_strength"` which fails backend `FitnessGoal` enum; `OnboardingEquipmentActivity` passes long comma strings (`>50` chars limit in `UpdateProfileRequest`) | `OnboardingLoadingActivity` XML hardcodes `progress="99"` & `"99%"`; static `70/71/72/73/74` ruler & `169/171 cm` labels; `Default` float weights | `POST /auth/register`, `POST /auth/verify-email`, `PUT /auth/profile`, `POST /ai/exercise-plan` | Weight/Height unit toggles work visually only without decimal sync; `OnboardingGuideActivity` Skip/Continue ignores choice | `OnboardingLoadingActivity` swallows failure silently via Toast then navigates anyway; Weight/Height lack inline validation error | Black/dark text on orange selected background in `OnboardingExperienceActivity`, `OnboardingGuideActivity`, `OnboardingFocusMuscleActivity`, `OnboardingDestinationActivity`; `OnboardingWeightActivity`/`Height` not keyboard-safe |
| 2 | **Dashboard** | `ui/dashboard/DashboardActivity.kt`, `ui/modal/DailyQuestsModalActivity.kt`, `ui/modal/NotificationsBottomSheet.kt`, `res/layout/activity_dashboard.xml` | Displays user name, level, XP, streak, today's first routine, water tracker, calories consumed, weight trend chart, 3D WebView | `DashboardActivity` water tracker (`session.waterLoggedMl`) doesn't reset reliably unless `Nutrition` screen runs; `DailyQuests` cards always use green background (`bg_modal_quest_green`) even when incomplete; XP max formula `level * 200` mismatches backend `level^2 * 100`; `renderTodayRoutine` picks `routines.first()` regardless of today's day of week | `targetCals = 2200`, `targetWater = 2500`; `btnClaimAll` just sets text `"Đóng"` | `GET /auth/me`, `GET /routines`, `GET /routines/{id}`, `GET /avatar`, `GET /nutrition-logs`, `GET /body-metrics` | `DailyQuestsModalActivity.btnClaimAll` does nothing (backend has no claim route) | Today's workout has Empty State (`renderEmptyTodayWorkout`); Quests modal has no error/retry state; Dashboard lacks Loading skeleton & Pull-to-Refresh | Daily Quest incomplete items rendered green instead of neutral gray; orange text buttons instead of solid buttons |
| 3 | **Workout (Hub)** | `ui/workout/WorkoutsActivity.kt`, `res/layout/activity_workouts.xml` | Sub-tab toggle (`Lịch tập` / `Thư viện bài tập`), `GET /routines`, `DELETE /routines/{id}`, weekly schedule cards | Shows 2 hardcoded sample cards (`cardRoutinePush`, `cardRoutinePull`) when `loadedRoutines.isEmpty()`; weekly schedule stored only in `SessionManager` local prefs and falls back to hardcoded Push/Pull/Legs/HIIT/Cardio arrays (`lines 569, 593`); `showCreateCustomExerciseDialog` only appends a transient view to `LinearLayout` (never calls `POST /exercises`) | `cardRoutinePush`, `cardRoutinePull`; Push/Pull/Legs/HIIT/Cardio candidate arrays; `fallbackExercises` (4 hardcoded items); `workouts_subtitle` (`Lịch tuần & Thư viện giáo án`) | `GET /routines`, `DELETE /routines/{id}`, `GET /exercises` | `btnShare` on custom exercise only opens Community text prefill; custom exercise not persisted | No Empty State when `loadedRoutines` is empty (displays mock Push/Pull instead!); no Error/Retry UI | Header subtitle redundant (`Lịch tuần & Thư viện giáo án`); "Lịch biểu tuần" header; small text `"Lịch tập hôm nay"` |
| 4 | **Exercise Library** | `ui/workout/WorkoutsActivity.kt` (Tab 2) & `ui/modal/ExercisePickerModalActivity.kt`, `res/layout/activity_workouts.xml`, `activity_modal_exercise_picker.xml` | Loads `GET /exercises`, opens `ExerciseDetailBottomSheet`, search in Picker modal | `WorkoutsActivity` Tab 2 only searches on IME action, has NO equipment/muscle multi-select filters, NO clear keyword button, NO long-press multi-delete mode, and falls back to `fallbackExercises` (4 mock exercises); `ExercisePickerModalActivity` only supports single-select AlertDialog for muscle & equipment (no multi-select OR/AND logic) | `fallbackExercises` (4 hardcoded exercises) in `WorkoutsActivity`; `ExercisePickerModalActivity` hardcodes 3 sets × 10 reps × `20f` kg on selection | `GET /exercises` (`per_page=60` in `WorkoutsActivity`, `per_page=2000` in Picker) | No delete/manage action for user-created exercises | `WorkoutsActivity` Tab 2 has no Empty State when search returns 0; Picker shows text status `tvPickerStatus` | Filter controls in Picker are plain text buttons; Tab 2 lacks filter chips and clear search button |
| 5 | **Workout Builder** | `ui/routine/CreateRoutineActivity.kt`, `res/layout/activity_create_routine.xml`, `ui/modal/ExercisePickerModalActivity.kt` | Add exercises from Picker, add/remove sets, reorder/delete exercise, rest timer picker, notes dialog, `POST /routines` & `PUT /routines/{id}` | `CreateRoutineActivity` line 473 hardcodes `scheduleDays = listOf("monday", "wednesday", "friday")` instead of user-chosen days or rest-day state; `ExercisePickerModalActivity` pre-fills 3 sets, `20f` kg, `10` reps instead of 1 blank/empty set; header uses `"giáo án"` wording; no Rest Day toggle | Pre-filled `20f` kg / `10` reps / `3` sets; hardcoded `["monday","wednesday","friday"]` schedule days | `GET /routines/{id}`, `POST /routines`, `PUT /routines/{id}` | None | Loading disables save button; Error shows Toast; keeps user input on failure | Uses text `"giáo án"` in titles/buttons; notes area/icons could be cleaner; keyboard overlap risk with bottom CTA |
| 6 | **Weekly Schedule** | `ui/workout/WorkoutsActivity.kt` (Weekly calendar section), `res/layout/activity_workouts.xml` | Displays 7 days (`T2`..`CN`), click day opens dialog to start/add/remove routine | Schedule mapping (`session.getScheduleForDay`) is 100% local in `SessionManager`, NOT derived from `WorkoutRoutineDto.scheduleDays` from PostgreSQL; clicking a day with empty routines shows hardcoded `"Push Day..."`, `"Pull Day..."`, `"Legs Day..."`, `"Upper Body"`, `"Cardio & Bụng HIIT"`; `badgeDayT2` is hardcoded `"Hôm nay"` in XML! | Hardcoded `"Hôm nay"` badge on `T2` in XML; fallback Push/Pull/Legs/HIIT arrays | None (local `SessionManager` only) | Reordering/adding 2nd session only mutates local SharedPreferences | Empty day shows hardcoded template candidates instead of user's real routines or Empty State | Dialog uses raw `AlertDialog.setItems` without structured sections/buttons; orange standalone text actions |
| 7 | **Exercise Detail / Routine Detail** | `ui/routine/RoutineDetailActivity.kt`, `ui/modal/ExerciseDetailBottomSheet.kt`, `ui/workout/ActiveWorkoutActivity.kt`, `res/layout/activity_routine_detail.xml` | Displays routine exercises, launches `ExerciseDetailBottomSheet` and `ActiveWorkoutActivity` | `RoutineDetailActivity` still keeps 5 static Push Day XML cards (`cardExercise1..5`) when `routineId` is blank; overflow menu `"Đổi tên lịch tập"` only mutates TextView in memory (no `PUT /routines/{id}`); `ActiveWorkoutActivity` falls back to 5 hardcoded Push Day exercises (`lines 58-136`) and `finishWorkout()` fabricates `3200 kg` / `6 hiệp` / `"45 phút"` if empty; `RoutineDetailActivity` header shows orange `"< Luyện tập"` text | 5 hardcoded Push Day exercises in both `RoutineDetailActivity.kt` & `ActiveWorkoutActivity.kt`; `TOTAL_TIME = "45 phút"` fallback; `3200 kg` fallback | `GET /routines/{id}`, `POST /workout-logs`, `POST /workout-logs/{id}/sets`, `POST /workout-logs/{id}/complete` | `RoutineDetailActivity` rename doesn't persist; `AiPoseActiveSessionActivity` voice toggle & calibration modal are stubs | No Loading/Error state in `RoutineDetailActivity` when API fails | Orange `"< Luyện tập"` text back button instead of `<` icon; 3-dot dialog lacks clear hierarchy/distinct buttons; AI Pose Check button placement |
| 8 | **AI Workout Planner** | `ui/workout/AiWorkoutPlannerActivity.kt`, `res/layout/activity_ai_workout_planner.xml` | Split/day/duration/injury selectors, calls `POST /ai/exercise-plan`, renders 7-day preview | **Broken Save Logic (`lines 345-363`):** Clicking `btnApplySchedule` creates **only 1** merged `WorkoutRoutine` (`"Giáo án AI (...)"`) containing the entire `lastGeneratedPlanData` blob instead of creating 1 independent `WorkoutRoutine` per workout day (e.g. Mon=Push, Wed=Pull, Fri=Legs); does NOT map/verify exercise IDs against catalog; does NOT detect/confirm overwrite conflicts on existing days | None in generation (calls real `/ai/exercise-plan`), but client saves single combined routine | `POST /ai/exercise-plan`, `POST /routines` | None | Indeterminate loading spinner; Toast on error | Routine day cards use flat `bg_tag_chip` without emphasized orange/white header badges or conflict dialog |
| 9 | **Avatar / Character Room** | `ui/modal/WardrobeModalActivity.kt`, `ui/character/CharacterViewerActivity.kt`, `ui/dashboard/DashboardActivity.kt`, `assets/character3d.html` | `GET /avatar`, `POST /avatar/equip`, WebView Three.js 3D viewer with drag-rotate & zoom | **Broken 3D mesh fidelity & API response model:** `ApiService.equipAvatarItem` expects `Response<ApiResponse<AvatarConfigDto>>` while backend returns `{ data: { gender, equipped: {...} } }`; `character3d.html` only changes **material colors** (`setOutfit` sets `shirtMat.color`, `shortsMat.color`, etc.), NOT distinct 3D geometry/meshes per `item_code` (every shirt looks identical except color); `WardrobeModalActivity` ignores `gender` toggle and `ACCESSORIES` geometry; `AvatarData.config` is dead field; `AvatarItemDto` misses `item_code`, `unlock_type`, `unlock_value`, `colors.primary/secondary` | Emoji icons (`🧢`, `💇`, `👕`, `👖`, `👟`, `🕶️`, `✨`) used in wardrobe grid; hardcoded default colors `#FF5722` / `#1E293B` | `GET /avatar`, `POST /avatar/equip` | Gender switch absent in mobile Wardrobe; `WardrobeModalActivity` shows `"Bạn chưa mở khóa"` check using `unlockLevel` only (ignoring `STREAK` & `inventory`) | No Loading indicator inside Wardrobe grid; silent Toast on error | Mixes emoji icons in grid; `WardrobeModalActivity` saves and sends color extras back via Intent instead of relying on unified server state + immediate 3D mesh update |
| 10 | **Nutrition** | `ui/metrics/BodyMetricsActivity.kt` (Nutrition sub-tab), `ui/modal/LogMealModalActivity.kt`, `data/repository/FoodRepository.kt`, `assets/nutrition_dataset.json`, `res/layout/activity_body_metrics.xml`, `dialog_create_combo.xml` | 4 meal containers (`breakfast`, `lunch`, `dinner`, `snack`), `GET/POST/DELETE /nutrition-logs`, `GET /foods` + bundled 4,422-item fallback | **Hardcoded Macros & Combo Builder:** `BodyMetricsActivity` hardcodes macro targets (`160g` P, `240g` C, `65g` F) and displays `"Đạm: 0g / 160g"` without percentage or Calorie bar; `btnCombo1..3` are 3 hardcoded preset combos; `showCreateComboDialog` uses **9 hardcoded checkboxes** (`cbChicken`..`cbVeggies`) instead of searching `FoodRepository` (`DISH` + `RAW` from 4,422 items), has no `1x`–`2x` portion slider, and no macro summary table; `LogMealModalActivity` has `1.0x`–`2.5x` or gram chips; Nutrition items use individual trash buttons instead of long-press multi-select delete; XML keeps hidden static `item_meal_breakfast_1` etc. | 3 preset combos (`Combo Tăng Cơ Chuẩn`, etc.); 9 hardcoded ingredients in `dialog_create_combo.xml`; hardcoded macro targets (`160/240/65`); XML placeholder meal rows | `GET /foods`, `GET /nutrition-logs`, `POST /nutrition-logs`, `DELETE /nutrition-logs/{id}` | Manual tab in `dialog_create_combo` falls back to `500/40/50/12` | No Empty State inside empty meal cards (just blank space under header); no Empty State for preset combos; silent `catch` | Title `"Hôm nay"` / capitalization inconsistencies; small `11sp` labels; gray checkboxes in combo dialog; inconsistent CTA button styles (`btn_add_meal` solid orange vs `btn_create_combo` outlined) |
| 11 | **Body Metrics** | `ui/metrics/BodyMetricsActivity.kt` (Metrics sub-tab), `ui/modal/LogMetricsModalActivity.kt`, `res/layout/activity_body_metrics.xml` | Weight/BMI/BodyFat cards, `WeightTrendChartView`, `GET /body-metrics`, `POST /body-metrics` | **Static Circumferences & Fake Delete:** `card_circumference_stats` (Chest `98 cm`, Waist `78 cm`, Arm `36 cm`, Thigh `56 cm`) is **100% static XML** with no input button, no DB columns, and no API; delete button in history only calls `session.hideMetricId(item.id)` locally (data remains on server); static `itemMetricHistory1` & `itemMetricHistory2` exist in XML; subtitle `"Dữ liệu cân nặng đồng bộ"` | `metrics_chest_val` (`98 cm`), `metrics_waist_val` (`78 cm`), `metrics_arm_val` (`36 cm`), `metrics_thigh_val` (`56 cm`), and diffs (`+2.0 cm`, `-3.0 cm`); `itemMetricHistory1..2` | `GET /body-metrics`, `POST /body-metrics` | No input button for circumferences; delete is local-hide only (missing `DELETE /body-metrics/{id}`) | History has text empty state, but Weight/BMI/Fat cards show `-- kg` / `--` and chart stays blank; error swallowed silently | Static subtitle `"Dữ liệu cân nặng đồng bộ"`; small text; lacks clear separation between current snapshot and history |
| 12 | **Community** | `ui/community/CommunityActivity.kt`, `res/layout/activity_community.xml`, `res/layout/item_community_post.xml` | Dynamic `RecyclerView` (`CommunityPostAdapter`), `GET /community/posts`, `POST /community/posts`, like toggle, comments dialog, suggested athletes & follow | **Oversized Inline Composer & Non-functional Attachments:** `card_create_post` is a large inline form instead of a compact composer bar + Bottom Sheet; `btnAttachPhoto`/`btnAttachVideo` pick local `Uri` and show preview, then `btnSubmitPost` sends `mediaUrl = null` (backend `CommunityController::store` does NOT accept `media_url` or file uploads!); `etCreatePost` touches filter chips closely; no delete post button for post owner despite `DELETE /community/posts/{id}` existing | Placeholder text; optimistic local-only media attachment preview | `GET /community/posts`, `POST /community/posts`, `POST /community/posts/{id}/like`, `GET/POST /community/posts/{id}/comments`, `GET /community/suggested-athletes`, `POST /community/users/{id}/follow` | Photo/Video upload is local preview only (discarded on submit) | Has `tvEmptyFeed`; lacks Loading spinner & Error/Retry banner | Header has redundant subtitle `"Chia sẻ lịch tập & Kết nối gymer"`; filter chips sit directly above large composer |
| 13 | **User Profile** | `ui/profile/UserProfileActivity.kt`, `ui/profile/EditProfileActivity.kt`, `ui/profile/BadgesAchievementsActivity.kt`, `ui/settings/SettingsActivity.kt`, `res/layout/activity_user_profile.xml` | `GET /auth/me`, `PUT /auth/profile`, `POST /auth/change-password`, `WorkoutStatsBarChartView`, user's recent workout logs & posts | **Hardcoded/Inaccurate Stats:** `UserProfileActivity.kt` hardcodes `12` week buckets (`(1..12)`), defaults duration to `45` minutes (`line 179, 232`) when `duration_sec == 0`, hardcodes `tvFollowersCount`/`tvFollowingCount` to `SessionManager` values (`0`) never populated by `GET /auth/me`; `BadgesAchievementsActivity` uses `level * 200` XP formula instead of backend `level^2 * 100`; `EditProfileActivity` avatar camera badge has no click handler and allows `"gain_strength"` which fails backend enum; `cardStaticLog1..3` & `userPostItem1..4` still exist in XML | `45` min hardcoded fallback duration; `12` week buckets; `level * 200` XP formula; `cardStaticLog1..3` & `userPostItem1..4` in XML; header subtitle `"Thống kê cấp độ & Lịch sử tập luyện"` | `GET /auth/me`, `PUT /auth/profile`, `POST /auth/change-password`, `GET /workout-logs`, `GET /community/posts` | Edit avatar photo icon in `EditProfileActivity` is unclickable | Empty posts & empty logs text shown, but lacks Loading/Error states | Header subtitle & small text under name/stats clutter UI; posts counter style inconsistent |

---

## 3. API Mapping (Mobile ↔ Laravel `/api/v1`)

All routes reside in `backend/routes/api.php` under `Route::prefix('v1')`.

| # | Domain Group | Actual Endpoint | Method | Auth | Pagination | Request / Key Fields | Response Shape | Mobile Integration & Gaps |
|---|---|---|---|---|---|---|---|---|
| 1 | Authentication | `/api/v1/auth/register`, `login`, `verify-email`, `resend-verification`, `forgot-password`, `verify-reset-code`, `reset-password`, `logout`, `change-password` | `POST` | Public except `logout`, `change-password` (`auth:sanctum`) | No | `RegisterRequest`: `name`, `email`, `password` (`min:8`), optional `goal` (`lose_weight\|gain_muscle\|maintain`), `weight_kg`, `height_cm`, `birth_date`, `gender`, `activity_level` | `{ data: { user, token?, requires_email_verification? } }` | Mobile `SignUpFragment` checks `password.length < 6` while Backend requires `min:8`. |
| 2 | User Profile | `/api/v1/auth/me`, `/api/v1/auth/profile` | `GET`, `PUT` | `auth:sanctum` | No | `UpdateProfileRequest`: `name`, `avatar_url`, `goal`, `weight_kg`, `height_cm`, `birth_date`, `gender`, `activity_level`, `workout_preferences` (`equipment` max `50` chars) | `{ data: { ...user, gamification } }` | Missing `followers_count`, `following_count`, `posts_count`, and workout aggregate stats in `me` response. |
| 3 | Exercises | `/api/v1/exercises`, `/api/v1/exercises/{id}`, `/api/v1/exercises/{id}/report` | `GET`, `POST` | `GET` public; `POST` `auth:sanctum` | `GET`: `per_page` (1–2000) | `q`, `category`, `body_part`, `muscle_group`, `equipment`, `has_pose_check` | `{ data: Exercise[], meta }` | Mobile does NOT call `POST /exercises` (custom exercise is memory-only) or `POST /exercises/{id}/report`. Backend `index()` only supports single `equipment` and single `muscle_group` (no multi-select array filter). |
| 4 | Exercise Categories | *(none)* | — | — | — | Derived from `exercises.category` / `body_part` | — | No dedicated endpoint; derived from exercise catalog. |
| 5 | Equipment | *(none)* | — | — | — | Derived from `exercises.equipment` | — | No dedicated endpoint; needs client-side normalization to P2's 19-equipment taxonomy. |
| 6 | Muscle Groups | *(none)* | — | — | — | Derived from `exercises.muscle_group`, `target_muscle`, `secondary_muscles` | — | No dedicated endpoint; `ExerciseDto` on Mobile doesn't yet deserialize `secondary_muscles` or `muscle_group`. |
| 7 | Workout Routines | `/api/v1/routines`, `/api/v1/routines/{id}` | `GET`, `POST`, `PUT`, `DELETE` | `auth:sanctum` (+ `Idempotency-Key` on POST) | No | `title`, `description`, `target_split`, `schedule_days` (`monday..sunday`), `routine_data` (JSONB), `is_active` | `{ data: WorkoutRoutine \| WorkoutRoutine[] }` | Mobile `CreateRoutineActivity` hardcodes `schedule_days`; `AiWorkoutPlannerActivity` creates 1 merged routine instead of 1 routine per day. |
| 8 | Workout Sessions | `/api/v1/workout-logs`, `/api/v1/workout-logs/{id}`, `/api/v1/workout-logs/{id}/complete` | `GET`, `POST`, `DELETE` | `auth:sanctum` (+ `Idempotency-Key` on POST) | `GET`: `per_page` (≤100) | `log_date`, `notes` | `{ data: WorkoutLog[] }` | `workout_logs` table has NO `duration_sec`, `status`, or `routine_id` columns; `complete` is a read-only no-op returning gamification summary. |
| 9 | Exercise Sets | `/api/v1/workout-logs/{id}/sets` | `POST` | `auth:sanctum` + `Idempotency-Key` | No | `exercise_id`, `set_number`, `reps`, `weight_kg`, `duration_sec` | `{ data: { ...set, gamification } }` | `WorkoutSummaryModalActivity` skips sets whose `exerciseId` is non-UUID (e.g. `"0025"` from hardcoded Push Day). |
| 10 | AI Workout Plans | `/api/v1/ai/exercise-plan` | `POST` | `auth:sanctum` + `Idempotency-Key` + `throttle:30,1` | No | `goal`, `experience`, `days_per_week`, `duration_minutes`, `equipment`, `split_type`, `focus_muscles[]`, `injuries[]`, `target_days[]`, `auto_save` | `{ data: { plan_name, sessions: [...] } }` | `AiWorkoutPlannerActivity` passes `auto_save=false`, then saves 1 combined routine locally/remotely instead of independent day routines with mapped `exercise_id`. |
| 11 | Nutrition Foods | `/api/v1/foods`, `/api/v1/foods/{id}` | `GET` | Public | `GET`: `per_page` (1–500), `page` | `q`, `category`, `item_type` (`DISH` \| `RAW`) | `{ data: FoodItem[], meta }` | Wired in `FoodRepository.kt` (fetches `per_page=500`, falls back to local JSON). Note: DB has 4,422 items, so `per_page=500` truncates 88% of catalog unless paginated/searched via API! |
| 12 | Food Ingredients | `/api/v1/foods?item_type=RAW` | `GET` | Public | Yes | Same as Foods with `item_type=RAW` | Same as Foods | Already supported by Backend (`RAW` = 525 items), NOT exposed in Mobile Combo Builder (uses 9 hardcoded checkboxes). |
| 13 | Meals / Meal Items | `/api/v1/nutrition-logs`, `/api/v1/nutrition-logs/{id}` | `GET`, `POST`, `DELETE` | `auth:sanctum` (+ `Idempotency-Key` on POST) | `GET`: `per_page` (≤100) | `log_date`, `meal_type` (`breakfast\|lunch\|dinner\|snack`), `food_name`, `calories`, `protein_g`, `carbs_g`, `fat_g` | `{ data: NutritionLog[] }` | Works for individual meal items. Combo recipes will be stored locally as personal templates per user decision, logging real items via `POST /nutrition-logs`. |
| 14 | Body Metrics | `/api/v1/body-metrics` | `GET`, `POST` | `auth:sanctum` | `GET`: `per_page` (≤100) | `log_date`, `weight_kg`, `body_fat_pct`, `height_cm` | `{ data: BodyMetric[] }` | **Missing:** `DELETE /api/v1/body-metrics/{id}` endpoint; **Missing:** circumference columns (`chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`). Also unique constraint `(user_id, log_date)` overwrites same-day entries. |
| 15 | Community Posts | `/api/v1/community/posts`, `/like`, `/comments`, `/suggested-athletes`, `/users/{id}/follow` | `GET`, `POST`, `DELETE` | `auth:sanctum` | `GET`: `per_page` (≤50) | `content`, `workout_log_id`, `pose_check_session_id` | `{ data: Post[], meta }` | **Missing:** image/media upload support for community posts (`Store` ignores `media_url`); Mobile omits `DELETE /community/posts/{id}`. (Note: `CommunityController::index` lines 25-26 were already fixed to `muscle_group,target_muscle` and `exercise_id,mode,rep_count,score`). |
| 16 | User Statistics | *(none)* | — | — | — | Only `GET /auth/me` (`gamification`) + `GET /workout-logs` | — | No endpoint returns `followers_count`, `following_count`, `posts_count`, or aggregated weekly duration/reps/volume across >100 logs. |
| 17 | Avatar Assets / Inventory | `/api/v1/avatar`, `/api/v1/avatar/equip` | `GET`, `POST` | `auth:sanctum` | No | `gender`, `headwear_id`, `hair_id`, `top_id`, `bottom_id`, `shoes_id`, `accessory_id`, `special_id` | `GET`: `{ data: { gender, equipped, inventory, catalog } }`; `POST`: `{ message, data: { gender, equipped } }` | `ApiService.equipAvatarItem` deserializes `AvatarConfigDto` instead of `AvatarData`; `AvatarController::createDefaultConfig` fixed `hr-6` in current code, **however** `user_inventories` has no auto-unlock writer for `FITCOIN` items and `AvatarItemDto` misses `item_code`/`colors` mapping. |
| 18 | Pose Check | `/api/v1/pose-check/realtime/result`, `/upload`, `/sessions`, `/sessions/{id}` | `GET`, `POST` | `auth:sanctum` | `sessions`: `per_page` | `exercise_id`, `rep_count`, `score`, `feedback_json` | `{ data: PoseSession }` | Backend `upload` still has `id` `$fillable` bug if video upload is used; Mobile `AiPoseActiveSessionActivity` handles realtime only. |

---

## 4. Database Mapping (PostgreSQL 16 Migrations)

Key tables verified from `backend/database/migrations/*.php`:
- `users`: `id (uuid)`, `name`, `email`, `password`, `role`, `avatar_url`, `goal`, `weight_kg (5,2)`, `height_cm (5,2)`, `birth_date`, `gender`, `activity_level`, `xp`, `level`, `current_streak`, `last_active_date`, `workout_preferences (jsonb)`, `email_verified_at`, `softDeletes`.
- `exercises`: `id (uuid)`, `created_by`, `external_id`, `name`, `description`, `muscle_group`, `category`, `body_part`, `target_muscle`, `secondary_muscles (json)`, `equipment`, `difficulty`, `video_url`, `thumbnail_url`, `gif_url`, `instructions (json)`, `has_pose_check`, `has_ai_check`, `pose_rules_key`, `verified`, `avg_rating`, `rating_count`, `status`.
- `workout_routines`: `id (uuid)`, `user_id`, `title`, `description`, `target_split`, `schedule_days (jsonb)`, `routine_data (jsonb)`, `is_active`, `softDeletes`.
- `workout_logs` & `workout_log_sets`: `workout_logs(id, user_id, log_date, notes, idempotency_key)` and `workout_log_sets(id, workout_log_id, exercise_id, set_number, reps, weight_kg, duration_sec)`.
- `foods`: `id (varchar 64)`, `name`, `name_en`, `search_text`, `category`, `item_type (DISH|RAW)`, `serving_size`, `serving_weight_g`, `calories`, `protein`, `carbs`, `fat`, `fiber`, `min_multiplier`, `max_multiplier`, `image_url`, `description`, `tags (json)`.
- `nutrition_logs`: `id (uuid)`, `user_id`, `log_date`, `meal_type`, `food_name`, `calories`, `protein_g`, `carbs_g`, `fat_g`, `idempotency_key`.
- `body_metrics`: `id (uuid)`, `user_id`, `log_date`, `weight_kg`, `body_fat_pct`, `height_cm`, `unique(user_id, log_date)`. **(No circumference columns)**
- `community_posts`, `post_likes`, `post_comments`, `user_follows`: social graph + posts/likes/comments. **(No `media_url` column on `community_posts`)**
- `avatar_items`, `user_inventories`, `user_avatar_configs`: avatar catalog, unlocked items, equipped slots (`headwear_id`, `hair_id`, `top_id`, `bottom_id`, `shoes_id`, `accessory_id`, `special_id`).
- `ai_recommendations`, `pose_check_sessions`, `exercise_ratings`, `exercise_reports`, `otp_verifications`, `idempotency_records`.

---

## 5. Hardcode Inventory (Categorized A / B / C / D)

### Category A — Mock Data to DELETE
1. `WorkoutsActivity.kt` (`lines 96-145`): `fallbackExercises` (4 hardcoded exercises) & `cardRoutinePush` / `cardRoutinePull` visibility when `loadedRoutines` is empty (`lines 277-281`).
2. `WorkoutsActivity.kt` (`lines 569, 593`): Hardcoded Push/Pull/Legs/HIIT/Cardio arrays when selecting routine for a weekday.
3. `activity_workouts.xml` (`line 212`): Hardcoded `"Hôm nay"` badge on Monday (`badge_day_t2`) + static text `"Push Day: Ngực & Tay sau"` (`line 226`) + `cardRoutinePush`/`cardRoutinePull`.
4. `ActiveWorkoutActivity.kt` (`lines 58-136`, `536-551`): 5 hardcoded Push Day exercises and fabricated `3200 kg` / `6 hiệp` / `"45 phút"` summary values.
5. `RoutineDetailActivity.kt` (`lines 141-230`) & `activity_routine_detail.xml`: 5 hardcoded Push Day exercises (`cardExercise1..5`).
6. `CreateRoutineActivity.kt` (`lines 467-488`) & `ExercisePickerModalActivity.kt` (`lines 87-96`): Pre-filled `20f kg`, `10 reps`, `3 sets`, and hardcoded `listOf("monday", "wednesday", "friday")`.
7. `BodyMetricsActivity.kt` & `activity_body_metrics.xml` (`lines 310-458, 487-539, 734-874`): Static circumference measurements (`98 cm`, `78 cm`, `36 cm`, `56 cm`), static `itemMetricHistory1..2`, static meal items (`item_meal_breakfast_1`, `lunch_1`, `dinner_1`).
8. `BodyMetricsActivity.kt` (`lines 413-456, 696-736`) & `dialog_create_combo.xml`: 3 hardcoded preset combos (`btnCombo1..3`) and 9 hardcoded dataset combo checkboxes (`cbChicken`..`cbVeggies`).
9. `UserProfileActivity.kt` (`lines 33-35, 179, 232`) & `activity_user_profile.xml`: Hardcoded `12`-week loop, `45`-minute fallback duration, static `cardStaticLog1..3`, `userPostItem1..4`.
10. `OnboardingLoadingActivity.kt` & `activity_onboarding_loading.xml` (`line 44, 57`): Hardcoded `progress="99"` and `"99%"` loading string.
11. `OnboardingWeightActivity.kt` (`lines 48-52`, XML `lines 127-166`) & `OnboardingHeightActivity.kt` (`lines 48-52`, XML `lines 95-125`): Static ruler/wheel labels (`70..74`, `169 cm`, `171 cm`) and tap-to-increment `+2` mock interaction.
12. `DashboardActivity.kt` (`lines 138, 146`): Hardcoded `targetCals = 2200`, `targetWater = 2500`, `level * 200` XP denominator.

### Category B — Static Configuration Allowed to Keep
- Design system tokens (`colors.xml`, `values-night/colors.xml`, `dimens.xml`, `styles.xml`).
- Unit conversion factors (`1 kg = 2.2046226 lbs`, `1 ft = 30.48 cm`), Vietnamese month names (`Tháng 1`..`Tháng 12`), equipment/muscle taxonomy labels & alias mapping tables.
- Rest timer preset durations (`15s..300s`).

### Category C — Valid Seed Data
- `backend/database/data/exercises.json`: 1,324 exercises with `media/exercises/*.webp` animations.
- `backend/database/data/nutrition_dataset.json` (and bundled `mobile/app/src/main/assets/nutrition_dataset.json`): 4,422 items (`3,897` `DISH` + `525` `RAW`).
- `AvatarItemSeeder.php`: Avatar item catalog (`hw-*`, `hr-*`, `tp-*`, `bt-*`, `sh-*`, `ac-*`, `sp-*`).

### Category D — Real API Data
- Auth/User profile, Routines, Workout Logs & Sets, Exercises, Foods & Nutrition Logs, Body Metrics, Community Posts/Comments/Follows, Avatar Equipped/Inventory, AI Workout Plans, Pose Sessions.

---

## 6. UI/UX Issues Summary

1. **Selected-State Contrast Failures:** Black/dark text rendered on bright orange (`#FF5722`) backgrounds in `OnboardingExperienceActivity`, `OnboardingGuideActivity`, `OnboardingFocusMuscleActivity`, `OnboardingDestinationActivity`, and unselected/selected toggles.
2. **Broken Input Controls in Registration:** Abbreviated/broken spinner month selector in `OnboardingBirthdayActivity`; non-interactive weight/height rulers without decimal input or draggable slider.
3. **Hardcoded 99% Loading:** Fake static 99% progress ring in `OnboardingLoadingActivity`.
4. **Orange Text Used as Primary Action:** TextView links in `RoutineDetailActivity` (`< Luyện tập`), `WorkoutsActivity` (`Xem chi tiết >`), and popups instead of accessible buttons.
5. **Inconsistent Delete UX:** Individual trash icons on every row in Nutrition/BodyMetrics instead of uniform long-press multi-selection mode.
6. **Daily Quests Color Bug:** Incomplete quests styled with green background (`bg_modal_quest_green`) instead of neutral gray.
7. **Empty States & Error Handling:** Missing or mock-filled Empty States in Workout Library, Weekly Schedule, Nutrition Meal Cards, and Body Circumferences.
8. **Oversized Community Composer & Noisy Subtitles:** Large inline post box touching filters; redundant subtitles in Workouts, Community, and Profile headers.

---

## 7. Asset Inventory

- **Exercises:**
  - `backend/database/data/exercises.json`: **1,324** records. Keys: `id, name, category, body_part, equipment, instructions, instruction_steps, muscle_group, secondary_muscles, target, image, gif_url, media_id, created_at, attribution, target_vi, equipment_vi, body_part_vi, thumbnail_url`.
  - `media/exercises/*.webp`: Local WebP animated exercise media files mapped to exercise IDs.
  - Taxonomy check: Equipment has 28 raw values; Muscle groups have 29 raw `muscle_group` and 19 raw `target` values. Needs client-side alias normalization to P2's 19 equipment + 16 muscle group taxonomy.
  - **User decision:** Keep existing 1,324 exercises + WebP media; do not replace with `hasaneyldrm/exercises-dataset`.
- **3D Avatar:**
  - **Zero `.glb`, `.gltf`, `.fbx`, `.obj`, or `.blend` files** exist in the repository (`AvatarItemSeeder.php` references `/assets/avatar/.../*.glb`, which do not exist on disk).
  - Current renderer: `mobile/app/src/main/assets/character3d.html` + `three.min.js` (Three.js procedural voxel character supporting color swaps, basic headwear toggle, and 3 special effects: `wings`, `blink`, `particles`).
  - **User decision:** Upgrade `character3d.html` procedural Three.js voxel geometry per `item_code` so equipping items visibly changes 3D outfit meshes/accessories without external `.glb` files.
- **Nutrition:**
  - `backend/database/data/nutrition_dataset.json` & `mobile/app/src/main/assets/nutrition_dataset.json`: **4,422** items (`3,897` `DISH`, `525` `RAW`).
  - Coverage of P8 Vietnamese list: Found `Bún bò` (7), `Phở gà` (1), `Phở bò` (4), `Cơm tấm` (7), `Bánh mì` (48), `Bún chả` (3), `Hủ tiếu` (14), `Mì quảng` (9), `Bún riêu` (4), `Cháo gà` (1), `Gỏi cuốn` (6), `Gạo` (9), `Thịt bò` (7), `Thịt gà` (4), `Trứng` (14), `Khoai lang` (5), `Cà chua` (3), `Chuối` (7), `Sữa` (12). **Exact name gaps:** `Phở tái` (0), `Ức gà` (0), `Rau cải` (0) — may exist under variants or need verified Vietnam Food Composition Table entries.

---

## 8. Dependencies

- **Android (`mobile/app/build.gradle.kts`):**
  - `androidx.core:core-ktx:1.15.0`, `appcompat:1.7.0`, `material:1.12.0`, `constraintlayout:2.2.0`, `activity-ktx:1.9.3`
  - `navigation-fragment-ktx:2.8.5`, `navigation-ui-ktx:2.8.5`
  - `retrofit:2.11.0`, `converter-gson:2.11.0`, `okhttp3:logging-interceptor:4.12.0`
  - `kotlinx-coroutines-android:1.8.1`, `lifecycle-runtime-ktx:2.8.7`, `lifecycle-viewmodel-ktx:2.8.7`
  - `camera-core/camera2/lifecycle/view:1.4.1`
  - Tests: `junit:4.13.2`, `androidx.test.ext:junit:1.2.1`, `espresso-core:3.6.1`
  - **Note:** `androidx.swiperefreshlayout:swiperefreshlayout` is NOT yet included (will be needed in P11 for Pull-to-Refresh).
- **Backend (`backend/composer.json`):** PHP `^8.3`, Laravel `^11.0`, Sanctum `^4.0`, `opis/json-schema:^2.3`.

---

## 9. Consolidated Backend & Database Proposals (Backend Approval Gate Batch)

Per Global Rules & user decision, **zero backend files have been modified**. Below is the single consolidated package awaiting approval before starting P2–P11 modules that depend on them. *(Per user decision, Food Combos will be stored locally as templates and do NOT require a backend table/API.)*

### Proposal B1 — Body Metrics Circumferences & Delete Endpoint (Required for P9)
- **Problem:** `body_metrics` table only stores `weight_kg`, `body_fat_pct`, `height_cm` and has no `DELETE` endpoint. Circumferences on mobile are currently hardcoded XML (`98/78/36/56 cm`), and delete only hides rows locally.
- **Concrete Fix:**
  1. Add nullable decimal columns (`chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm`) to `body_metrics`.
  2. Add `DELETE /api/v1/body-metrics/{id}` scoped to `$request->user()->id`.
- **Files to Change:**
  - New migration `backend/database/migrations/2026_11_30_000001_add_circumferences_to_body_metrics_table.php`
  - `backend/app/Models/BodyMetric.php` (`$fillable`, `$casts`)
  - `backend/app/Http/Requests/StoreBodyMetricRequest.php`
  - `backend/app/Http/Controllers/Api/V1/BodyMetricController.php` (`store()` + `destroy()`)
  - `backend/routes/api.php` (`Route::delete('body-metrics/{id}', ...)`)
- **Expected Schema & API:**
  - `POST /api/v1/body-metrics` accepts optional `chest_cm`, `waist_cm`, `arm_cm`, `thigh_cm`, `hip_cm` (`nullable|numeric|min:10|max:300`).
  - `DELETE /api/v1/body-metrics/{id}` returns `200 { "data": { "message": "Body metric deleted." } }`.
- **Compatibility & Risk:** Low risk; all new columns are `nullable`, existing rows unaffected.

### Proposal B2 — Profile & User Statistics Aggregation (Required for P10)
- **Problem:** `GET /api/v1/auth/me` does not return `followers_count`, `following_count`, `posts_count`, or aggregated workout statistics (`total_workouts`, `total_reps`, `total_volume_kg`, `weekly_breakdown`), forcing Mobile Profile to use `0` or truncate at `per_page=100` logs and fall back to `45` min.
- **Concrete Fix:**
  1. Include `followers_count`, `following_count`, `posts_count` on `GET /api/v1/auth/me` (from `user_follows` and `community_posts`).
  2. Add `GET /api/v1/auth/stats` (or include `workout_stats` in `/auth/me`) returning real aggregated counts and weekly series from `workout_logs` + `workout_log_sets`.
- **Files to Change:**
  - `backend/app/Http/Controllers/Api/V1/AuthController.php` (`me()`)
  - `backend/routes/api.php` (if adding `GET auth/stats`)
- **Expected Response Addition on `/auth/me`:**
  ```json
  "social_stats": { "followers_count": 3, "following_count": 5, "posts_count": 2 },
  "workout_stats": { "total_workouts": 14, "total_reps": 1240, "total_volume_kg": 18500.0, "total_duration_min": 620 }
  ```
- **Compatibility & Risk:** Zero breaking change (additive JSON keys only).

### Proposal B3 — Community Post Image Support & User Delete Action (Optional for P10)
- **Problem:** `community_posts` table and `CommunityController::store()` have no `media_url` / image upload support (`POST /community/posts` only accepts `content`, `workout_log_id`, `pose_check_session_id`).
- **Concrete Fix:** If photo attachment in Bottom Sheet composer should persist to server, add `media_url` nullable column + authenticated image upload endpoint `POST /api/v1/community/uploads` (reusing validation pattern from `AdminUploadController`). Otherwise, keep Bottom Sheet photo picker disabled/omitted until approved per P10 rule ("Không tự tạo tính năng upload nếu API chưa hỗ trợ").
- **Files to Change:** New migration adding `media_url` to `community_posts`, `CommunityPost.php`, `CommunityController.php`, `routes/api.php`.
- **Compatibility & Risk:** Low risk; nullable column.

### Proposal B4 — Exercises Multi-Filter Query Support & FitnessGoal Enum Alignment (Recommended for P1/P2)
- **Problem:**
  1. `RegisterRequest` and `UpdateProfileRequest` enforce `FitnessGoal` (`lose_weight`, `gain_muscle`, `maintain`), rejecting `gain_strength` used by Mobile `OnboardingGoalActivity` & `EditProfileActivity`.
  2. `ExerciseController::index` only filters single `equipment` and single `muscle_group`, and does not search `secondary_muscles` or `equipment`.
- **Concrete Fix:**
  1. Add `case GAIN_STRENGTH = 'gain_strength';` to `App\Enums\FitnessGoal` (or keep Mobile normalized to `gain_muscle` if Backend unchanged).
  2. Support comma-separated `equipment` & `muscle_groups` (OR within group, AND across groups) + keyword matching across `name`, `equipment`, `muscle_group`, `target_muscle` in `ExerciseController::index`.
- **Files to Change:** `backend/app/Enums/FitnessGoal.php`, `backend/app/Http/Controllers/Api/V1/ExerciseController.php`.
- **Compatibility & Risk:** Backward compatible with single-value query parameters.

### Proposal B5 — Daily Quest XP Awards & Pose Upload UUID Fix (Recommended for P5/P11)
- **Problem:**
  1. `NutritionLogController::store` and `PoseCheckController::realtimeResult` do not award Daily Quest XP via `GamificationService::addXp()`, making `+50 XP` / `+75 XP` quests display-only.
  2. `PoseCheckController::upload` passes `'id' => $sessionId` without `'id'` in `PoseCheckSession::$fillable`, causing queued jobs to fail with `ModelNotFoundException`.
- **Files to Change:** `backend/app/Http/Controllers/Api/V1/NutritionLogController.php`, `PoseCheckController.php`, `backend/app/Models/PoseCheckSession.php`.
- **Compatibility & Risk:** Low risk; fixes broken background job and awards promised XP.

### Proposal B6 — Avatar Unlock Persistence for Level/Streak & Nutrition Missing Entries (Optional for P7/P8)
- **Problem:** `AvatarItemSeeder` has `FITCOIN` items with no earn/purchase API; `nutrition_dataset.json` lacks exact names `Phở tái`, `Ức gà`, `Rau cải`.
- **Concrete Fix:** Optionally add verified entries for `Phở tái`, `Ức gà`, `Rau cải` (sourced from Viện Dinh dưỡng Quốc gia / USDA reference values) to `nutrition_dataset.json` and re-run `FoodDatasetSeeder`, and clarify whether `FITCOIN` items should unlock via level/streak or stay locked until store API exists.
- **Files to Change:** `backend/database/data/nutrition_dataset.json`, `mobile/app/src/main/assets/nutrition_dataset.json`.

---

## 10. Implementation Risks

1. **Multi-Activity State Sync:** Bottom nav switches between independent Activities via `FLAG_ACTIVITY_REORDER_TO_FRONT`; updating routines, meals, or avatar requires `onResume` / `ActivityResult` refresh without triggering excessive network calls.
2. **Dataset Pagination:** `FoodRepository` currently fetches `per_page=500` out of 4,422 foods; P8 must query `/foods?q=...&item_type=...` or paginate cleanly.
3. **Offline / Error Masking:** Several screens (`WorkoutsActivity`, `ActiveWorkoutActivity`, `BodyMetricsActivity`) silently swallow network exceptions and render mock data. Removing mocks means Error + Retry states must be thoughtfully designed.
4. **Password Validation Mismatch:** Mobile `SignUpFragment` checks `>= 6` chars while Laravel `RegisterRequest` requires `min:8`.

---

## 11. Recommended Execution Order & Planned Files per Prompt (P1–P11)

- **P1 (Registration & Input Controls):** `OnboardingInputValidator.kt`, `OnboardingStyleHelper.kt`, `SessionManager.kt`, `OnboardingBirthdayActivity.kt`, `OnboardingWeightActivity.kt`, `OnboardingHeightActivity.kt`, `OnboardingGender/Goal/Experience/Guide/Frequency/WorkoutTime/FocusMuscle/Destination/Equipment/LoadingActivity.kt`, `SignUpFragment.kt`, `activity_onboarding_birthday/weight/height.xml`, `AndroidManifest.xml`, `OnboardingInputValidatorTest.kt`.
- **P2 (Exercise DB & Filters):** `ExerciseFilterHelper.kt`, `AppDomainModels.kt`, `WorkoutsActivity.kt`, `ExercisePickerModalActivity.kt`, `ApiService.kt`, `activity_workouts.xml`, `activity_modal_exercise_picker.xml`.
- **P3 (Workout Library & Empty States):** `WorkoutsActivity.kt`, `SessionManager.kt`, `ApiService.kt`, `activity_workouts.xml`, `strings.xml`.
- **P4 (Workout Builder):** `CreateRoutineActivity.kt`, `ExercisePickerModalActivity.kt`, `activity_create_routine.xml`, `AppDomainModels.kt`.
- **P5 (Weekly Schedule & Workout Detail):** `WorkoutsActivity.kt`, `RoutineDetailActivity.kt`, `ActiveWorkoutActivity.kt`, `WorkoutSummaryModalActivity.kt`, `activity_workouts.xml`, `activity_routine_detail.xml`.
- **P6 (AI Workout Planner):** `AiWorkoutPlannerActivity.kt`, `AppDomainModels.kt`, `activity_ai_workout_planner.xml`.
- **P7 (Avatar & Modular Outfits):** `assets/character3d.html`, `WardrobeModalActivity.kt`, `CharacterViewerActivity.kt`, `DashboardActivity.kt`, `ApiService.kt`, `AppDomainModels.kt`.
- **P8 (Nutrition System):** `BodyMetricsActivity.kt`, `LogMealModalActivity.kt`, `FoodRepository.kt`, `SessionManager.kt`, `AppDomainModels.kt`, `activity_body_metrics.xml`, `dialog_create_combo.xml`, `dialog_combo_detail.xml`.
- **P9 (Body Metrics):** `BodyMetricsActivity.kt`, `LogMetricsModalActivity.kt`, `AppDomainModels.kt`, `ApiService.kt`, `activity_body_metrics.xml`, `activity_modal_log_metrics.xml`. *(Depends on Proposal B1 if circumferences & server delete are approved.)*
- **P10 (Community & Profile):** `CommunityActivity.kt`, `UserProfileActivity.kt`, `EditProfileActivity.kt`, `activity_community.xml`, `activity_user_profile.xml`, new `SheetCommunityPostComposer` layout. *(Partially depends on Proposal B2/B3.)*
- **P11 (Global UX, Navigation & Final QA):** `build.gradle.kts` (`swiperefreshlayout`), `BottomNavHelper.kt`, `SwipeTabNavigationHelper.kt`, `DailyQuestsModalActivity.kt`, `OnboardingLoadingActivity.kt`, all 5 main Activity layouts, `docs/MOBILE_REFACTOR_FINAL_REPORT.md`.
