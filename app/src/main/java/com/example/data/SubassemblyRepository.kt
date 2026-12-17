package com.example.data

import com.example.data.remote.PrototypeApiService
import com.example.data.remote.RetrofitClient
import com.example.domain.PrototypeParser
import com.example.domain.StatusHistoryEntry
import com.example.domain.SubassemblyItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SubassemblyRepository(
    private val apiService: PrototypeApiService = RetrofitClient.apiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun getSubassemblies(): Result<List<SubassemblyItem>> = withContext(ioDispatcher) {
        runCatching {
            val rawList = apiService.fetchSubassemblies()
            rawList.mapIndexedNotNull { index, dto ->
                val rawPrototype = dto.prototipo?.trim().orEmpty()
                val rawComponent = dto.componente?.trim().orEmpty()
                if (rawPrototype.isEmpty() && rawComponent.isEmpty()) {
                    return@mapIndexedNotNull null
                }

                val parsed = PrototypeParser.parsePrototypeCode(rawPrototype) ?: return@mapIndexedNotNull null
                val (status, statusLabel) = PrototypeParser.parseStatus(dto.estatus)
                val statusStampType = PrototypeParser.parseStatusStamp(dto.estatus)
                val normalizedImageUrl = normalizeImageUrl(dto.imagen)
                val clienteName = dto.resolvedCliente().ifEmpty { "SIN CLIENTE" }
                val serverHistory = dto.historial.orEmpty().mapNotNull { entry ->
                    val entryDate = entry.fecha?.trim().orEmpty()
                    if (entryDate.isEmpty()) return@mapNotNull null
                    val (entryStatus, entryLabel) = PrototypeParser.parseStatus(entry.estatus)
                    StatusHistoryEntry(
                        status = entryStatus,
                        statusLabel = entryLabel,
                        date = entryDate,
                    )
                }
                val serverEntryDate = dto.fechaCambio?.trim().orEmpty()
                    .ifEmpty { serverHistory.firstOrNull()?.date.orEmpty() }

                SubassemblyItem(
                    id = "${parsed.prototypeCode}_${rawComponent}_$index",
                    componentName = rawComponent.ifEmpty { "SIN NOMBRE" },
                    prototypeCode = parsed.prototypeCode,
                    year = parsed.year,
                    month = parsed.month,
                    status = status,
                    statusLabel = statusLabel,
                    imageUrl = normalizedImageUrl,
                    cliente = clienteName,
                    entryDate = serverEntryDate,
                    statusHistory = serverHistory,
                    detainReason = dto.resolvedMotivo(),
                    statusStampType = statusStampType,
                )
            }
        }
    }

    internal fun normalizeImageUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""

        // Convierte enlaces estándar de vista de Google Drive en URLs directas compatibles con Glide.
        val fileIdRegex = Regex("""https?://drive\.google\.com/file/d/([^/?#]+)""")
        fileIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=view&id=$fileId"
        }

        val openIdRegex = Regex("""https?://drive\.google\.com/open\?id=([^&#]+)""")
        openIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=view&id=$fileId"
        }

        return trimmed
    }
}
