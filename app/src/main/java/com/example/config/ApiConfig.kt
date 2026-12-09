package com.example.config

import com.example.BuildConfig
import java.net.URI

/**
 * Archivo de configuración centralizada para la URL de la API y actualizaciones.
 * Modifica [API_URL] si cambia el despliegue de Google Apps Script o el servidor backend.
 */
object ApiConfig {

    const val API_URL: String =
        "https://script.google.com/macros/s/AKfycbz7esFGdmdXYuX2IlCacg7lCxVwHKkVHQQdMtIFj61VLfVz7W0FZIRC_bgDAdMHwmx7/exec"

    const val CONNECT_TIMEOUT_SECONDS: Long = 30L
    const val READ_TIMEOUT_SECONDS: Long = 30L

    const val QUERETARO_TIMEZONE_ID: String = "America/Mexico_City"
    const val QUERETARO_TIME_API_URL: String =
        "https://timeapi.io/api/time/current/zone?timeZone=America/Mexico_City"

    val githubRepository: String
        get() = BuildConfig.GITHUB_REPOSITORY

    fun latestReleaseApiUrl(): String =
        "https://api.github.com/repos/$githubRepository/releases/latest"

    fun latestReleaseDownloadUrl(): String =
        "https://github.com/$githubRepository/releases/latest/download/app-release.apk"

    fun latestReleasePageUrl(): String =
        "https://github.com/$githubRepository/releases/latest"

    /**
     * Obtiene la URL base con barra diagonal final requerida por Retrofit a partir de [API_URL].
     */
    fun retrofitBaseUrl(): String {
        return try {
            val uri = URI(API_URL)
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            "${uri.scheme}://${uri.host}$portPart/"
        } catch (_: Exception) {
            "https://script.google.com/"
        }
    }
}
