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
    @Json(name = "fecha")
    val fecha: String? = null,
    @Json(name = "Fecha")
    val fechaCapitalized: String? = null,
    @Json(name = "FECHA")
    val fechaUppercase: String? = null,
    @Json(name = "fecha_ingreso")
    val fechaIngreso: String? = null,
    @Json(name = "fechaIngreso")
    val fechaIngresoCamel: String? = null,
    @Json(name = "FECHA_INGRESO")
    val fechaIngresoUpper: String? = null,
    @Json(name = "fecha_registro")
    val fechaRegistro: String? = null,
    @Json(name = "fechaRegistro")
    val fechaRegistroCamel: String? = null,
    @Json(name = "date")
    val date: String? = null,
    @Json(name = "timestamp")
    val timestamp: String? = null,
    @Json(name = "Timestamp")
    val timestampCapitalized: String? = null,
    @Json(name = "fechaCambio")
    val fechaCambio: String? = null,
    @Json(name = "historial")
    val historial: List<StatusHistoryDto>? = null,
    @Json(name = "motivo")
    val motivo: String? = null,
    @Json(name = "Motivo")
    val motivoCapitalized: String? = null,
    @Json(name = "MOTIVO")
    val motivoUppercase: String? = null,
    @Json(name = "motivoDetencion")
    val motivoDetencion: String? = null,
    @Json(name = "motivo_detencion")
    val motivoDetencionSnake: String? = null,
    @Json(name = "razon")
    val razon: String? = null,
    @Json(name = "observacion")
    val observacion: String? = null,
    @Json(name = "observaciones")
    val observaciones: String? = null,
) {
    fun resolvedCliente(): String =
        (cliente?.takeIf { it.isNotBlank() }
            ?: clienteCapitalized?.takeIf { it.isNotBlank() }
            ?: clienteUppercase?.takeIf { it.isNotBlank() })
            ?.trim()
            .orEmpty()

    fun resolvedFecha(): String =
        listOf(
            fechaCambio,
            fecha,
            fechaCapitalized,
            fechaUppercase,
            fechaIngreso,
            fechaIngresoCamel,
            fechaIngresoUpper,
            fechaRegistro,
            fechaRegistroCamel,
            date,
            timestamp,
            timestampCapitalized,
        ).firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()

    fun resolvedMotivo(): String =
        listOf(
            motivo,
            motivoCapitalized,
            motivoUppercase,
            motivoDetencion,
            motivoDetencionSnake,
            razon,
            observacion,
            observaciones,
        ).firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
}

@JsonClass(generateAdapter = true)
data class StatusHistoryDto(
    @Json(name = "estatus")
    val estatus: String? = null,
    @Json(name = "fecha")
    val fecha: String? = null,
)
