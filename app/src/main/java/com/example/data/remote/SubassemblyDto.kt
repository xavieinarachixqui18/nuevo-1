package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SubassemblyDto(
    @Json(name = "componente")
    val componente: String? = null,
    @Json(name = "prototipo")
    val prototipo: String? = null,
    @Json(name = "estatus")
    val estatus: String? = null,
    @Json(name = "imagen")
    val imagen: String? = null,
    @Json(name = "cliente")
    val cliente: String? = null,
    @Json(name = "Cliente")
    val clienteCapitalized: String? = null,
    @Json(name = "CLIENTE")
    val clienteUppercase: String? = null,
) {
    fun resolvedCliente(): String =
        (cliente?.takeIf { it.isNotBlank() }
            ?: clienteCapitalized?.takeIf { it.isNotBlank() }
            ?: clienteUppercase?.takeIf { it.isNotBlank() })
            ?.trim()
            .orEmpty()
}
