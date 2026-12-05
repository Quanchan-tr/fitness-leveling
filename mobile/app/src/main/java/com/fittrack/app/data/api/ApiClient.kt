package com.fittrack.app.data.api

import android.content.Context
import android.content.Intent
import com.fittrack.app.BuildConfig
import com.fittrack.app.MainActivity
import com.fittrack.app.data.session.SessionManager
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object ApiClient {

    @Volatile
    private var apiService: ApiService? = null

    @Volatile
    private var currentBaseUrl: String? = null

    private val handlingUnauthorized = AtomicBoolean(false)

    fun getService(context: Context): ApiService {
        val appContext = context.applicationContext
        val session = SessionManager.getInstance(appContext)
        val url = session.baseUrl

        return if (apiService != null && currentBaseUrl == url) {
            apiService!!
        } else {
            synchronized(this) {
                if (apiService != null && currentBaseUrl == url) {
                    apiService!!
                } else {
                    currentBaseUrl = url
                    val client = buildOkHttpClient(appContext, session)
                    val retrofit = Retrofit.Builder()
                        .baseUrl(url)
                        .client(client)
                        .addConverterFactory(GsonConverterFactory.create())
                        .build()

                    val service = retrofit.create(ApiService::class.java)
                    apiService = service
                    service
                }
            }
        }
    }

    private fun buildOkHttpClient(appContext: Context, session: SessionManager): OkHttpClient {
        val bodyLogger = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        }
        val headersLogger = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS else HttpLoggingInterceptor.Level.NONE
        }
        val loggingInterceptor = Interceptor { chain ->
            val req = chain.request()
            val isMultipart = req.body?.contentType()?.type.equals("multipart", ignoreCase = true)
            if (isMultipart) headersLogger.intercept(chain) else bodyLogger.intercept(chain)
        }

        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val requestBuilder = original.newBuilder()
                .header("Accept", "application/json")

            val token = session.authToken
            if (!token.isNullOrBlank()) {
                requestBuilder.header("Authorization", "Bearer $token")
            }

            val response = chain.proceed(requestBuilder.build())
            val path = original.url.encodedPath
            val isPublicAuthCall = path.endsWith("/auth/login") ||
                path.endsWith("/auth/register") ||
                path.endsWith("/auth/verify-email")

            if (response.code == 401 && !token.isNullOrBlank() && !isPublicAuthCall) {
                if (handlingUnauthorized.compareAndSet(false, true)) {
                    try {
                        session.clearSession()
                        val intent = Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            putExtra("SESSION_EXPIRED", true)
                        }
                        appContext.startActivity(intent)
                    } finally {
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            handlingUnauthorized.set(false)
                        }, 1500L)
                    }
                }
            }
            response
        }

        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}

