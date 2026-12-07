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
)
