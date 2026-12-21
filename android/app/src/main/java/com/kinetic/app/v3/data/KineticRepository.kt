package com.kinetic.app.v3.data

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kinetic.app.data.local.AppDatabase
import com.kinetic.app.data.local.DateUtils
import com.kinetic.app.data.local.KineticDao
import com.kinetic.app.data.local.SeedCatalogLoader
import com.kinetic.app.data.local.entity.BodyMetricEntity
import com.kinetic.app.data.local.entity.FoodLogEntity
import com.kinetic.app.data.local.entity.PlaylistEntity
import com.kinetic.app.data.local.entity.PlaylistItemEntity
import com.kinetic.app.data.local.entity.ScheduleEventEntity
import com.kinetic.app.data.local.entity.UserProfileEntity
import com.kinetic.app.data.local.entity.WaterLogEntity
import com.kinetic.app.data.local.entity.WorkoutSetLogEntity
import com.kinetic.app.data.prefs.TokenStore
import com.kinetic.app.data.remote.ApiClient
import com.kinetic.app.data.remote.KineticApiService
import com.kinetic.app.domain.MacroCalculator
import com.kinetic.app.reminders.AlarmScheduler
import com.kinetic.app.widget.WidgetRefresher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.util.Calendar
import java.util.UUID
import kotlin.math.roundToInt

data class ApiErrorInfo(val code: String, val message: String)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val code: String, val message: String) : ApiResult<Nothing>()
}

data class AuthPayload(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val isVerified: Boolean,
    val onboardingDone: Boolean,
    val verificationRequired: Boolean,
    val emailDelivered: Boolean,
)

data class TodaySnapshot(
    val profile: UserProfileEntity,
    val caloriesConsumed: Int,
    val proteinConsumed: Int,
    val carbsConsumed: Int,
    val fatConsumed: Int,
    val waterMl: Int,
    val streakDays: Int,
    val foodLogs: List<FoodLogEntity>,
    val scheduleEvents: List<ScheduleEventEntity>,
    val featuredPlaylist: PlaylistEntity?,
    val featuredCoverUrl: String,
    val featuredItemCount: Int,
)

data class PlaylistCardData(
    val playlist: PlaylistEntity,
    val itemCount: Int,
    val coverUrl: String,
    val previewSubtitle: String,
)

data class CoachMealSuggestion(
    val mealSlot: String,
    val title: String,
    val scheduledTime: String,
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val ingredients: List<String>,
    val recipeSteps: List<String>,
)

data class CoachAskCard(
    val type: String,
    val title: String,
    val subtitle: String,
)

data class CoachWorkoutExercise(
    val exerciseId: String,
    val name: String,
    val sets: Int,
    val repsRange: String,
    val restSeconds: Int,
    val imageUrl: String = "",
)

data class CoachWorkoutAction(
    val title: String,
    val description: String,
    val exercises: List<CoachWorkoutExercise>,
)

data class CoachMealPlanAction(
    val title: String,
    val meals: List<CoachMealSuggestion>,
)

data class CoachAskResult(
    val summary: String,
    val cards: List<CoachAskCard>,
    val disclaimer: String,
    val workoutPlaylist: CoachWorkoutAction? = null,
    val mealPlan: CoachMealPlanAction? = null,
    val restaurants: List<RestaurantSpot> = emptyList(),
    val suggestedFollowUps: List<String> = emptyList(),
)

data class CoachChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val workoutPlaylist: CoachWorkoutAction? = null,
    val mealPlan: CoachMealPlanAction? = null,
    val restaurants: List<RestaurantSpot> = emptyList(),
    val followUps: List<String> = emptyList(),
    val cards: List<CoachAskCard> = emptyList(),
    val savedWorkoutPlaylistId: String? = null,
    val savedMealPlaylistId: String? = null,
    val loggedMealTitles: Set<String> = emptySet(),
    val savedRestaurantNames: Set<String> = emptySet(),
)

data class RestaurantSpot(
    val name: String,
    val area: String,
    val recommendedOrder: String,
    val estimatedCalories: Int,
    val estimatedProteinG: Int,
    val priceTier: String,
    val mapsUrl: String,
    val verifiedFromMap: Boolean,
)

data class ParsedMealItem(
    val name: String,
    val grams: Double,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
)

data class WeeklyCheckinResult(
    val summary: String,
    val calorieDelta: Int,
    val suggestedCalories: Int,
    val actionItems: List<String>,
)

data class ProgressSnapshot(
    val profile: UserProfileEntity,
    val metrics: List<BodyMetricEntity>,
    val last7DaysCalories: List<Pair<String, Int>>,
    val workoutsCount: Int,
    val totalVolumeKg: Double,
)

open class KineticRepository(
    private val context: Context,
    val tokenStore: TokenStore = TokenStore(context),
    val api: KineticApiService = ApiClient.getService(context),
    private val daoProvider: () -> KineticDao = { AppDatabase.getInstance(context).kineticDao() },
) {
    private val dao: KineticDao get() = daoProvider()

    fun parseApiError(response: Response<*>): ApiErrorInfo {
        val raw = try { response.errorBody()?.string() } catch (_: Exception) { null }
        if (!raw.isNullOrBlank()) {
            try {
                val root = JsonParser.parseString(raw).asJsonObject
                val errObj = root.getAsJsonObject("error")
                if (errObj != null) {
                    val code = errObj.stringOr("code", "HTTP_${response.code()}")
                    val msg = errObj.stringOr("message", "Request failed (${response.code()})")
                    return ApiErrorInfo(code, msg)
                }
                val msg = root.stringOr("message", "")
                if (msg.isNotBlank()) return ApiErrorInfo("HTTP_${response.code()}", msg)
            } catch (_: Exception) {}
        }
        return ApiErrorInfo("HTTP_${response.code()}", "Request failed (${response.code()})")
    }

    private fun parseAuthResponse(body: JsonObject): AuthPayload {
        val userObj = body.getAsJsonObject("user")
        val isVerified = userObj?.boolOr("isVerified", true) ?: body.boolOr("isVerified", true)
        val onboardingDone = userObj?.boolOr("onboardingDone", false)
            ?: body.boolOr("onboardingDone", false)
        return AuthPayload(
            accessToken = body.stringOr("accessToken", ""),
            refreshToken = body.stringOr("refreshToken", ""),
            userId = userObj?.stringOr("id", "") ?: body.stringOr("userId", ""),
            email = userObj?.stringOr("email", "") ?: body.stringOr("email", ""),
            isVerified = isVerified,
            onboardingDone = onboardingDone,
            verificationRequired = body.boolOr("verificationRequired", !isVerified),
            emailDelivered = body.boolOr("emailDelivered", false),
        )
    }

    // --- Auth APIs ---

    suspend fun register(name: String, email: String, password: String): ApiResult<AuthPayload> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply {
                    addProperty("name", name.trim())
                    addProperty("email", email.trim().lowercase())
                    addProperty("password", password)
                }
                val res = api.register(payload).execute()
                if (res.isSuccessful && res.body() != null) {
                    ApiResult.Success(parseAuthResponse(res.body()!!))
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun login(email: String, password: String): ApiResult<AuthPayload> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply {
                    addProperty("email", email.trim().lowercase())
                    addProperty("password", password)
                }
                val res = api.login(payload).execute()
                if (res.isSuccessful && res.body() != null) {
                    ApiResult.Success(parseAuthResponse(res.body()!!))
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun verifyOtp(email: String, code: String): ApiResult<AuthPayload> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply {
                    addProperty("email", email.trim().lowercase())
                    addProperty("code", code.trim())
                }
                val res = api.verifyOtp(payload).execute()
                if (res.isSuccessful && res.body() != null) {
                    ApiResult.Success(parseAuthResponse(res.body()!!))
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun resendOtp(email: String): ApiResult<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply { addProperty("email", email.trim().lowercase()) }
                val res = api.resendOtp(payload).execute()
                if (res.isSuccessful) {
                    ApiResult.Success(true)
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun exchangeGoogleCode(code: String): ApiResult<AuthPayload> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply { addProperty("code", code.trim()) }
                val res = api.exchangeGoogleCode(payload).execute()
                if (res.isSuccessful && res.body() != null) {
                    ApiResult.Success(parseAuthResponse(res.body()!!))
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun forgotPassword(email: String): ApiResult<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply { addProperty("email", email.trim().lowercase()) }
                val res = api.forgotPassword(payload).execute()
                if (res.isSuccessful) ApiResult.Success(true)
                else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun resetPassword(email: String, code: String, newPassword: String): ApiResult<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JsonObject().apply {
                    addProperty("email", email.trim().lowercase())
                    addProperty("code", code.trim())
                    addProperty("newPassword", newPassword)
                }
                val res = api.resetPassword(payload).execute()
                if (res.isSuccessful) ApiResult.Success(true)
                else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    suspend fun logoutRemote() = withContext(Dispatchers.IO) {
        try { api.logout().execute() } catch (_: Exception) {}
        tokenStore.clearSession()
    }

    suspend fun deleteAccountRemote(): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        try {
            val res = api.deleteAccount().execute()
            if (res.isSuccessful) {
                tokenStore.clearSession()
                ApiResult.Success(true)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    // --- Profile & Onboarding ---

    suspend fun pullProfileFromCloudIfExists(): UserProfileEntity? = withContext(Dispatchers.IO) {
        try {
            val res = api.getProfile().execute()
            if (res.isSuccessful && res.body() != null) {
                val j = res.body()!!
                val p = UserProfileEntity().apply {
                    id = tokenStore.userId.ifBlank { "user" }
                    name = j.stringOr("name", "")
                    gender = j.stringOr("gender", "MALE")
                    birthYear = j.intOr("birthYear", 1998)
                    heightCm = j.doubleOr("heightCm", 176.0)
                    weightKg = j.doubleOr("weightKg", 76.0)
                    activityLevel = j.stringOr("activityLevel", "MODERATE")
                    goal = j.stringOr("goal", "MAINTAIN")
                    dailyCalories = j.intOr("dailyCalories", 2200)
                    dailyProteinG = j.intOr("dailyProteinG", 150)
                    dailyCarbsG = j.intOr("dailyCarbsG", 240)
                    dailyFatG = j.intOr("dailyFatG", 60)
                    dailyWaterMl = j.intOr("dailyWaterMl", 2700)
                    injuriesCsv = j.stringArrayCsv("injuries")
                    allergiesCsv = j.stringArrayCsv("allergies")
                    onboardingDone = j.boolOr("onboardingDone", false)
                    isGuest = false
                    updatedAt = System.currentTimeMillis()
                }
                dao.upsertProfile(p)
                if (p.onboardingDone) tokenStore.setOnboardingDone(true)
                return@withContext p
            }
        } catch (_: Exception) {}
        null
    }

    suspend fun getOrDefaultProfile(): UserProfileEntity = withContext(Dispatchers.IO) {
        dao.profile ?: UserProfileEntity().apply {
            id = tokenStore.userId.ifBlank { "user" }
            isGuest = false
        }
    }

    suspend fun saveOnboardingProfile(
        name: String,
        gender: MacroCalculator.Gender,
        age: Int,
        weightKg: Double,
        heightCm: Double,
        activity: MacroCalculator.ActivityLevel,
        goal: MacroCalculator.Goal,
        injuries: Set<String>,
        allergies: Set<String>,
        languageCode: String,
    ): UserProfileEntity = withContext(Dispatchers.IO) {
        val targets = MacroCalculator.calculate(gender, age, weightKg, heightCm, activity, goal)
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val profile = UserProfileEntity().apply {
            id = tokenStore.userId.ifBlank { "user" }
            this.name = name.ifBlank { tokenStore.email.substringBefore("@").ifBlank { "Athlete" } }
            this.gender = gender.name
            this.birthYear = (currentYear - age).coerceIn(1935, currentYear - 13)
            this.heightCm = heightCm
            this.weightKg = weightKg
            this.activityLevel = activity.name
            this.goal = goal.name
            this.injuriesCsv = injuries.joinToString(",")
            this.allergiesCsv = allergies.joinToString(",")
            this.dailyCalories = targets.calories
            this.dailyProteinG = targets.proteinG
            this.dailyCarbsG = targets.carbsG
            this.dailyFatG = targets.fatG
            this.dailyWaterMl = targets.waterMl
            this.onboardingDone = true
            this.isGuest = false
            this.updatedAt = System.currentTimeMillis()
        }
        dao.upsertProfile(profile)
        tokenStore.setOnboardingDone(true)

        // Seed initial body metric entry if none logged yet
        if (dao.recentBodyMetrics.isEmpty()) {
            dao.upsertBodyMetric(
                BodyMetricEntity().apply {
                    id = UUID.randomUUID().toString()
                    logDate = DateUtils.today()
                    this.weightKg = weightKg
                    updatedAt = System.currentTimeMillis()
                }
            )
        }

        // Seed one clean starter workout playlist using real 898-catalog exercises if user has none
        if (dao.allPlaylists.isEmpty()) {
            seedStarterWorkoutPlaylist(languageCode)
        }

        // Sync to cloud backend
        try {
            val body = JsonObject().apply {
                addProperty("name", profile.name)
                addProperty("gender", profile.gender)
                addProperty("birthYear", profile.birthYear)
                addProperty("heightCm", profile.heightCm)
                addProperty("weightKg", profile.weightKg)
                addProperty("activityLevel", profile.activityLevel)
                addProperty("goal", profile.goal)
                addProperty("language", if (languageCode == "ar") "ar" else "en")
                add("injuries", JsonArray().apply { injuries.forEach { add(it.uppercase()) } })
                add("allergies", JsonArray().apply { allergies.forEach { add(it.uppercase()) } })
            }
            api.updateProfile(body).execute()
        } catch (_: Exception) {}

        WidgetRefresher.refreshAll(context)
        profile
    }

    private fun seedStarterWorkoutPlaylist(lang: String) {
        val exercises = SeedCatalogLoader.loadExercises(context)
        if (exercises.isEmpty()) return
        val picked = listOf("chest", "lats", "shoulders", "quadriceps", "biceps", "abdominals")
            .mapNotNull { muscle ->
                exercises.firstOrNull { ex ->
                    ex.primaryMuscles?.any { it.equals(muscle, ignoreCase = true) } == true &&
                        !ex.imageUrls.isNullOrEmpty()
                }
            }
            .ifEmpty { exercises.take(6) }

        val now = System.currentTimeMillis()
        val pid = UUID.randomUUID().toString()
        val pl = PlaylistEntity().apply {
            id = pid
            type = "WORKOUT"
            title = if (lang == "ar") "تمرينة شاملة للانطلاق" else "Full-Body Foundation"
            description = if (lang == "ar") "6 تمارين أساسية بصور واضحة لبدء يومك" else "6 foundational movements to kick off your split"
            source = "MANUAL"
            updatedAt = now
        }
        dao.upsertPlaylist(pl)
        val items = picked.mapIndexed { idx, ex ->
            PlaylistItemEntity().apply {
                id = UUID.randomUUID().toString()
                playlistId = pid
                position = idx
                itemType = "EXERCISE"
                exerciseId = ex._id ?: ""
                title = if (lang == "ar" && !ex.nameAr.isNullOrBlank()) ex.nameAr else (ex.nameEn ?: "Exercise")
                subtitle = "${ex.equipment ?: "body only"} • 3 × 10-12"
                imageUrl = ex.imageUrls?.firstOrNull() ?: ""
                sets = 3
                repsRange = "10-12"
                restSeconds = 90
                updatedAt = now
            }
        }
        dao.upsertPlaylistItems(items)
    }

    // --- Today Dashboard ---

    suspend fun loadTodaySnapshot(): TodaySnapshot = withContext(Dispatchers.IO) {
        val today = DateUtils.today()
        val profile = getOrDefaultProfile()
        val foodLogs = dao.getFoodLogsForDate(today)
        val schedule = dao.getScheduleForDate(today)
        val workouts = dao.getPlaylistsByType("WORKOUT")
        val featured = workouts.firstOrNull()
        val featuredItems = if (featured != null) dao.getItemsForPlaylist(featured.id) else emptyList()
        val cover = featuredItems.firstOrNull { !it.imageUrl.isNullOrBlank() }?.imageUrl ?: ""

        TodaySnapshot(
            profile = profile,
            caloriesConsumed = dao.getTotalCaloriesForDate(today),
            proteinConsumed = dao.getTotalProteinForDate(today).roundToInt(),
            carbsConsumed = dao.getTotalCarbsForDate(today).roundToInt(),
            fatConsumed = dao.getTotalFatForDate(today).roundToInt(),
            waterMl = dao.getTotalWaterForDate(today),
            streakDays = maxOf(1, dao.loggedFoodDaysCount),
            foodLogs = foodLogs,
            scheduleEvents = schedule,
            featuredPlaylist = featured,
            featuredCoverUrl = cover,
            featuredItemCount = featuredItems.size,
        )
    }

    suspend fun addWater(amountMl: Int) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.upsertWaterLog(
            WaterLogEntity().apply {
                id = UUID.randomUUID().toString()
                logDate = DateUtils.today()
                this.amountMl = amountMl
                loggedAt = now
                updatedAt = now
            }
        )
        WidgetRefresher.refreshAll(context)
    }

    suspend fun logFood(
        mealSlot: String,
        name: String,
        grams: Double,
        calories: Int,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        isEstimate: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        dao.upsertFoodLog(
            FoodLogEntity().apply {
                id = UUID.randomUUID().toString()
                logDate = DateUtils.today()
                this.mealSlot = mealSlot
                this.foodName = name
                this.grams = grams
                this.calories = calories
                this.proteinG = proteinG
                this.carbsG = carbsG
                this.fatG = fatG
                this.isQuickEstimate = isEstimate
                this.updatedAt = System.currentTimeMillis()
            }
        )
        WidgetRefresher.refreshAll(context)
    }

    suspend fun deleteFoodLog(id: String) = withContext(Dispatchers.IO) {
        dao.deleteFoodLog(id)
        WidgetRefresher.refreshAll(context)
    }

    suspend fun toggleScheduleComplete(id: String, completed: Boolean) = withContext(Dispatchers.IO) {
        dao.setScheduleCompleted(id, completed, System.currentTimeMillis())
        WidgetRefresher.refreshAll(context)
    }

    // --- Nutrition & Foods ---

    suspend fun loadBundledFoods(): List<SeedCatalogLoader.FoodEntry> = withContext(Dispatchers.IO) {
        SeedCatalogLoader.loadArabicFoods(context)
    }

    suspend fun searchRemoteFoods(query: String): List<SeedCatalogLoader.FoodEntry> = withContext(Dispatchers.IO) {
        try {
            val res = api.searchFoods(query, 20).execute()
            if (res.isSuccessful && res.body() != null) {
                val arr = res.body()!!.getAsJsonArray("items") ?: res.body()!!.getAsJsonArray("foods")
                if (arr != null) {
                    return@withContext arr.mapNotNull { el ->
                        val o = el.asJsonObject
                        SeedCatalogLoader.FoodEntry().apply {
                            _id = o.stringOr("_id", UUID.randomUUID().toString())
                            nameEn = o.stringOr("nameEn", o.stringOr("name", ""))
                            nameAr = o.stringOr("nameAr", nameEn)
                            servingSizeG = o.doubleOr("servingSizeG", 100.0)
                            caloriesPer100g = o.doubleOr("caloriesPer100g", 0.0)
                            proteinPer100g = o.doubleOr("proteinPer100g", 0.0)
                            carbsPer100g = o.doubleOr("carbsPer100g", 0.0)
                            fatPer100g = o.doubleOr("fatPer100g", 0.0)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        emptyList()
    }

    suspend fun lookupBarcode(barcode: String): ApiResult<SeedCatalogLoader.FoodEntry> = withContext(Dispatchers.IO) {
        try {
            val res = api.lookupBarcode(barcode.trim()).execute()
            if (res.isSuccessful && res.body() != null) {
                val o = res.body()!!.getAsJsonObject("food") ?: res.body()!!
                val entry = SeedCatalogLoader.FoodEntry().apply {
                    _id = o.stringOr("_id", barcode)
                    nameEn = o.stringOr("nameEn", o.stringOr("name", "Packaged Food"))
                    nameAr = o.stringOr("nameAr", nameEn)
                    servingSizeG = o.doubleOr("servingSizeG", 100.0)
                    caloriesPer100g = o.doubleOr("caloriesPer100g", 0.0)
                    proteinPer100g = o.doubleOr("proteinPer100g", 0.0)
                    carbsPer100g = o.doubleOr("carbsPer100g", 0.0)
                    fatPer100g = o.doubleOr("fatPer100g", 0.0)
                }
                ApiResult.Success(entry)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun estimateMealText(description: String, lang: String): ApiResult<List<ParsedMealItem>> =
        withContext(Dispatchers.IO) {
            try {
                val body = JsonObject().apply {
                    addProperty("description", description.trim())
                    addProperty("lang", if (lang == "ar") "ar" else "en")
                }
                val res = api.estimateMeal(body).execute()
                if (res.isSuccessful && res.body() != null) {
                    val arr = res.body()!!.getAsJsonArray("items") ?: JsonArray()
                    val parsed = arr.map { el ->
                        val o = el.asJsonObject
                        ParsedMealItem(
                            name = o.stringOr("name", "Meal"),
                            grams = o.doubleOr("estimatedGrams", 100.0),
                            calories = o.intOr("calories", 0),
                            proteinG = o.doubleOr("proteinG", 0.0),
                            carbsG = o.doubleOr("carbsG", 0.0),
                            fatG = o.doubleOr("fatG", 0.0),
                        )
                    }
                    ApiResult.Success(parsed)
                } else {
                    val err = parseApiError(res)
                    ApiResult.Error(err.code, err.message)
                }
            } catch (e: Exception) {
                ApiResult.Error("NETWORK", e.message ?: "Network error")
            }
        }

    // --- Playlists & Active Player ---

    suspend fun loadPlaylists(typeFilter: String?): List<PlaylistCardData> = withContext(Dispatchers.IO) {
        val list = if (typeFilter.isNullOrBlank() || typeFilter == "ALL") {
            dao.allPlaylists
        } else {
            dao.getPlaylistsByType(typeFilter)
        }
        list.map { pl ->
            val items = dao.getItemsForPlaylist(pl.id)
            val cover = items.firstOrNull { !it.imageUrl.isNullOrBlank() }?.imageUrl ?: ""
            val preview = items.take(3).joinToString(" · ") { it.title }
            PlaylistCardData(pl, items.size, cover, preview)
        }
    }

    suspend fun getPlaylistDetail(playlistId: String): Pair<PlaylistEntity?, List<PlaylistItemEntity>> =
        withContext(Dispatchers.IO) {
            dao.getPlaylistById(playlistId) to dao.getItemsForPlaylist(playlistId)
        }

    suspend fun createPlaylist(title: String, description: String, type: String): PlaylistEntity =
        withContext(Dispatchers.IO) {
            val pl = PlaylistEntity().apply {
                id = UUID.randomUUID().toString()
                this.type = type
                this.title = title.trim()
                this.description = description.trim()
                this.source = "MANUAL"
                this.updatedAt = System.currentTimeMillis()
            }
            dao.upsertPlaylist(pl)
            pl
        }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        dao.deleteItemsForPlaylist(playlistId)
        dao.deletePlaylist(playlistId)
    }

    suspend fun addExerciseToPlaylist(
        playlistId: String,
        exercise: SeedCatalogLoader.ExerciseEntry,
        lang: String,
    ) = withContext(Dispatchers.IO) {
        val count = dao.getItemCountForPlaylist(playlistId)
        dao.upsertPlaylistItem(
            PlaylistItemEntity().apply {
                id = UUID.randomUUID().toString()
                this.playlistId = playlistId
                position = count
                itemType = "EXERCISE"
                exerciseId = exercise._id ?: ""
                title = if (lang == "ar" && !exercise.nameAr.isNullOrBlank()) exercise.nameAr else (exercise.nameEn ?: "Exercise")
                subtitle = "${exercise.equipment ?: "body only"} • 3 × 10-12"
                imageUrl = exercise.imageUrls?.firstOrNull() ?: ""
                sets = 3
                repsRange = "10-12"
                restSeconds = 90
                updatedAt = System.currentTimeMillis()
            }
        )
    }

    suspend fun removePlaylistItem(itemId: String) = withContext(Dispatchers.IO) {
        dao.deletePlaylistItem(itemId)
    }

    suspend fun sharePlaylist(playlistId: String): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val res = api.sharePlaylist(playlistId).execute()
            if (res.isSuccessful && res.body() != null) {
                val code = res.body()!!.stringOr("shareCode", "")
                val url = res.body()!!.stringOr("shareUrl", "")
                ApiResult.Success(if (url.isNotBlank()) "$code\n$url" else code)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun importSharedPlaylist(shareCode: String): ApiResult<PlaylistEntity> = withContext(Dispatchers.IO) {
        try {
            val res = api.importSharedPlaylist(shareCode.trim()).execute()
            if (res.isSuccessful && res.body() != null) {
                val root = res.body()!!
                val plObj = root.getAsJsonObject("playlist") ?: root
                val itemsArr = root.getAsJsonArray("items") ?: JsonArray()
                val pl = saveRemotePlaylistToRoom(plObj, itemsArr)
                ApiResult.Success(pl)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    private fun saveRemotePlaylistToRoom(plObj: JsonObject, itemsArr: JsonArray): PlaylistEntity {
        val now = System.currentTimeMillis()
        val pid = plObj.stringOr("_id", UUID.randomUUID().toString())
        val pl = PlaylistEntity().apply {
            id = pid
            type = plObj.stringOr("type", "WORKOUT")
            title = plObj.stringOr("title", "Playlist")
            description = plObj.stringOr("description", "")
            source = "COACH"
            updatedAt = now
        }
        dao.upsertPlaylist(pl)
        val entities = mutableListOf<PlaylistItemEntity>()
        itemsArr.forEachIndexed { idx, el ->
            val o = el.asJsonObject
            val payload = o.getAsJsonObject("payload")
            val exId = o.stringOr("exerciseId", "")
            val catalogEx = if (exId.isNotBlank()) SeedCatalogLoader.findExerciseById(context, exId) else null
            val payloadImg = payload?.getAsJsonArray("imageUrls")?.firstOrNull()?.asString
            val img = payloadImg?.ifBlank { null } ?: catalogEx?.imageUrls?.firstOrNull() ?: ""
            val itemType = o.stringOr("itemType", if (pl.type == "MEAL_PLAN") "MEAL" else "EXERCISE")
            val setsVal = payload?.intOr("sets", 3) ?: 3
            val repsVal = payload?.stringOr("repsRange", "8-12") ?: "8-12"
            val restVal = payload?.intOr("restSeconds", 90) ?: 90
            val kcalVal = payload?.intOr("calories", payload?.intOr("estimatedCalories", 0) ?: 0) ?: 0
            val protVal = payload?.doubleOr("proteinG", payload?.doubleOr("estimatedProteinG", 0.0) ?: 0.0) ?: 0.0
            val sub = when (itemType) {
                "MEAL" -> "${payload?.stringOr("mealSlot", "") ?: ""} · $kcalVal kcal · ${protVal.roundToInt()}g P"
                "RESTAURANT" -> payload?.stringOr("recommendedOrder", "") ?: ""
                else -> "$setsVal × $repsVal · ${restVal}s"
            }
            entities.add(
                PlaylistItemEntity().apply {
                    id = o.stringOr("_id", UUID.randomUUID().toString())
                    playlistId = pid
                    position = o.intOr("position", idx)
                    this.itemType = itemType
                    exerciseId = exId
                    title = o.stringOr("title", catalogEx?.nameEn ?: "Item")
                    subtitle = sub.trim(' ', '·')
                    imageUrl = img
                    sets = setsVal
                    repsRange = repsVal
                    restSeconds = restVal
                    mapsUrl = payload?.stringOr("mapsUrl", "") ?: ""
                    estimatedCalories = kcalVal
                    estimatedProteinG = protVal
                    updatedAt = now
                }
            )
        }
        dao.upsertPlaylistItems(entities)
        return pl
    }

    // --- Active Workout Sets & Swap ---

    suspend fun getLatestSetForExercise(exerciseId: String): WorkoutSetLogEntity? = withContext(Dispatchers.IO) {
        if (exerciseId.isBlank()) null else dao.getLatestSetForExercise(exerciseId)
    }

    suspend fun logWorkoutSet(
        sessionId: String,
        exerciseId: String,
        setNumber: Int,
        weightKg: Double,
        reps: Int,
    ): WorkoutSetLogEntity = withContext(Dispatchers.IO) {
        val log = WorkoutSetLogEntity().apply {
            id = UUID.randomUUID().toString()
            this.sessionId = sessionId
            this.exerciseId = exerciseId
            this.setNumber = setNumber
            this.weightKg = weightKg
            this.reps = reps
            completed = true
            loggedAt = System.currentTimeMillis()
        }
        dao.upsertWorkoutSetLog(log)
        log
    }

    suspend fun swapExercise(
        currentItem: PlaylistItemEntity,
        lang: String,
    ): ApiResult<PlaylistItemEntity> = withContext(Dispatchers.IO) {
        val all = SeedCatalogLoader.loadExercises(context)
        try {
            val body = JsonObject().apply {
                addProperty("exerciseId", currentItem.exerciseId.ifBlank { currentItem.title })
                addProperty("reason", "Equipment busy or preference")
                addProperty("lang", if (lang == "ar") "ar" else "en")
            }
            val res = api.swapExercise(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val exObj = res.body()!!.getAsJsonObject("exercise")
                if (exObj != null) {
                    val newId = exObj.stringOr("_id", "")
                    val localMatch = SeedCatalogLoader.findExerciseById(context, newId)
                    val imgs = exObj.getAsJsonArray("imageUrls")
                    val imgUrl = imgs?.firstOrNull()?.asString
                        ?: localMatch?.imageUrls?.firstOrNull()
                        ?: currentItem.imageUrl
                    val newTitle = if (lang == "ar") {
                        exObj.stringOr("nameAr", exObj.stringOr("nameEn", localMatch?.nameAr ?: currentItem.title))
                    } else {
                        exObj.stringOr("nameEn", localMatch?.nameEn ?: currentItem.title)
                    }
                    val updated = PlaylistItemEntity().apply {
                        id = currentItem.id
                        playlistId = currentItem.playlistId
                        position = currentItem.position
                        itemType = currentItem.itemType
                        exerciseId = newId.ifBlank { currentItem.exerciseId }
                        title = newTitle
                        subtitle = currentItem.subtitle
                        imageUrl = imgUrl
                        sets = currentItem.sets
                        repsRange = currentItem.repsRange
                        restSeconds = currentItem.restSeconds
                        updatedAt = System.currentTimeMillis()
                    }
                    dao.upsertPlaylistItem(updated)
                    return@withContext ApiResult.Success(updated)
                }
            }
        } catch (_: Exception) {}

        // Offline deterministic same-muscle fallback
        val currentEx = SeedCatalogLoader.findExerciseById(context, currentItem.exerciseId)
        val primary = currentEx?.primaryMuscles?.firstOrNull()
        val candidate = all.firstOrNull { ex ->
            ex._id != currentItem.exerciseId &&
                (primary == null || ex.primaryMuscles?.contains(primary) == true)
        } ?: all.firstOrNull { it._id != currentItem.exerciseId }

        if (candidate != null) {
            val updated = PlaylistItemEntity().apply {
                id = currentItem.id
                playlistId = currentItem.playlistId
                position = currentItem.position
                itemType = currentItem.itemType
                exerciseId = candidate._id ?: ""
                title = if (lang == "ar" && !candidate.nameAr.isNullOrBlank()) candidate.nameAr else (candidate.nameEn ?: "Exercise")
                subtitle = currentItem.subtitle
                imageUrl = candidate.imageUrls?.firstOrNull() ?: ""
                sets = currentItem.sets
                repsRange = currentItem.repsRange
                restSeconds = currentItem.restSeconds
                updatedAt = System.currentTimeMillis()
            }
            dao.upsertPlaylistItem(updated)
            ApiResult.Success(updated)
        } else {
            ApiResult.Error("SWAP_EMPTY", "No alternative exercise found")
        }
    }

    // --- Library ---

    suspend fun loadAllExercises(): List<SeedCatalogLoader.ExerciseEntry> = withContext(Dispatchers.IO) {
        SeedCatalogLoader.loadExercises(context)
    }

    fun findExerciseById(id: String): SeedCatalogLoader.ExerciseEntry? =
        SeedCatalogLoader.findExerciseById(context, id)

    // --- Coach Endpoints ---

    suspend fun buildWorkoutProgram(
        daysPerWeek: Int,
        equipmentList: List<String>,
        lang: String,
    ): ApiResult<List<PlaylistEntity>> = withContext(Dispatchers.IO) {
        try {
            val profile = getOrDefaultProfile()
            val body = JsonObject().apply {
                addProperty("daysPerWeek", daysPerWeek.coerceIn(1, 6))
                addProperty("goal", profile.goal.ifBlank { "MAINTAIN" })
                addProperty("lang", if (lang == "ar") "ar" else "en")
                addProperty("saveToPlaylists", true)
                add("equipment", JsonArray().apply { equipmentList.forEach { add(it) } })
            }
            val res = api.buildWorkoutPlan(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val arr = res.body()!!.getAsJsonArray("playlists") ?: JsonArray()
                val saved = mutableListOf<PlaylistEntity>()
                arr.forEach { el ->
                    val entry = el.asJsonObject
                    val plObj = entry.getAsJsonObject("playlist")
                    val itemsArr = entry.getAsJsonArray("items") ?: JsonArray()
                    if (plObj != null) {
                        saved.add(saveRemotePlaylistToRoom(plObj, itemsArr))
                    }
                }
                ApiResult.Success(saved)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun buildMealPlan(
        dietType: String,
        lang: String,
    ): ApiResult<Pair<PlaylistEntity, List<CoachMealSuggestion>>> = withContext(Dispatchers.IO) {
        try {
            val profile = getOrDefaultProfile()
            val body = JsonObject().apply {
                addProperty("dailyCalories", profile.dailyCalories.coerceIn(1200, 6000))
                addProperty("dailyProteinG", profile.dailyProteinG.coerceIn(40, 400))
                addProperty("mealsCount", 4)
                addProperty("dietType", dietType)
                addProperty("lang", if (lang == "ar") "ar" else "en")
                addProperty("saveToPlaylists", true)
            }
            val res = api.buildMealPlan(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val wrapper = res.body()!!.getAsJsonObject("playlist")
                val plObj = wrapper?.getAsJsonObject("playlist") ?: JsonObject()
                val itemsArr = wrapper?.getAsJsonArray("items") ?: JsonArray()
                val savedPl = saveRemotePlaylistToRoom(plObj, itemsArr)
                val meals = itemsArr.map { el ->
                    val o = el.asJsonObject
                    val p = o.getAsJsonObject("payload") ?: o
                    CoachMealSuggestion(
                        mealSlot = p.stringOr("mealSlot", "LUNCH"),
                        title = p.stringOr("title", o.stringOr("title", "Meal")),
                        scheduledTime = p.stringOr("scheduledTime", "13:00"),
                        calories = p.intOr("calories", 0),
                        proteinG = p.intOr("proteinG", 0),
                        carbsG = p.intOr("carbsG", 0),
                        fatG = p.intOr("fatG", 0),
                        ingredients = p.stringList("ingredients"),
                        recipeSteps = p.stringList("recipeSteps"),
                    )
                }
                ApiResult.Success(savedPl to meals)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun suggestMeals(
        query: String,
        dietType: String,
        lang: String,
    ): ApiResult<List<CoachMealSuggestion>> = withContext(Dispatchers.IO) {
        try {
            val body = JsonObject().apply {
                if (query.isNotBlank()) addProperty("query", query.trim())
                addProperty("dietType", dietType)
                addProperty("lang", if (lang == "ar") "ar" else "en")
            }
            val res = api.suggestMeals(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val arr = res.body()!!.getAsJsonArray("meals") ?: JsonArray()
                val meals = arr.map { el ->
                    val p = el.asJsonObject
                    CoachMealSuggestion(
                        mealSlot = p.stringOr("mealSlot", "LUNCH"),
                        title = p.stringOr("title", "Meal"),
                        scheduledTime = p.stringOr("scheduledTime", "13:00"),
                        calories = p.intOr("calories", 0),
                        proteinG = p.intOr("proteinG", 0),
                        carbsG = p.intOr("carbsG", 0),
                        fatG = p.intOr("fatG", 0),
                        ingredients = p.stringList("ingredients"),
                        recipeSteps = p.stringList("recipeSteps"),
                    )
                }
                ApiResult.Success(meals)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun askCoach(
        question: String,
        lang: String,
        recentTurns: List<Pair<String, String>> = emptyList(),
    ): ApiResult<CoachAskResult> = withContext(Dispatchers.IO) {
        try {
            val today = DateUtils.today()
            val profile = getOrDefaultProfile()
            val todayLogs = dao.getFoodLogsForDate(today)
            val consumedCal = dao.getTotalCaloriesForDate(today)
            val consumedProt = dao.getTotalProteinForDate(today).roundToInt()
            val consumedCarbs = dao.getTotalCarbsForDate(today).roundToInt()
            val consumedFat = dao.getTotalFatForDate(today).roundToInt()
            val waterMl = dao.getTotalWaterForDate(today)
            val playlists = dao.allPlaylists
            val recentWeights = dao.recentBodyMetrics.take(6).map { it.weightKg }
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val age = (currentYear - profile.birthYear).coerceIn(14, 90)

            val userContext = JsonObject().apply {
                if (profile.name.isNotBlank()) addProperty("name", profile.name)
                addProperty("gender", profile.gender.ifBlank { "MALE" })
                addProperty("age", age)
                if (profile.weightKg >= 25.0) addProperty("weightKg", profile.weightKg)
                if (profile.heightCm >= 100.0) addProperty("heightCm", profile.heightCm)
                addProperty("goal", profile.goal.ifBlank { "MAINTAIN" })
                addProperty("activityLevel", profile.activityLevel.ifBlank { "MODERATE" })
                addProperty("dailyCalories", profile.dailyCalories.coerceIn(1000, 7000))
                addProperty("dailyProteinG", profile.dailyProteinG.coerceIn(30, 450))
                addProperty("dailyCarbsG", profile.dailyCarbsG.coerceIn(0, 900))
                addProperty("dailyFatG", profile.dailyFatG.coerceIn(0, 350))
                addProperty("dailyWaterMl", profile.dailyWaterMl.coerceIn(1000, 8000))
                addProperty("consumedCaloriesToday", consumedCal)
                addProperty("consumedProteinToday", consumedProt)
                addProperty("consumedCarbsToday", consumedCarbs)
                addProperty("consumedFatToday", consumedFat)
                addProperty("waterMlToday", waterMl)
                add("todayMeals", JsonArray().apply {
                    todayLogs.take(15).forEach { add("${it.foodName} (${it.calories} kcal, ${it.proteinG.roundToInt()}g P)") }
                })
                add("injuries", JsonArray().apply {
                    profile.injuriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
                })
                add("allergies", JsonArray().apply {
                    profile.allergiesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
                })
                add("existingPlaylists", JsonArray().apply {
                    playlists.take(10).forEach { add("${it.title} (${it.type})") }
                })
                add("recentWeightsKg", JsonArray().apply {
                    recentWeights.forEach { add(it) }
                })
            }

            val turnsArr = JsonArray().apply {
                recentTurns.takeLast(10).forEach { (role, text) ->
                    add(JsonObject().apply {
                        addProperty("role", role)
                        addProperty("text", text.take(1200))
                    })
                }
            }

            val body = JsonObject().apply {
                addProperty("question", question.trim())
                addProperty("lang", if (lang == "ar") "ar" else "en")
                add("recentTurns", turnsArr)
                add("userContext", userContext)
            }

            val res = api.askCoach(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val j = res.body()!!
                val cardsArr = j.getAsJsonArray("cards") ?: JsonArray()
                val cards = cardsArr.map { el ->
                    val c = el.asJsonObject
                    CoachAskCard(
                        type = c.stringOr("type", "TIP"),
                        title = c.stringOr("title", ""),
                        subtitle = c.stringOr("subtitle", ""),
                    )
                }

                // Parse optional Workout Playlist action & enrich thumbnails from 898 local catalog
                val wpObj = j.get("workoutPlaylist")?.takeIf { it.isJsonObject }?.asJsonObject
                val workoutAction = wpObj?.let { w ->
                    val exArr = w.getAsJsonArray("exercises") ?: JsonArray()
                    val allCatalog = SeedCatalogLoader.loadExercises(context)
                    val parsedEx = exArr.map { el ->
                        val o = el.asJsonObject
                        val exId = o.stringOr("exerciseId", "")
                        val exName = o.stringOr("name", "Exercise")
                        val matched = (if (exId.isNotBlank()) SeedCatalogLoader.findExerciseById(context, exId) else null)
                            ?: allCatalog.firstOrNull { c ->
                                (c.nameEn ?: "").equals(exName, ignoreCase = true) ||
                                    (c.nameAr ?: "").equals(exName, ignoreCase = true) ||
                                    (c.nameEn ?: "").contains(exName, ignoreCase = true) ||
                                    exName.contains(c.nameEn ?: "___", ignoreCase = true)
                            }
                        CoachWorkoutExercise(
                            exerciseId = matched?._id ?: exId,
                            name = exName,
                            sets = o.intOr("sets", 3).coerceIn(1, 10),
                            repsRange = o.stringOr("repsRange", "8-12"),
                            restSeconds = o.intOr("restSeconds", 90).coerceIn(20, 300),
                            imageUrl = o.stringOr("imageUrl", "").ifBlank { matched?.imageUrls?.firstOrNull() ?: "" },
                        )
                    }
                    if (parsedEx.isNotEmpty()) {
                        CoachWorkoutAction(
                            title = w.stringOr("title", "Custom Workout"),
                            description = w.stringOr("description", ""),
                            exercises = parsedEx,
                        )
                    } else null
                }

                // Parse optional Meal Plan action
                val mpObj = j.get("mealPlan")?.takeIf { it.isJsonObject }?.asJsonObject
                val mealPlanAction = mpObj?.let { mp ->
                    val mealsArr = mp.getAsJsonArray("meals") ?: JsonArray()
                    val parsedMeals = mealsArr.map { el ->
                        val p = el.asJsonObject
                        CoachMealSuggestion(
                            mealSlot = p.stringOr("mealSlot", "LUNCH"),
                            title = p.stringOr("title", "Meal"),
                            scheduledTime = p.stringOr("scheduledTime", "13:00"),
                            calories = p.intOr("calories", 0),
                            proteinG = p.intOr("proteinG", 0),
                            carbsG = p.intOr("carbsG", 0),
                            fatG = p.intOr("fatG", 0),
                            ingredients = p.stringList("ingredients"),
                            recipeSteps = p.stringList("recipeSteps"),
                        )
                    }
                    if (parsedMeals.isNotEmpty()) {
                        CoachMealPlanAction(
                            title = mp.stringOr("title", "Daily Meal Plan"),
                            meals = parsedMeals,
                        )
                    } else null
                }

                // Parse optional Restaurants
                val restArr = j.get("restaurants")?.takeIf { it.isJsonArray }?.asJsonArray
                val restaurants = restArr?.map { el ->
                    val r = el.asJsonObject
                    RestaurantSpot(
                        name = r.stringOr("name", "Healthy Spot"),
                        area = r.stringOr("area", ""),
                        recommendedOrder = r.stringOr("recommendedOrder", ""),
                        estimatedCalories = r.intOr("estimatedCalories", 500),
                        estimatedProteinG = r.intOr("estimatedProteinG", 40),
                        priceTier = r.stringOr("priceTier", "MODERATE"),
                        mapsUrl = r.stringOr("mapsUrl", ""),
                        verifiedFromMap = r.boolOr("verifiedFromMap", false),
                    )
                }.orEmpty()

                val followUps = j.stringList("suggestedFollowUps")

                ApiResult.Success(
                    CoachAskResult(
                        summary = j.stringOr("reply", j.stringOr("summary", "")),
                        cards = cards,
                        disclaimer = j.stringOr("disclaimer", ""),
                        workoutPlaylist = workoutAction,
                        mealPlan = mealPlanAction,
                        restaurants = restaurants,
                        suggestedFollowUps = followUps,
                    )
                )
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun saveCoachWorkoutPlaylist(action: CoachWorkoutAction): PlaylistEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val pid = UUID.randomUUID().toString()
        val pl = PlaylistEntity().apply {
            id = pid
            type = "WORKOUT"
            title = action.title
            description = action.description
            source = "COACH"
            updatedAt = now
        }
        dao.upsertPlaylist(pl)
        val items = action.exercises.mapIndexed { idx, ex ->
            PlaylistItemEntity().apply {
                id = UUID.randomUUID().toString()
                playlistId = pid
                position = idx
                itemType = "EXERCISE"
                exerciseId = ex.exerciseId
                title = ex.name
                subtitle = "${ex.sets} × ${ex.repsRange} · ${ex.restSeconds}s"
                imageUrl = ex.imageUrl
                sets = ex.sets
                repsRange = ex.repsRange
                restSeconds = ex.restSeconds
                updatedAt = now
            }
        }
        dao.upsertPlaylistItems(items)
        pl
    }

    suspend fun saveCoachMealPlanPlaylist(action: CoachMealPlanAction): PlaylistEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val pid = UUID.randomUUID().toString()
        val totalKcal = action.meals.sumOf { it.calories }
        val totalProt = action.meals.sumOf { it.proteinG }
        val pl = PlaylistEntity().apply {
            id = pid
            type = "MEAL_PLAN"
            title = action.title
            description = "$totalKcal kcal · ${totalProt}g protein"
            source = "COACH"
            updatedAt = now
        }
        dao.upsertPlaylist(pl)
        val items = action.meals.mapIndexed { idx, meal ->
            PlaylistItemEntity().apply {
                id = UUID.randomUUID().toString()
                playlistId = pid
                position = idx
                itemType = "MEAL"
                title = meal.title
                subtitle = "${meal.mealSlot} · ${meal.scheduledTime} · ${meal.ingredients.take(3).joinToString(", ")}"
                estimatedCalories = meal.calories
                estimatedProteinG = meal.proteinG.toDouble()
                updatedAt = now
            }
        }
        dao.upsertPlaylistItems(items)
        pl
    }

    suspend fun runWeeklyCheckin(lang: String): ApiResult<WeeklyCheckinResult> = withContext(Dispatchers.IO) {
        try {
            val body = JsonObject().apply { addProperty("lang", if (lang == "ar") "ar" else "en") }
            val res = api.weeklyCheckin(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val j = res.body()!!
                ApiResult.Success(
                    WeeklyCheckinResult(
                        summary = j.stringOr("coachingSummary", ""),
                        calorieDelta = j.intOr("recommendedCalorieDelta", 0),
                        suggestedCalories = j.intOr("suggestedDailyCalories", 2000),
                        actionItems = j.stringList("actionItems"),
                    )
                )
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    // --- Dining ---

    suspend fun discoverRestaurants(
        cityOrArea: String,
        dietFilter: String,
        lang: String,
    ): ApiResult<List<RestaurantSpot>> = withContext(Dispatchers.IO) {
        try {
            val today = DateUtils.today()
            val profile = getOrDefaultProfile()
            val remainingKcal = (profile.dailyCalories - dao.getTotalCaloriesForDate(today)).coerceIn(300, 2000)
            val remainingProt = (profile.dailyProteinG - dao.getTotalProteinForDate(today).roundToInt()).coerceIn(25, 150)

            val body = JsonObject().apply {
                addProperty("cityOrArea", cityOrArea.trim())
                addProperty("dietFilter", dietFilter)
                addProperty("remainingCalories", remainingKcal)
                addProperty("remainingProteinG", remainingProt)
                addProperty("lang", if (lang == "ar") "ar" else "en")
            }
            val res = api.discoverRestaurants(body).execute()
            if (res.isSuccessful && res.body() != null) {
                val arr = res.body()!!.getAsJsonArray("restaurants") ?: JsonArray()
                val spots = arr.map { el ->
                    val r = el.asJsonObject
                    RestaurantSpot(
                        name = r.stringOr("name", "Healthy Spot"),
                        area = r.stringOr("area", cityOrArea),
                        recommendedOrder = r.stringOr("recommendedOrder", ""),
                        estimatedCalories = r.intOr("estimatedCalories", 500),
                        estimatedProteinG = r.intOr("estimatedProteinG", 40),
                        priceTier = r.stringOr("priceTier", "MODERATE"),
                        mapsUrl = r.stringOr("mapsUrl", ""),
                        verifiedFromMap = r.boolOr("verifiedFromMap", false),
                    )
                }
                ApiResult.Success(spots)
            } else {
                val err = parseApiError(res)
                ApiResult.Error(err.code, err.message)
            }
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }

    suspend fun saveRestaurantToPlaylist(spot: RestaurantSpot, lang: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getPlaylistsByType("RESTAURANT").firstOrNull()
        val playlistId = existing?.id ?: UUID.randomUUID().toString().also { newId ->
            dao.upsertPlaylist(
                PlaylistEntity().apply {
                    id = newId
                    type = "RESTAURANT"
                    title = if (lang == "ar") "مطاعمي الصحية المفضلة" else "Saved Healthy Dining"
                    description = if (lang == "ar") "طلبات صحية عالية البروتين" else "High-protein dining picks"
                    source = "MANUAL"
                    updatedAt = now
                }
            )
        }
        val pos = dao.getItemCountForPlaylist(playlistId)
        dao.upsertPlaylistItem(
            PlaylistItemEntity().apply {
                id = UUID.randomUUID().toString()
                this.playlistId = playlistId
                position = pos
                itemType = "RESTAURANT"
                title = spot.name
                subtitle = "${spot.recommendedOrder} · ${spot.area}"
                mapsUrl = spot.mapsUrl
                estimatedCalories = spot.estimatedCalories
                estimatedProteinG = spot.estimatedProteinG.toDouble()
                updatedAt = now
            }
        )
    }

    suspend fun loadSavedRestaurants(): List<PlaylistItemEntity> = withContext(Dispatchers.IO) {
        dao.getItemsByType("RESTAURANT")
    }

    // --- Calendar & Reminders ---

    suspend fun loadScheduleForDate(dateIso: String): List<ScheduleEventEntity> = withContext(Dispatchers.IO) {
        dao.getScheduleForDate(dateIso)
    }

    suspend fun countEventsForDates(dates: List<String>): Map<String, Int> = withContext(Dispatchers.IO) {
        dates.associateWith { dao.getScheduleCountForDate(it) }
    }

    suspend fun addScheduleEvent(
        dateIso: String,
        timeHhMm: String,
        eventType: String,
        title: String,
        meta: String = "",
        playlistId: String? = null,
    ) = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val event = ScheduleEventEntity().apply {
            this.id = id
            this.eventType = eventType
            this.title = title.trim()
            this.scheduledDate = dateIso
            this.scheduledTime = timeHhMm
            this.meta = meta
            this.playlistId = playlistId
            this.completed = false
            this.reminderEnabled = true
            this.updatedAt = System.currentTimeMillis()
        }
        dao.upsertScheduleEvent(event)
        try {
            AlarmScheduler.scheduleDailyReminder(context, id.hashCode() and 0x7FFFFFFF, event.title, timeHhMm)
        } catch (_: Exception) {}
        WidgetRefresher.refreshAll(context)
    }

    suspend fun deleteScheduleEvent(id: String) = withContext(Dispatchers.IO) {
        dao.deleteScheduleEvent(id)
        WidgetRefresher.refreshAll(context)
    }

    suspend fun seedPresetDay(dateIso: String, lang: String) = withContext(Dispatchers.IO) {
        val items = if (lang == "ar") {
            listOf(
                Triple("08:30", "MEAL", "فطار عالي البروتين"),
                Triple("11:30", "WATER", "شرب 500 مل مياه"),
                Triple("14:30", "MEAL", "غداء متوازن"),
                Triple("18:30", "WORKOUT", "موعد التمرين اليومي"),
                Triple("21:00", "MEAL", "عشاء خفيف وبروتين"),
            )
        } else {
            listOf(
                Triple("08:30", "MEAL", "High-Protein Breakfast"),
                Triple("11:30", "WATER", "Hydration Check — 500 ml"),
                Triple("14:30", "MEAL", "Balanced Lunch"),
                Triple("18:30", "WORKOUT", "Daily Training Session"),
                Triple("21:00", "MEAL", "Recovery Dinner"),
            )
        }
        items.forEach { (time, type, label) ->
            addScheduleEvent(dateIso, time, type, label)
        }
    }

    // --- Progress ---

    suspend fun loadProgressSnapshot(): ProgressSnapshot = withContext(Dispatchers.IO) {
        val profile = getOrDefaultProfile()
        val metrics = dao.recentBodyMetrics
        val days = DateUtils.last7DaysIso()
        val bars = days.map { iso -> DateUtils.shortDateLabel(iso) to dao.getTotalCaloriesForDate(iso) }
        ProgressSnapshot(
            profile = profile,
            metrics = metrics,
            last7DaysCalories = bars,
            workoutsCount = dao.totalWorkoutSessionsCount,
            totalVolumeKg = dao.totalVolumeKg,
        )
    }

    suspend fun logWeight(weightKg: Double) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.upsertBodyMetric(
            BodyMetricEntity().apply {
                id = UUID.randomUUID().toString()
                logDate = DateUtils.today()
                this.weightKg = weightKg
                updatedAt = now
            }
        )
        // Also update profile weight & recalculate macros smoothly
        val existing = dao.profile
        if (existing != null) {
            val age = (Calendar.getInstance().get(Calendar.YEAR) - existing.birthYear).coerceIn(13, 95)
            val gender = runCatching { MacroCalculator.Gender.valueOf(existing.gender) }.getOrDefault(MacroCalculator.Gender.MALE)
            val activity = runCatching { MacroCalculator.ActivityLevel.valueOf(existing.activityLevel) }.getOrDefault(MacroCalculator.ActivityLevel.MODERATE)
            val goal = runCatching { MacroCalculator.Goal.valueOf(existing.goal) }.getOrDefault(MacroCalculator.Goal.MAINTAIN)
            val t = MacroCalculator.calculate(gender, age, weightKg, existing.heightCm, activity, goal)
            existing.weightKg = weightKg
            existing.dailyCalories = t.calories
            existing.dailyProteinG = t.proteinG
            existing.dailyCarbsG = t.carbsG
            existing.dailyFatG = t.fatG
            existing.dailyWaterMl = t.waterMl
            existing.updatedAt = now
            dao.upsertProfile(existing)
        }
    }

    suspend fun deleteBodyMetric(id: String) = withContext(Dispatchers.IO) {
        dao.deleteBodyMetric(id)
    }

    // --- Cloud Sync ---

    suspend fun syncNow(lang: String): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        try {
            val profile = dao.profile
            if (profile != null) {
                val body = JsonObject().apply {
                    addProperty("name", profile.name.ifBlank { "Athlete" })
                    addProperty("gender", if (profile.gender == "FEMALE") "FEMALE" else "MALE")
                    addProperty("birthYear", profile.birthYear.coerceIn(1930, 2015))
                    addProperty("heightCm", profile.heightCm.coerceIn(100.0, 240.0))
                    addProperty("weightKg", profile.weightKg.coerceIn(30.0, 250.0))
                    addProperty("activityLevel", profile.activityLevel.ifBlank { "MODERATE" })
                    addProperty("goal", profile.goal.ifBlank { "MAINTAIN" })
                    addProperty("language", if (lang == "ar") "ar" else "en")
                }
                val res = api.updateProfile(body).execute()
                if (!res.isSuccessful) {
                    val err = parseApiError(res)
                    return@withContext ApiResult.Error(err.code, err.message)
                }
            }
            ApiResult.Success(true)
        } catch (e: Exception) {
            ApiResult.Error("NETWORK", e.message ?: "Network error")
        }
    }
}

private fun JsonObject.stringOr(key: String, fallback: String): String {
    val el = get(key)
    return if (el != null && !el.isJsonNull) runCatching { el.asString }.getOrDefault(fallback) else fallback
}

private fun JsonObject.intOr(key: String, fallback: Int): Int {
    val el = get(key)
    return if (el != null && !el.isJsonNull) runCatching { el.asDouble.roundToInt() }.getOrDefault(fallback) else fallback
}

private fun JsonObject.doubleOr(key: String, fallback: Double): Double {
    val el = get(key)
    return if (el != null && !el.isJsonNull) runCatching { el.asDouble }.getOrDefault(fallback) else fallback
}

private fun JsonObject.boolOr(key: String, fallback: Boolean): Boolean {
    val el = get(key)
    return if (el != null && !el.isJsonNull) runCatching { el.asBoolean }.getOrDefault(fallback) else fallback
}

private fun JsonObject.stringList(key: String): List<String> {
    val arr = getAsJsonArray(key) ?: return emptyList()
    return arr.mapNotNull { el -> if (!el.isJsonNull) runCatching { el.asString }.getOrNull() else null }
}

private fun JsonObject.stringArrayCsv(key: String): String = stringList(key).joinToString(",")
