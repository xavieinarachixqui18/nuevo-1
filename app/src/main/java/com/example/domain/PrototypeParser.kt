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
    OTRO,
}

enum class StatusStampType {
    NONE,
    MANUFACTURA,
    INGENIERIA,
}

data class StatusHistoryEntry(
    val status: ValidationStatus,
    val statusLabel: String,
    val date: String,
)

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
    val entryDate: String = "",
    val statusHistory: List<StatusHistoryEntry> = emptyList(),
    val detainReason: String = "",
    val statusStampType: StatusStampType = StatusStampType.NONE,
)

data class DetainedComponentDetail(
    val componentName: String,
    val reason: String = "",
    val stampType: StatusStampType = StatusStampType.NONE,
)

data class DetainedPrototypeSummary(
    val prototypeCode: String,
    val month: MonthInfo,
    val detainedItems: List<DetainedComponentDetail>,
    val detainedComponents: List<String> = detainedItems.map { it.componentName },
    val detainedCount: Int = detainedItems.size,
) {
    val stampTypes: List<StatusStampType>
        get() = detainedItems.map { it.stampType }.filter { it != StatusStampType.NONE }.distinct()
}

data class MonthlyDetainedSummary(
    val month: MonthInfo,
    val detainedPrototypes: List<DetainedPrototypeSummary>,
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
    private val dmyRegex = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})(?:\s.*)?$""")
    private val ymdRegex = Regex("""^(\d{4})[/-](\d{1,2})[/-](\d{1,2})(?:[T\s].*)?$""")
    private val jsDateRegex = Regex("""^[A-Za-z]{3}\s+([A-Za-z]{3})\s+(\d{1,2})\s+(\d{4})\b.*$""")

    private val englishMonthNumbers = mapOf(
        "JAN" to 1, "FEB" to 2, "MAR" to 3, "APR" to 4,
        "MAY" to 5, "JUN" to 6, "JUL" to 7, "AUG" to 8,
        "SEP" to 9, "OCT" to 10, "NOV" to 11, "DEC" to 12,
    )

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

        val normalized = normalizeStatusToken(rawUpper)

        return when (normalized) {
            "VALIDADO" -> ValidationStatus.VALIDADO to "VALIDADO"
            "NO REVISADO" -> ValidationStatus.NO_REVISADO to "NO REVISADO"
            "DETENIDO",
            "DETENIDO DIMENSIONES",
            "MANUFACTURA",
            "INGENIERIA" -> ValidationStatus.DETENIDO to "DETENIDO"
            else -> ValidationStatus.OTRO to rawUpper
        }
    }

    fun parseStatusStamp(rawStatus: String?): StatusStampType {
        val rawUpper = rawStatus?.trim()?.uppercase().orEmpty()
        if (rawUpper.isEmpty()) return StatusStampType.NONE
        return when (normalizeStatusToken(rawUpper)) {
            "MANUFACTURA" -> StatusStampType.MANUFACTURA
            "INGENIERIA" -> StatusStampType.INGENIERIA
            else -> StatusStampType.NONE
        }
    }

    private fun normalizeStatusToken(rawUpper: String): String {
        return Normalizer.normalize(rawUpper, Normalizer.Form.NFD)
            .replace(diacriticsRegex, "")
            .replace(separatorRegex, " ")
            .trim()
    }

    fun parseEntryDate(rawDate: String?): String {
        val trimmed = rawDate?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""

        ymdRegex.matchEntire(trimmed)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return trimmed
            val month = match.groupValues[2].toIntOrNull() ?: return trimmed
            val day = match.groupValues[3].toIntOrNull() ?: return trimmed
            if (month in 1..12 && day in 1..31) {
                return "%02d/%02d/%04d".format(day, month, year)
            }
        }

        dmyRegex.matchEntire(trimmed)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return trimmed
            val month = match.groupValues[2].toIntOrNull() ?: return trimmed
            val rawYear = match.groupValues[3].toIntOrNull() ?: return trimmed
            val year = if (rawYear < 100) 2000 + rawYear else rawYear
            if (month in 1..12 && day in 1..31) {
                return "%02d/%02d/%04d".format(day, month, year)
            }
        }

        jsDateRegex.matchEntire(trimmed)?.let { match ->
            val month = englishMonthNumbers[match.groupValues[1].uppercase()] ?: return trimmed
            val day = match.groupValues[2].toIntOrNull() ?: return trimmed
            val year = match.groupValues[3].toIntOrNull() ?: return trimmed
            if (day in 1..31) {
                return "%02d/%02d/%04d".format(day, month, year)
            }
        }

        return trimmed
    }

    fun monthForCode(code: String): MonthInfo? = monthMap[code.trim().uppercase()]

    fun allMonths(): List<MonthInfo> = monthMap.values.sortedBy { it.order }

    fun buildMonthlyDetainedSummary(
        items: List<SubassemblyItem>,
        year: Int?,
    ): List<MonthlyDetainedSummary> {
        if (year == null) return emptyList()
        val yearItems = items.filter { it.year == year && it.status == ValidationStatus.DETENIDO }
        return allMonths().mapNotNull { month ->
            val prototypes = yearItems
                .filter { it.month.code == month.code }
                .groupBy { it.prototypeCode }
                .map { (code, list) ->
                    val itemsWithReason = list.map {
                        DetainedComponentDetail(
                            componentName = it.componentName,
                            reason = it.detainReason.trim(),
                            stampType = it.statusStampType,
                        )
                    }
                    DetainedPrototypeSummary(
                        prototypeCode = code,
                        month = month,
                        detainedItems = itemsWithReason,
                    )
                }
                .sortedWith(
                    compareBy<DetainedPrototypeSummary>(
                        { extractPrototypeSequence(it.prototypeCode) },
                        { it.prototypeCode },
                    ),
                )
            if (prototypes.isEmpty()) {
                null
            } else {
                MonthlyDetainedSummary(
                    month = month,
                    detainedPrototypes = prototypes,
                )
            }
        }
    }

    private fun extractPrototypeSequence(code: String): Int {
        val afterDash = code.substringAfter('-', "")
        val digits = afterDash.takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }
}
