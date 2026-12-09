package com.example.data.remote

import com.example.config.ApiConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class QueretaroNow(
    val entryStamp: String,
    val headerStamp: String,
)

interface QueretaroTimeProvider {
    suspend fun getCurrentTime(): QueretaroNow
}

class SystemQueretaroTimeProvider(
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
) : QueretaroTimeProvider {

    override suspend fun getCurrentTime(): QueretaroNow {
        val tz = TimeZone.getTimeZone(ApiConfig.QUERETARO_TIMEZONE_ID)
        val nowDate = Date(clockMillisProvider())
        val locale = Locale.forLanguageTag("es-MX")
        val entryFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", locale).apply { timeZone = tz }
        val headerFormat = SimpleDateFormat("dd/MM HH:mm:ss", locale).apply { timeZone = tz }
        return QueretaroNow(
            entryStamp = entryFormat.format(nowDate),
            headerStamp = headerFormat.format(nowDate),
        )
    }
}

@JsonClass(generateAdapter = true)
internal data class TimeApiZoneDto(
    @Json(name = "year")
    val year: Int? = null,
    @Json(name = "month")
    val month: Int? = null,
    @Json(name = "day")
    val day: Int? = null,
    @Json(name = "hour")
    val hour: Int? = null,
    @Json(name = "minute")
    val minute: Int? = null,
    @Json(name = "seconds")
    val seconds: Int? = null,
)

class RemoteQueretaroTimeProvider(
    private val timeApiUrl: String = ApiConfig.QUERETARO_TIME_API_URL,
    private val fallbackProvider: QueretaroTimeProvider = SystemQueretaroTimeProvider(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : QueretaroTimeProvider {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4L, TimeUnit.SECONDS)
            .readTimeout(4L, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val dtoAdapter by lazy {
        moshi.adapter(TimeApiZoneDto::class.java)
    }

    override suspend fun getCurrentTime(): QueretaroNow = withContext(ioDispatcher) {
        val remote = runCatching {
            val request = Request.Builder()
                .url(timeApiUrl)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val rawBody = response.body?.string().orEmpty()
                val dto = dtoAdapter.fromJson(rawBody) ?: return@runCatching null
                formatFromDto(dto)
            }
        }.getOrNull()

        remote ?: fallbackProvider.getCurrentTime()
    }

    internal companion object {
        fun formatFromDto(dto: TimeApiZoneDto): QueretaroNow? {
            val year = dto.year ?: return null
            val month = dto.month ?: return null
            val day = dto.day ?: return null
            val hour = dto.hour ?: return null
            val minute = dto.minute ?: return null
            val seconds = dto.seconds ?: 0

            if (year < 2020 || month !in 1..12 || day !in 1..31 ||
                hour !in 0..23 || minute !in 0..59 || seconds !in 0..59
            ) {
                return null
            }

            return QueretaroNow(
                entryStamp = "%02d/%02d/%04d %02d:%02d".format(day, month, year, hour, minute),
                headerStamp = "%02d/%02d %02d:%02d:%02d".format(day, month, hour, minute, seconds),
            )
        }
    }
}
