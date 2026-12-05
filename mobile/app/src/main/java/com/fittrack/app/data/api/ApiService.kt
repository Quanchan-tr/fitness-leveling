package com.fittrack.app.data.api

import com.fittrack.app.data.models.*
import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // ── Authentication ──────────────────────────────────────────
    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/verify-email")
    suspend fun verifyEmail(
        @Body request: VerifyEmailRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/resend-verification")
    suspend fun resendVerification(
        @Body request: ResendVerificationRequest
    ): Response<ApiResponse<SimpleMessageResponse>>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(
        @Body request: ForgotPasswordRequest
    ): Response<ApiResponse<SimpleMessageResponse>>

    @POST("auth/verify-reset-code")
    suspend fun verifyResetCode(
        @Body request: VerifyResetCodeRequest
    ): Response<ApiResponse<VerifyResetCodeResponse>>

    @POST("auth/reset-password")
    suspend fun resetPassword(
        @Body request: ResetPasswordRequest
    ): Response<ApiResponse<SimpleMessageResponse>>

    @GET("auth/me")
    suspend fun getMe(): Response<ApiResponse<UserProfileDto>>

    @GET("auth/stats")
    suspend fun getAuthStats(
        @Query("tz") tz: String = "Asia/Ho_Chi_Minh",
        @Query("weeks") weeks: Int = 12
    ): Response<ApiResponse<AuthStatsData>>

    @PUT("auth/profile")
    suspend fun updateProfile(
        @Body request: com.fittrack.app.data.models.UpdateProfileRequest
    ): Response<ApiResponse<Any>>

    @Multipart
    @POST("auth/avatar")
    suspend fun uploadAvatar(
        @Part file: okhttp3.MultipartBody.Part
    ): Response<ApiResponse<AvatarUploadResponseDto>>

    @POST("auth/change-password")
    suspend fun changePassword(
        @Body request: ChangePasswordRequest
    ): Response<ApiResponse<SimpleMessageResponse>>

    @POST("auth/logout")
    suspend fun logout(): Response<ApiResponse<Map<String, String>>>

    // ── Exercises Catalog ───────────────────────────────────────
    @GET("exercises")
    suspend fun getExercises(
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
        @Query("category") category: String? = null,
        @Query("muscle_groups") muscleGroups: String? = null,
        @Query("equipment") equipment: String? = null,
        @Query("has_pose_check") hasPoseCheck: Boolean? = null,
        @Query("q") q: String? = null
    ): Response<ApiResponse<List<ExerciseDto>>>

    @POST("exercises")
    suspend fun createExercise(
        @Body request: CreateExerciseRequest
    ): Response<ApiResponse<ExerciseDto>>

    // ── Workout Routines & Logs ─────────────────────────────────
    @GET("routines")
    suspend fun getRoutines(): Response<ApiResponse<List<WorkoutRoutineDto>>>

    @GET("routines/{id}")
    suspend fun getRoutineDetail(
        @Path("id") id: String
    ): Response<ApiResponse<WorkoutRoutineDto>>

    @POST("routines/apply-ai-schedule")
    suspend fun applyAiSchedule(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: ApplyAiScheduleRequest
    ): Response<ApiResponse<ApplyAiScheduleData>>

    @POST("routines")
    suspend fun createRoutine(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CreateRoutineRequest
    ): Response<ApiResponse<WorkoutRoutineDto>>

    @PUT("routines/{id}")
    suspend fun updateRoutine(
        @Path("id") id: String,
        @Body request: CreateRoutineRequest
    ): Response<ApiResponse<WorkoutRoutineDto>>

    @DELETE("routines/{id}")
    suspend fun deleteRoutine(
        @Path("id") id: String
    ): Response<ApiResponse<Map<String, Any>>>

    @GET("workout-logs")
    suspend fun getWorkoutLogs(
        @Query("per_page") perPage: Int = 100
    ): Response<ApiResponse<List<WorkoutLogDto>>>

    @POST("workout-logs")
    suspend fun createWorkoutLog(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CreateWorkoutLogRequest
    ): Response<ApiResponse<WorkoutLogDto>>

    @POST("workout-logs/{id}/sets")
    suspend fun addWorkoutSet(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("id") id: String,
        @Body request: com.fittrack.app.data.models.AddWorkoutSetRequest
    ): Response<ApiResponse<com.fittrack.app.data.models.WorkoutLogSetDto>>

    @POST("workout-logs/{id}/complete")
    suspend fun completeWorkoutLog(
        @Path("id") id: String,
        @Body request: CompleteWorkoutLogRequest = CompleteWorkoutLogRequest()
    ): Response<ApiResponse<CompleteWorkoutLogData>>

    // ── Nutrition ───────────────────────────────────────────────
    @GET("foods")
    suspend fun getFoods(
        @Query("per_page") perPage: Int = 50,
        @Query("page") page: Int = 1,
        @Query("category") category: String? = null,
        @Query("item_type") itemType: String? = null,
        @Query("q") query: String? = null
    ): Response<ApiResponse<List<FoodItemDto>>>

    @GET("nutrition-logs")
    suspend fun getNutritionLogs(
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1
    ): Response<ApiResponse<List<NutritionLogDto>>>

    @POST("nutrition-logs")
    suspend fun createNutritionLog(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CreateNutritionLogRequest
    ): Response<ApiResponse<NutritionLogDto>>

    @DELETE("nutrition-logs/{id}")
    suspend fun deleteNutritionLog(
        @Path("id") id: String
    ): Response<ApiResponse<Map<String, Any>>>

    // ── Body Metrics ────────────────────────────────────────────
    @GET("body-metrics")
    suspend fun getBodyMetrics(
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1
    ): Response<ApiResponse<List<BodyMetricDto>>>

    @POST("body-metrics")
    suspend fun createBodyMetric(
        @Body request: CreateBodyMetricRequest
    ): Response<ApiResponse<BodyMetricDto>>

    @DELETE("body-metrics/{id}")
    suspend fun deleteBodyMetric(
        @Path("id") id: String
    ): Response<ApiResponse<Map<String, Any>>>

    // ── Community ───────────────────────────────────────────────
    @GET("community/posts")
    suspend fun getCommunityPosts(
        @Query("per_page") perPage: Int = 50,
        @Query("page") page: Int = 1
    ): Response<ApiResponse<List<CommunityPostDto>>>

    @POST("community/posts")
    suspend fun createCommunityPost(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: CreatePostRequest
    ): Response<ApiResponse<CommunityPostDto>>

    @Multipart
    @POST("community/media")
    suspend fun uploadCommunityMedia(
        @Part file: okhttp3.MultipartBody.Part
    ): Response<ApiResponse<CommunityMediaUploadDto>>

    @POST("community/posts/{id}/like")
    suspend fun togglePostLike(
        @Path("id") id: String
    ): Response<ApiResponse<Map<String, Any>>>

    @GET("community/posts/{id}/likes")
    suspend fun getPostLikes(
        @Path("id") id: String,
        @Query("q") query: String? = null
    ): Response<ApiResponse<List<PostLikeUserDto>>>

    @GET("community/posts/{id}/comments")
    suspend fun getPostComments(
        @Path("id") id: String
    ): Response<ApiResponse<List<PostCommentDto>>>

    @POST("community/posts/{id}/comments")
    suspend fun addPostComment(
        @Path("id") id: String,
        @Body request: CreateCommentRequest
    ): Response<ApiResponse<PostCommentDto>>

    @POST("community/comments/{id}/like")
    suspend fun toggleCommentLike(
        @Path("id") id: String
    ): Response<ApiResponse<CommentLikeToggleDto>>

    @GET("community/suggested-athletes")
    suspend fun getSuggestedAthletes(
        @Query("limit") limit: Int = 8
    ): Response<ApiResponse<List<SuggestedAthleteDto>>>

    @POST("community/users/{id}/follow")
    suspend fun toggleFollowUser(
        @Path("id") id: String
    ): Response<ApiResponse<FollowToggleResponse>>

    @DELETE("community/posts/{id}")
    suspend fun deleteCommunityPost(
        @Path("id") id: String
    ): Response<ApiResponse<Map<String, Any>>>

    // ── 3D Avatar & Wardrobe ────────────────────────────────────
    @GET("avatar")
    suspend fun getAvatarConfig(): Response<ApiResponse<AvatarData>>

    @POST("avatar/equip")
    suspend fun equipAvatarItem(
        @Body request: EquipAvatarRequest
    ): Response<ApiResponse<AvatarEquipResponseData>>

    // ── AI Workout Planner ──────────────────────────────
    @POST("ai/exercise-plan")
    suspend fun generateExercisePlan(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: com.fittrack.app.data.models.GenerateAiPlanRequest
    ): Response<ApiResponse<Any>>

    @POST("ai/exercise-plan/async")
    suspend fun startExercisePlanAsync(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: com.fittrack.app.data.models.GenerateAiPlanRequest
    ): Response<ApiResponse<com.fittrack.app.data.models.AiPlanJobDto>>

    @GET("ai/exercise-plan/latest")
    suspend fun getLatestExercisePlan(): Response<ApiResponse<com.fittrack.app.data.models.AiPlanJobDto>>

    // ── Pose Check ─────────────────────────────────────────────
    @GET("pose-check/sessions")
    suspend fun getPoseSessions(): Response<ApiResponse<List<PoseSessionDto>>>

    @GET("pose-check/sessions/{id}")
    suspend fun getPoseSessionDetail(
        @Path("id") sessionId: String
    ): Response<ApiResponse<PoseSessionDto>>

    @POST("pose-check/realtime/result")
    suspend fun submitPoseRealtimeResult(
        @Body request: PoseRealtimeResultRequest
    ): Response<ApiResponse<PoseSessionDto>>

    @Multipart
    @POST("pose-check/upload")
    suspend fun uploadPoseVideo(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Part("exercise_id") exerciseId: okhttp3.RequestBody,
        @Part video: okhttp3.MultipartBody.Part
    ): Response<ApiResponse<PoseUploadResponseDto>>

    // ── Admin Console ──────────────────────────────────────────
    @GET("admin/stats")
    suspend fun getAdminStats(
        @Query("range") range: String = "30d"
    ): Response<ApiResponse<AdminStatsDto>>

    @Multipart
    @POST("admin/uploads")
    suspend fun uploadAdminMedia(
        @Part file: okhttp3.MultipartBody.Part,
        @Part("folder") folder: okhttp3.RequestBody
    ): Response<ApiResponse<AdminUploadResultDto>>

    @GET("admin/users")
    suspend fun getAdminUsers(
        @Query("q") q: String? = null,
        @Query("role") role: String? = null,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminUserDto>>>

    @POST("admin/users")
    suspend fun createAdminUser(
        @Body request: AdminCreateUserRequest
    ): Response<ApiResponse<AdminUserDto>>

    @PUT("admin/users/{id}")
    suspend fun updateAdminUser(
        @Path("id") id: String,
        @Body request: AdminUpdateUserRequest
    ): Response<ApiResponse<AdminUserDto>>

    @POST("admin/users/{id}/toggle-ban")
    suspend fun toggleBanAdminUser(
        @Path("id") id: String
    ): Response<ApiResponse<AdminUserDto>>

    @DELETE("admin/users/{id}")
    suspend fun deleteAdminUser(
        @Path("id") id: String
    ): Response<ApiResponse<AdminDeleteResultDto>>

    @POST("admin/users/{id}/restore")
    suspend fun restoreAdminUser(
        @Path("id") id: String
    ): Response<ApiResponse<AdminUserDto>>

    @GET("admin/exercises")
    suspend fun getAdminExercises(
        @Query("q") q: String? = null,
        @Query("status") status: String? = null,
        @Query("trashed") trashed: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminExerciseDto>>>

    @POST("admin/exercises")
    suspend fun createAdminExercise(
        @Body request: AdminUpsertExerciseRequest
    ): Response<ApiResponse<AdminExerciseDto>>

    @PUT("admin/exercises/{id}")
    suspend fun updateAdminExercise(
        @Path("id") id: String,
        @Body request: AdminUpsertExerciseRequest
    ): Response<ApiResponse<AdminExerciseDto>>

    @DELETE("admin/exercises/{id}")
    suspend fun deleteAdminExercise(
        @Path("id") id: String
    ): Response<ApiResponse<AdminDeleteResultDto>>

    @POST("admin/exercises/{id}/restore")
    suspend fun restoreAdminExercise(
        @Path("id") id: String
    ): Response<ApiResponse<AdminExerciseDto>>

    @GET("admin/exercise-reports")
    suspend fun getAdminExerciseReports(
        @Query("status") status: String = "pending",
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminExerciseReportDto>>>

    @PATCH("admin/exercise-reports/{id}")
    suspend fun resolveAdminExerciseReport(
        @Path("id") id: String,
        @Body request: AdminResolveReportRequest
    ): Response<ApiResponse<AdminExerciseReportDto>>

    @GET("admin/foods")
    suspend fun getAdminFoods(
        @Query("q") q: String? = null,
        @Query("item_type") itemType: String? = null,
        @Query("trashed") trashed: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminFoodDto>>>

    @POST("admin/foods")
    suspend fun createAdminFood(
        @Body request: AdminUpsertFoodRequest
    ): Response<ApiResponse<AdminFoodDto>>

    @PUT("admin/foods/{id}")
    suspend fun updateAdminFood(
        @Path("id") id: String,
        @Body request: AdminUpsertFoodRequest
    ): Response<ApiResponse<AdminFoodDto>>

    @DELETE("admin/foods/{id}")
    suspend fun deleteAdminFood(
        @Path("id") id: String
    ): Response<ApiResponse<AdminDeleteResultDto>>

    @POST("admin/foods/{id}/restore")
    suspend fun restoreAdminFood(
        @Path("id") id: String
    ): Response<ApiResponse<AdminFoodDto>>

    @GET("admin/community/posts")
    suspend fun getAdminCommunityPosts(
        @Query("q") q: String? = null,
        @Query("trashed") trashed: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminCommunityPostDto>>>

    @DELETE("admin/community/posts/{id}")
    suspend fun deleteAdminCommunityPost(
        @Path("id") id: String
    ): Response<ApiResponse<AdminDeleteResultDto>>

    @POST("admin/community/posts/{id}/restore")
    suspend fun restoreAdminCommunityPost(
        @Path("id") id: String
    ): Response<ApiResponse<AdminCommunityPostDto>>

    @GET("admin/community/comments")
    suspend fun getAdminCommunityComments(
        @Query("q") q: String? = null,
        @Query("trashed") trashed: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<ApiResponse<List<AdminCommunityCommentDto>>>

    @DELETE("admin/community/comments/{id}")
    suspend fun deleteAdminCommunityComment(
        @Path("id") id: String
    ): Response<ApiResponse<AdminDeleteResultDto>>

    @POST("admin/community/comments/{id}/restore")
    suspend fun restoreAdminCommunityComment(
        @Path("id") id: String
    ): Response<ApiResponse<AdminCommunityCommentDto>>
}

