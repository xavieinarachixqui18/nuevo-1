package com.example.data.remote

import com.example.BuildConfig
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
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val downloadUrl: String,
    val releaseNotes: String,
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class NoReleasesYet(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

@JsonClass(generateAdapter = true)
internal data class GitHubAssetDto(
    @Json(name = "name")
    val name: String? = null,
    @Json(name = "browser_download_url")
    val browserDownloadUrl: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseDto(
    @Json(name = "tag_name")
    val tagName: String? = null,
    @Json(name = "html_url")
    val htmlUrl: String? = null,
    @Json(name = "body")
    val body: String? = null,
    @Json(name = "draft")
    val draft: Boolean? = null,
    @Json(name = "prerelease")
    val prerelease: Boolean? = null,
    @Json(name = "assets")
    val assets: List<GitHubAssetDto>? = null,
)

interface AppUpdateChecker {
    suspend fun checkForUpdate(): UpdateCheckResult
}

object NoOpAppUpdateChecker : AppUpdateChecker {
    override suspend fun checkForUpdate(): UpdateCheckResult = UpdateCheckResult.UpToDate("")
}

class GitHubAppUpdateChecker(
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val releaseApiUrlProvider: () -> String = { ApiConfig.latestReleaseApiUrl() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppUpdateChecker {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(15L, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val releaseAdapter by lazy {
        moshi.adapter(GitHubReleaseDto::class.java)
    }

    override suspend fun checkForUpdate(): UpdateCheckResult = withContext(ioDispatcher) {
        val currentVersion = currentVersionProvider()
        runCatching {
            val request = Request.Builder()
                .url(releaseApiUrlProvider())
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StatusPrototipos-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.NoReleasesYet(currentVersion)
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Error HTTP ${response.code}")
                }
                val rawBody = response.body?.string().orEmpty()
                val dto = releaseAdapter.fromJson(rawBody)
                    ?: return@withContext UpdateCheckResult.Error("Respuesta inválida de GitHub")

                if (dto.draft == true) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }

                val tagName = dto.tagName?.trim().orEmpty()
                if (tagName.isEmpty()) {
                    return@withContext UpdateCheckResult.NoReleasesYet(currentVersion)
                }

                if (!isNewerVersion(tagName, currentVersion)) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }

                val apkAssetUrl = dto.assets
                    ?.firstOrNull { asset ->
                        asset.name?.endsWith(".apk", ignoreCase = true) == true &&
                            !asset.browserDownloadUrl.isNullOrBlank()
                    }
                    ?.browserDownloadUrl
                    ?.trim()

                val downloadUrl = apkAssetUrl
                    ?: dto.htmlUrl?.trim()?.takeIf { it.isNotEmpty() }
                    ?: ApiConfig.latestReleaseDownloadUrl()

                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersion = normalizeVersionDisplay(tagName),
                        tagName = tagName,
                        downloadUrl = downloadUrl,
                        releaseNotes = dto.body?.trim().orEmpty(),
                    ),
                )
            }
        }.getOrElse { throwable ->
            UpdateCheckResult.Error(throwable.localizedMessage ?: "No se pudo verificar")
        }
    }

    companion object {
        fun normalizeVersionDisplay(rawVersion: String): String {
            return rawVersion.trim().removePrefix("v").removePrefix("V")
        }

        fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
            val latestParts = parseNumericParts(latestRaw)
            val currentParts = parseNumericParts(currentRaw)
            if (latestParts.isEmpty() || currentParts.isEmpty()) return false

            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseNumericParts(rawVersion: String): List<Int> {
            val cleaned = normalizeVersionDisplay(rawVersion)
                .substringBefore('-')
                .substringBefore('+')
                .trim()
            if (cleaned.isEmpty()) return emptyList()
            return cleaned.split('.').map { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
        }
    }
}
