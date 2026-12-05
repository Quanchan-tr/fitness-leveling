package com.fittrack.app

import com.fittrack.app.data.models.AddWorkoutSetRequest
import com.fittrack.app.data.models.ApiResponse
import com.fittrack.app.data.models.AuthData
import com.fittrack.app.data.models.CommentLikeToggleDto
import com.fittrack.app.data.models.CommunityMediaUploadDto
import com.fittrack.app.data.models.CommunityPostDto
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.LoginRequest
import com.fittrack.app.data.models.PostCommentDto
import com.fittrack.app.data.models.PostLikeUserDto
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.UserProfileDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkSerializationTest {

    private val gson = Gson()

    @Test
    fun testLoginRequestSerialization() {
        val req = LoginRequest(email = "demo@fitnessleveling.test", password = "password123")
        val json = gson.toJson(req)
        assertTrue(json.contains("\"email\":\"demo@fitnessleveling.test\""))
        assertTrue(json.contains("\"password\":\"password123\""))
    }

    @Test
    fun testAuthApiResponseDeserialization() {
        val rawJson = """
            {
                "data": {
                    "user": {
                        "id": "11111111-1111-1111-1111-111111111111",
                        "name": "Demo Athlete (Lv.50)",
                        "email": "demo@fitnessleveling.test",
                        "level": 50,
                        "xp": 450,
                        "current_streak": 17
                    },
                    "token": "1|sanctum_token_sample"
                }
            }
        """.trimIndent()

        val type = object : TypeToken<ApiResponse<AuthData>>() {}.type
        val response: ApiResponse<AuthData> = gson.fromJson(rawJson, type)

        assertNotNull(response.data)
        assertEquals("1|sanctum_token_sample", response.data!!.token)
        assertEquals("Demo Athlete (Lv.50)", response.data!!.user.name)
        assertEquals(50, response.data!!.user.level)
        assertEquals(17, response.data!!.user.currentStreak)
    }

    @Test
    fun testUserProfileGamificationDeserialization() {
        val rawJson = """
            {
                "data": {
                    "id": "11111111-1111-1111-1111-111111111111",
                    "name": "Hunter Jin-Woo",
                    "email": "jinwoo@fitapp.test",
                    "gamification": {
                        "level": 18,
                        "xp": 350,
                        "current_streak": 14,
                        "stats": {
                            "strength": 45,
                            "stamina": 38,
                            "agility": 42
                        },
                        "daily_quests": [
                            {
                                "id": "q-1",
                                "title": "Hoàn thành 1 buổi tập",
                                "xp_reward": 100,
                                "completed": true
                            }
                        ]
                    }
                }
            }
        """.trimIndent()

        val type = object : TypeToken<ApiResponse<UserProfileDto>>() {}.type
        val response: ApiResponse<UserProfileDto> = gson.fromJson(rawJson, type)

        assertNotNull(response.data)
        val profile = response.data!!
        assertEquals("Hunter Jin-Woo", profile.name)
        assertNotNull(profile.gamification)
        assertEquals(18, profile.gamification!!.level)
        assertEquals(45, profile.gamification!!.stats?.strength)
        assertEquals(1, profile.gamification!!.dailyQuests.size)
        assertEquals("Hoàn thành 1 buổi tập", profile.gamification!!.dailyQuests[0].title)
    }

    @Test
    fun testDefaultBaseUrlFormat() {
        assertEquals("https://myfittrack.io.vn/api/v1/", SessionManager.DEFAULT_BASE_URL)
    }

    @Test
    fun testWorkoutLogDtoWithSetsDeserialization() {
        val rawJson = """
            {
                "data": [
                    {
                        "id": "log-1",
                        "user_id": "u-1",
                        "log_date": "2026-11-12",
                        "sets": [
                            {
                                "id": "s-1",
                                "exercise_id": "ex-1",
                                "set_number": 1,
                                "reps": 10,
                                "weight_kg": 75.0,
                                "duration_sec": 60
                            },
                            {
                                "id": "s-2",
                                "exercise_id": "ex-1",
                                "set_number": 2,
                                "reps": 8,
                                "weight_kg": 80.0,
                                "duration_sec": 75
                            }
                        ]
                    }
                ]
            }
        """.trimIndent()

        val type = object : TypeToken<ApiResponse<List<com.fittrack.app.data.models.WorkoutLogDto>>>() {}.type
        val res: ApiResponse<List<com.fittrack.app.data.models.WorkoutLogDto>> = gson.fromJson(rawJson, type)

        assertNotNull(res.data)
        assertEquals(1, res.data!!.size)
        val sets = res.data!![0].sets
        assertNotNull(sets)
        assertEquals(2, sets!!.size)
        assertEquals(10, sets[0].reps)
        assertEquals(75.0, sets[0].weightKg ?: 0.0, 0.01)
        assertEquals(1390.0, (sets[0].weightKg!! * sets[0].reps) + (sets[1].weightKg!! * sets[1].reps), 0.01)
    }

    @Test
    fun testExerciseDtoWithInstructionsDeserialization() {
        val rawJson = """
            {
                "data": {
                    "id": "0025",
                    "name": "Barbell Bench Press",
                    "target_muscle": "Chest",
                    "instructions": [
                        "Nằm thẳng lưng trên ghế phẳng",
                        "Hạ đòn tạ xuống ngực giữa",
                        "Đẩy thanh đòn lên dứt khoát"
                    ]
                }
            }
        """.trimIndent()

        val type = object : TypeToken<ApiResponse<com.fittrack.app.data.models.ExerciseDto>>() {}.type
        val res: ApiResponse<com.fittrack.app.data.models.ExerciseDto> = gson.fromJson(rawJson, type)

        assertNotNull(res.data)
        val ex = res.data!!
        assertEquals("Barbell Bench Press", ex.name)
        assertEquals(3, ex.instructions.size)
        assertEquals("Nằm thẳng lưng trên ghế phẳng", ex.instructions[0])
    }

    @Test
    fun testExerciseDtoWithJsonObjectInstructionsDeserialization() {
        val rawJson = """
            {
                "data": {
                    "id": "0001",
                    "name": "3/4 sit-up",
                    "description": "Nằm ngửa gập đầu gối. Siết cơ bụng nâng người lên 45 độ.",
                    "instructions": {
                        "vi": "Nằm ngửa gập đầu gối. Siết cơ bụng nâng người lên 45 độ.",
                        "en": "Lie flat on your back with knees bent. Engage your abs."
                    }
                }
            }
        """.trimIndent()

        val type = object : TypeToken<ApiResponse<com.fittrack.app.data.models.ExerciseDto>>() {}.type
        val res: ApiResponse<com.fittrack.app.data.models.ExerciseDto> = gson.fromJson(rawJson, type)

        assertNotNull(res.data)
        val ex = res.data!!
        assertEquals("3/4 sit-up", ex.name)
        assertTrue(ex.instructions.isNotEmpty())
        assertEquals("Nằm ngửa gập đầu gối.", ex.instructions[0])
    }

    @Test
    fun testCreateRoutineRequestAndExtractRoutineExercisesContract() {
        val req = CreateRoutineRequest(
            title = "Push Day",
            scheduleDays = listOf("monday", "thursday"),
            routineData = mapOf(
                "exercises" to listOf(
                    RoutineExerciseLocal(exerciseId = "ex-1", name = "Bench Press", setsCount = 4, reps = 8, weightKg = 60f)
                )
            )
        )
        val reqJson = gson.toJson(req)
        assertTrue(reqJson.contains("\"routine_data\""))
        assertTrue(reqJson.contains("\"schedule_days\":[\"monday\",\"thursday\"]"))

        val mobileParsed = extractRoutineExercises(req.routineData)
        assertEquals(1, mobileParsed.size)
        assertEquals("Bench Press", mobileParsed[0].name)
        assertEquals(4, mobileParsed[0].setsCount)

        val aiData: Map<String, Any> = gson.fromJson(
            """
            {
              "sessions": [
                { "is_rest": true, "exercises": [] },
                {
                  "is_rest": false,
                  "exercises": [
                    { "exercise_id": "ex-sq", "name": "Squat", "sets": 3, "reps": "10-12", "rest_seconds": 90 }
                  ]
                }
              ]
            }
            """.trimIndent(),
            object : TypeToken<Map<String, Any>>() {}.type
        )
        val aiParsed = extractRoutineExercises(aiData)
        assertEquals(1, aiParsed.size)
        assertEquals("Squat", aiParsed[0].name)
        assertEquals(3, aiParsed[0].setsCount)
        assertEquals(10, aiParsed[0].reps)

        val webData: Map<String, Any> = gson.fromJson(
            """
            {
              "exercises": [
                {
                  "exercise": { "id": "ex-pu", "name": "Push-up", "equipment": "bodyweight" },
                  "sets": [ { "setNumber": 1, "weightKg": 0, "reps": 15 }, { "setNumber": 2, "weightKg": 0, "reps": 15 } ]
                }
              ]
            }
            """.trimIndent(),
            object : TypeToken<Map<String, Any>>() {}.type
        )
        val webParsed = extractRoutineExercises(webData)
        assertEquals(1, webParsed.size)
        assertEquals("Push-up", webParsed[0].name)
        assertEquals(2, webParsed[0].setsCount)
        assertEquals(15, webParsed[0].reps)
    }

    @Test
    fun testAddWorkoutSetAndCommunityPostAuthorDisplay() {
        val setReq = AddWorkoutSetRequest(
            exerciseId = "ex-1",
            setNumber = 2,
            reps = 10,
            weightKg = 62.5
        )
        val setJson = gson.toJson(setReq)
        assertTrue(setJson.contains("\"exercise_id\":\"ex-1\""))
        assertTrue(setJson.contains("\"set_number\":2"))
        assertTrue(setJson.contains("\"weight_kg\":62.5"))

        val postJson = """
            {
                "id": "p-1",
                "user_id": "u-1",
                "content": "PR mới hôm nay",
                "user": { "id": "u-1", "name": "Minh Anh", "level": 12 }
            }
        """.trimIndent()
        val post = gson.fromJson(postJson, CommunityPostDto::class.java)
        assertEquals("Minh Anh", post.displayAuthor)
        assertEquals(0, post.safePreviewComments.size)
        assertEquals(false, post.isVideoMedia)
    }

    @Test
    fun testPhase3CommunityDtosDeserialization() {
        val feedJson = """
            {
                "id": "p-9",
                "user_id": "u-1",
                "content": "Tập lưng xô",
                "media_url": "https://myfittrack.io.vn/api/v1/media/community/clip.mp4",
                "media_type": "video",
                "likes_count": 5,
                "comments_count": 3,
                "is_liked": true,
                "preview_comments": [
                    {
                        "id": "c-1",
                        "post_id": "p-9",
                        "parent_id": null,
                        "content": "Quá chất!",
                        "likes_count": 2,
                        "is_liked": true,
                        "user": { "id": "u-2", "name": "Hùng", "level": 9 }
                    }
                ]
            }
        """.trimIndent()
        val post = gson.fromJson(feedJson, CommunityPostDto::class.java)
        assertTrue(post.isVideoMedia)
        assertEquals(1, post.safePreviewComments.size)
        assertEquals("Quá chất!", post.safePreviewComments[0].content)
        assertEquals(2, post.safePreviewComments[0].likesCount)
        assertTrue(post.safePreviewComments[0].isLiked)

        val replyJson = """
            {
                "id": "c-2",
                "post_id": "p-9",
                "parent_id": "c-1",
                "content": "Cảm ơn bạn!",
                "likes_count": 0,
                "is_liked": false
            }
        """.trimIndent()
        val reply = gson.fromJson(replyJson, PostCommentDto::class.java)
        assertEquals("c-1", reply.parentId)

        val likeUserJson = """
            { "id": "u-3", "name": "Lan Anh", "level": 14, "is_following": true, "is_self": false }
        """.trimIndent()
        val likeUser = gson.fromJson(likeUserJson, PostLikeUserDto::class.java)
        assertEquals("Lan Anh", likeUser.name)
        assertTrue(likeUser.isFollowing)

        val uploadJson = """
            { "url": "https://myfittrack.io.vn/api/v1/media/community/a.jpg", "media_type": "image" }
        """.trimIndent()
        val uploadDto = gson.fromJson(uploadJson, CommunityMediaUploadDto::class.java)
        assertEquals("image", uploadDto.mediaType)

        val commentLikeJson = """
            { "comment_id": "c-1", "liked": true, "likes_count": 3 }
        """.trimIndent()
        val commentLike = gson.fromJson(commentLikeJson, CommentLikeToggleDto::class.java)
        assertEquals(3, commentLike.likesCount)
        assertTrue(commentLike.liked)
    }
}

