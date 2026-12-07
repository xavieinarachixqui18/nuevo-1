package com.example.config

import java.net.URI

/**
 * Archivo de configuración centralizada para la URL de la API.
 * Modifica [API_URL] si cambia el despliegue de Google Apps Script o el servidor backend.
 */
object ApiConfig {

    const val API_URL: String =
        "https://script.google.com/macros/s/AKfycbz7esFGdmdXYuX2IlCacg7lCxVwHKkVHQQdMtIFj61VLfVz7W0FZIRC_bgDAdMHwmx7/exec"

    const val CONNECT_TIMEOUT_SECONDS: Long = 30L
    const val READ_TIMEOUT_SECONDS: Long = 30L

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
