package com.fittrack.app.util

import com.google.gson.JsonParser
import retrofit2.Response

/**
 * Extracts human-readable server error messages from Retrofit 4xx/5xx errorBody payloads,
 * supporting both `{error: {code, message, details}}` and Laravel default `{message, errors}`.
 */
object ApiErrorParser {

    fun extractMessage(response: Response<*>?, fallback: String): String {
        if (response == null) return fallback
        val fromBody = try {
            val body = response.body()
            if (body is com.fittrack.app.data.models.ApiResponse<*>) body.error?.message else null
        } catch (_: Exception) {
            null
        }
        if (!fromBody.isNullOrBlank()) return fromBody

        val rawError = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        return parseErrorJson(rawError, fallback)
    }

    fun parseErrorJson(rawJson: String?, fallback: String): String {
        if (rawJson.isNullOrBlank()) return fallback
        return try {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val errorObj = root.getAsJsonObject("error")
            val detailsObj = errorObj?.getAsJsonObject("details") ?: root.getAsJsonObject("errors")
            val firstFieldError = detailsObj?.entrySet()?.firstOrNull()?.value?.let { elem ->
                if (elem.isJsonArray && elem.asJsonArray.size() > 0) elem.asJsonArray[0].asString
                else if (elem.isJsonPrimitive) elem.asString
                else null
            }
            val nestedMsg = errorObj?.get("message")?.takeIf { !it.isJsonNull }?.asString
            val topMsg = root.get("message")?.takeIf { !it.isJsonNull }?.asString

            firstFieldError?.takeIf { it.isNotBlank() }
                ?: nestedMsg?.takeIf { it.isNotBlank() }
                ?: topMsg?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
