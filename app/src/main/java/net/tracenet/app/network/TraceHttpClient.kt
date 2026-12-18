package net.tracenet.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.POST
import retrofit2.http.Url
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

interface TraceHttpApi {
    @GET
    suspend fun get(
        @Url url: String,
        @HeaderMap headers: Map<String, String>
    ): retrofit2.Response<ResponseBody>

    @POST
    suspend fun post(
        @Url url: String,
        @HeaderMap headers: Map<String, String>,
        @Body body: RequestBody
    ): retrofit2.Response<ResponseBody>
}

@Singleton
class NetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun isOnline(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }
}

class RetryWithBackoffInterceptor(
    private val maxRetries: Int = 3
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var attempt = 0
        var lastException: IOException? = null
        val request: Request = chain.request()

        while (attempt <= maxRetries) {
            try {
                val response = chain.proceed(request)
                if (response.code in 500..599 && attempt < maxRetries) {
                    response.close()
                    sleepWithJitter(attempt)
                    attempt++
                    continue
                }
                return response
            } catch (e: SocketTimeoutException) {
                lastException = e
                // Single retry for 10s timeout per section 6
                if (attempt >= 1) throw e
                sleepWithJitter(attempt)
                attempt++
            } catch (e: IOException) {
                lastException = e
                if (attempt >= maxRetries) throw e
                sleepWithJitter(attempt)
                attempt++
            }
        }
        throw lastException ?: IOException("Request failed after retries")
    }

    private fun sleepWithJitter(attempt: Int) {
        val baseMs = 250L * (1L shl attempt)
        val jitterMs = Random.nextLong(50L, 200L)
        runCatching { Thread.sleep(baseMs + jitterMs) }
    }
}

object TraceNetworkFactory {
    fun createOkHttpClient(): OkHttpClient {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("X-Api-Key")
        }
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(RetryWithBackoffInterceptor(maxRetries = 3))
            .addInterceptor(logger)
            .build()
    }

    fun createRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://localhost.invalid/")
            .client(okHttpClient)
            .build()
    }

    fun jsonBody(content: String): RequestBody =
        content.toRequestBody("application/json; charset=utf-8".toMediaType())
}
