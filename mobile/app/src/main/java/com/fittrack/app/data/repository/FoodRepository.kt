package com.fittrack.app.data.repository

import android.content.Context
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.FoodItemDto
import com.fittrack.app.util.FoodCategoryMapper
import com.fittrack.app.util.NutritionSearchHelper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

data class FoodSearchResult(
    val items: List<FoodItemDto>,
    val fromOfflineFallback: Boolean = false,
    val total: Int = items.size,
    val currentPage: Int = 1,
    val lastPage: Int = 1,
    val errorMessage: String? = null
)

class FoodRepository private constructor(private val context: Context) {

    private var cachedOfflineDataset: List<FoodItemDto>? = null

    fun invalidateCache() {
        cachedOfflineDataset = null
    }

    suspend fun getFoods(): List<FoodItemDto> =
        searchFoods(query = "", category = "ALL", limit = 100, itemType = null)

    suspend fun searchFoods(
        query: String,
        category: String = "ALL",
        limit: Int = 50,
        itemType: String? = null,
        page: Int = 1
    ): List<FoodItemDto> =
        searchFoodsWithMeta(query, category, limit, itemType, page).items

    suspend fun searchFoodsWithMeta(
        query: String,
        category: String = "ALL",
        limit: Int = 50,
        itemType: String? = null,
        page: Int = 1
    ): FoodSearchResult = withContext(Dispatchers.IO) {
        val catParam = FoodCategoryMapper.toServerCategory(category)
        val cleanQuery = query.trim()
        var serverError: String? = null

        // Hit real server search + pagination across all 4,422 DISH + RAW items
        try {
            val api = ApiClient.getService(context)
            val res = api.getFoods(
                perPage = limit.coerceIn(10, 500),
                page = page.coerceAtLeast(1),
                category = catParam,
                itemType = itemType,
                query = cleanQuery.takeIf { it.isNotBlank() }
            )
            if (res.isSuccessful && res.body()?.data != null) {
                val items = NutritionSearchHelper.rankFoods(res.body()!!.data!!, cleanQuery)
                val meta = res.body()!!.meta
                val totalCount = (meta?.get("total") as? Number)?.toInt() ?: items.size
                val currentPg = ((meta?.get("page") ?: meta?.get("current_page")) as? Number)?.toInt() ?: page
                val lastPg = (meta?.get("last_page") as? Number)?.toInt() ?: 1
                return@withContext FoodSearchResult(
                    items = items,
                    fromOfflineFallback = false,
                    total = totalCount,
                    currentPage = currentPg,
                    lastPage = lastPg,
                    errorMessage = null
                )
            }
            serverError = "HTTP ${res.code()}"
        } catch (e: Exception) {
            serverError = e.localizedMessage ?: "Không thể kết nối máy chủ"
        }

        // Offline fallback using bundled nutrition_dataset.json when network is unreachable
        val pool = getOrLoadOfflineDataset()
        val filtered = NutritionSearchHelper.filterAndRankFoods(
            pool = pool,
            query = cleanQuery,
            serverCategory = catParam,
            itemType = itemType
        )

        val safeLimit = limit.coerceIn(10, 500)
        val safePage = page.coerceAtLeast(1)
        val offset = ((safePage - 1) * safeLimit).coerceAtMost(filtered.size)
        val pageItems = filtered.drop(offset).take(safeLimit)
        val totalPages = maxOf(1, (filtered.size + safeLimit - 1) / safeLimit)

        FoodSearchResult(
            items = pageItems,
            fromOfflineFallback = true,
            total = filtered.size,
            currentPage = safePage,
            lastPage = totalPages,
            errorMessage = serverError
        )
    }

    private fun getOrLoadOfflineDataset(): List<FoodItemDto> {
        cachedOfflineDataset?.let { return it }
        return loadOfflineDataset().also { cachedOfflineDataset = it }
    }

    private fun loadOfflineDataset(): List<FoodItemDto> {
        return try {
            context.assets.open("nutrition_dataset.json").use { input ->
                InputStreamReader(input).use { reader ->
                    val type = object : TypeToken<List<FoodItemDto>>() {}.type
                    Gson().fromJson<List<FoodItemDto>>(reader, type) ?: emptyList()
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        @Volatile
        private var instance: FoodRepository? = null

        fun getInstance(context: Context): FoodRepository {
            return instance ?: synchronized(this) {
                instance ?: FoodRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
