package com.example.domain

import java.text.Normalizer

data class MonthInfo(
    val code: String,
    val name: String,
    val order: Int,
) {
    override fun toString(): String = name
}

data class ParsedPrototype(
    val year: Int,
    val month: MonthInfo,
    val prototypeCode: String,
)

enum class ValidationStatus {
    VALIDADO,
    NO_REVISADO,
    DETENIDO,
    ACTUALIZACION_INGENIERIA,
    OTRO,
}

data class SubassemblyItem(
    val id: String,
    val componentName: String,
    val prototypeCode: String,
    val year: Int,
    val month: MonthInfo,
    val status: ValidationStatus,
    val statusLabel: String,
    val imageUrl: String,
    val cliente: String = "SIN CLIENTE",
)

object PrototypeParser {

    private val monthMap: Map<String, MonthInfo> = mapOf(
        "EN" to MonthInfo(code = "EN", name = "Enero", order = 1),
        "FB" to MonthInfo(code = "FB", name = "Febrero", order = 2),
        "MZ" to MonthInfo(code = "MZ", name = "Marzo", order = 3),
        "AB" to MonthInfo(code = "AB", name = "Abril", order = 4),
        "MY" to MonthInfo(code = "MY", name = "Mayo", order = 5),
        "JN" to MonthInfo(code = "JN", name = "Junio", order = 6),
        "JL" to MonthInfo(code = "JL", name = "Julio", order = 7),
        "AG" to MonthInfo(code = "AG", name = "Agosto", order = 8),
        "SP" to MonthInfo(code = "SP", name = "Septiembre", order = 9),
        "OCT" to MonthInfo(code = "OCT", name = "Octubre", order = 10),
        "NV" to MonthInfo(code = "NV", name = "Noviembre", order = 11),
        "DC" to MonthInfo(code = "DC", name = "Diciembre", order = 12),
    )

    private val prototypeRegex = Regex("""^PR(\d{2})-\d+([A-Z]+)$""")
    private val diacriticsRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val separatorRegex = Regex("""[_\s]+""")

    fun parsePrototypeCode(rawCode: String): ParsedPrototype? {
        val normalized = rawCode.trim().uppercase()
        val match = prototypeRegex.matchEntire(normalized) ?: return null
        val yearDigits = match.groupValues[1].toIntOrNull() ?: return null
        val monthCode = match.groupValues[2]
        val month = monthMap[monthCode] ?: return null
        return ParsedPrototype(
            year = 2000 + yearDigits,
            month = month,
            prototypeCode = normalized,
        )
    }

    fun parseStatus(rawStatus: String?): Pair<ValidationStatus, String> {
        val rawUpper = rawStatus?.trim()?.uppercase().orEmpty()
        if (rawUpper.isEmpty()) {
            return ValidationStatus.OTRO to "SIN ESTATUS"
        }

        val normalized = Normalizer.normalize(rawUpper, Normalizer.Form.NFD)
            .replace(diacriticsRegex, "")
            .replace(separatorRegex, " ")
            .trim()

        return when (normalized) {
            "VALIDADO" -> ValidationStatus.VALIDADO to "VALIDADO"
            "NO REVISADO" -> ValidationStatus.NO_REVISADO to "NO REVISADO"
            "DETENIDO", "DETENIDO DIMENSIONES" -> ValidationStatus.DETENIDO to "DETENIDO DIMENSIONES"
            "ACTUALIZACION INGENIERIA", "ACTUALIZACION DE INGENIERIA" ->
                ValidationStatus.ACTUALIZACION_INGENIERIA to "ACTUALIZACIÓN INGENIERÍA"
            else -> ValidationStatus.OTRO to rawUpper
        }
    }

    fun monthForCode(code: String): MonthInfo? = monthMap[code.trim().uppercase()]
}
