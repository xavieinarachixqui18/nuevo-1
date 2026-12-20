package com.example.domain

import java.text.Normalizer
import kotlin.math.roundToInt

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

data class DetainedComponentStat(
    val componentName: String,
    val count: Int,
    val percentage: Int,
    val prototypeCount: Int,
    val topReason: String,
)

data class DetainedReasonStat(
    val reasonLabel: String,
    val isUnspecified: Boolean,
    val count: Int,
    val percentage: Int,
    val prototypeCount: Int,
    val componentsSummary: String,
)

data class DetainedYearStats(
    val year: Int? = null,
    val totalDetainedCount: Int = 0,
    val affectedPrototypesCount: Int = 0,
    val distinctComponentsCount: Int = 0,
    val distinctReasonsCount: Int = 0,
    val componentStats: List<DetainedComponentStat> = emptyList(),
    val reasonStats: List<DetainedReasonStat> = emptyList(),
)

data class StatusChangeEvent(
    val prototypeCode: String,
    val componentName: String,
    val year: Int,
    val monthCode: String,
    val previousStatusLabel: String,
    val newStatusLabel: String,
    val newStatus: ValidationStatus,
    val detainReason: String = "",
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
            "USE AS IS MFG",
            "INGENIERIA",
            "USE AS IS ING" -> ValidationStatus.DETENIDO to "DETENIDO"
            else -> ValidationStatus.OTRO to rawUpper
        }
    }

    fun parseStatusStamp(rawStatus: String?): StatusStampType {
        val rawUpper = rawStatus?.trim()?.uppercase().orEmpty()
        if (rawUpper.isEmpty()) return StatusStampType.NONE
        return when (normalizeStatusToken(rawUpper)) {
            "MANUFACTURA", "USE AS IS MFG" -> StatusStampType.MANUFACTURA
            "INGENIERIA", "USE AS IS ING" -> StatusStampType.INGENIERIA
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
        val yearItems = items.filter {
            it.year == year &&
                it.status == ValidationStatus.DETENIDO &&
                it.statusStampType == StatusStampType.NONE
        }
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

    fun buildDetainedYearStats(
        items: List<SubassemblyItem>,
        year: Int?,
    ): DetainedYearStats {
        if (year == null) return DetainedYearStats(year = null)
        val yearDetained = items.filter {
            it.year == year &&
                it.status == ValidationStatus.DETENIDO &&
                it.statusStampType == StatusStampType.NONE
        }
        if (yearDetained.isEmpty()) return DetainedYearStats(year = year)

        val totalDetained = yearDetained.size
        val affectedPrototypesCount = yearDetained.map { it.prototypeCode.trim().uppercase() }.distinct().size

        val componentStats = yearDetained
            .groupBy { it.componentName.trim().uppercase().ifEmpty { "SIN COMPONENTE" } }
            .map { (compName, entries) ->
                val count = entries.size
                val pct = ((count * 100f) / totalDetained).roundToInt().coerceIn(0, 100)
                val protoCount = entries.map { it.prototypeCode.trim().uppercase() }.distinct().size
                val topReason = entries
                    .mapNotNull { entry ->
                        val trimmed = entry.detainReason.trim()
                        if (trimmed.isEmpty()) null else normalizeStatusToken(trimmed.uppercase()) to trimmed
                    }
                    .groupBy { it.first }
                    .values
                    .maxWithOrNull(
                        compareBy<List<Pair<String, String>>> { it.size }
                            .thenByDescending { it.first().second },
                    )
                    ?.let { bestGroup ->
                        bestGroup.groupingBy { it.second }.eachCount().maxByOrNull { it.value }?.key ?: bestGroup.first().second
                    }
                    .orEmpty()

                DetainedComponentStat(
                    componentName = compName,
                    count = count,
                    percentage = pct,
                    prototypeCount = protoCount,
                    topReason = topReason,
                )
            }
            .sortedWith(compareByDescending<DetainedComponentStat> { it.count }.thenBy { it.componentName })

        val reasonStats = yearDetained
            .groupBy { entry ->
                val trimmed = entry.detainReason.trim()
                if (trimmed.isEmpty()) "" else normalizeStatusToken(trimmed.uppercase())
            }
            .map { (key, entries) ->
                val isUnspecified = key.isEmpty()
                val label = if (isUnspecified) {
                    "Sin motivo especificado"
                } else {
                    entries
                        .map { it.detainReason.trim() }
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                        .first()
                        .key
                }
                val count = entries.size
                val pct = ((count * 100f) / totalDetained).roundToInt().coerceIn(0, 100)
                val protoCount = entries.map { it.prototypeCode.trim().uppercase() }.distinct().size

                val compBreakdown = entries
                    .groupingBy { it.componentName.trim().uppercase().ifEmpty { "SIN COMPONENTE" } }
                    .eachCount()
                    .entries
                    .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                val topComps = compBreakdown.take(3).joinToString(", ") { (name, c) ->
                    if (c > 1) "$name ($c)" else name
                }
                val extraCount = compBreakdown.size - 3
                val componentsSummary = if (extraCount > 0) "$topComps +$extraCount más" else topComps

                DetainedReasonStat(
                    reasonLabel = label,
                    isUnspecified = isUnspecified,
                    count = count,
                    percentage = pct,
                    prototypeCount = protoCount,
                    componentsSummary = componentsSummary,
                )
            }
            .sortedWith(
                compareByDescending<DetainedReasonStat> { it.count }
                    .thenBy { it.isUnspecified }
                    .thenBy { it.reasonLabel },
            )

        return DetainedYearStats(
            year = year,
            totalDetainedCount = totalDetained,
            affectedPrototypesCount = affectedPrototypesCount,
            distinctComponentsCount = componentStats.size,
            distinctReasonsCount = reasonStats.count { !it.isUnspecified },
            componentStats = componentStats,
            reasonStats = reasonStats,
        )
    }

    fun effectiveStatusDisplay(item: SubassemblyItem): String {
        return when (item.statusStampType) {
            StatusStampType.MANUFACTURA -> "USE AS IS MFG"
            StatusStampType.INGENIERIA -> "USE AS IS ING"
            StatusStampType.NONE -> item.statusLabel
        }
    }

    fun keyItemsWithOccurrence(items: List<SubassemblyItem>): List<Pair<String, SubassemblyItem>> {
        val counts = mutableMapOf<String, Int>()
        return items.map { item ->
            val baseKey = "${item.prototypeCode.trim().uppercase()}|${item.componentName.trim().uppercase()}"
            val occurrence = counts.getOrDefault(baseKey, 0)
            counts[baseKey] = occurrence + 1
            "$baseKey|$occurrence" to item
        }
    }

    fun detectStatusChanges(
        previousItems: List<SubassemblyItem>,
        newItems: List<SubassemblyItem>,
    ): List<StatusChangeEvent> {
        if (previousItems.isEmpty() || newItems.isEmpty()) return emptyList()
        val previousByKey = keyItemsWithOccurrence(previousItems).toMap()
        return keyItemsWithOccurrence(newItems).mapNotNull { (key, item) ->
            val previous = previousByKey[key] ?: return@mapNotNull null
            val statusChanged = previous.status != item.status ||
                previous.statusLabel != item.statusLabel ||
                previous.statusStampType != item.statusStampType
            if (!statusChanged) return@mapNotNull null
            StatusChangeEvent(
                prototypeCode = item.prototypeCode,
                componentName = item.componentName,
                year = item.year,
                monthCode = item.month.code,
                previousStatusLabel = effectiveStatusDisplay(previous),
                newStatusLabel = effectiveStatusDisplay(item),
                newStatus = item.status,
                detainReason = item.detainReason.trim(),
            )
        }
    }

    fun applyStatusTimestamps(
        newItems: List<SubassemblyItem>,
        previousItems: List<SubassemblyItem>,
        queretaroEntryStamp: String,
    ): List<SubassemblyItem> {
        val previousByKey = keyItemsWithOccurrence(previousItems).toMap()
        return keyItemsWithOccurrence(newItems).map { (key, item) ->
            if (item.statusHistory.isNotEmpty()) {
                val resolvedDate = item.entryDate.ifBlank { item.statusHistory.first().date }
                return@map item.copy(
                    entryDate = resolvedDate,
                    statusHistory = item.statusHistory,
                )
            }
            val previous = previousByKey[key]
            val previousHistory = previous?.statusHistory.orEmpty().ifEmpty {
                if (previous != null && previous.entryDate.isNotBlank()) {
                    listOf(
                        StatusHistoryEntry(
                            status = previous.status,
                            statusLabel = previous.statusLabel,
                            date = previous.entryDate,
                        ),
                    )
                } else {
                    emptyList()
                }
            }
            if (
                previous != null &&
                previous.status == item.status &&
                previous.statusLabel == item.statusLabel &&
                previous.entryDate.isNotBlank()
            ) {
                item.copy(
                    entryDate = previous.entryDate,
                    statusHistory = previousHistory,
                )
            } else {
                val resolvedDate = item.entryDate.ifBlank { queretaroEntryStamp }
                val newEntry = StatusHistoryEntry(
                    status = item.status,
                    statusLabel = item.statusLabel,
                    date = resolvedDate,
                )
                item.copy(
                    entryDate = resolvedDate,
                    statusHistory = listOf(newEntry) + previousHistory,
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
