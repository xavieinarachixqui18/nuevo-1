package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.MonthInfo
import com.example.domain.PrototypeParser
import com.example.domain.StatusHistoryEntry
import com.example.domain.StatusStampType
import com.example.domain.SubassemblyItem
import com.example.domain.ValidationStatus
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first

data class SavedFilterSelection(
    val year: Int? = null,
    val monthCode: String? = null,
    val prototypeCode: String? = null,
    val cliente: String? = null,
    val musicEnabled: Boolean = true,
)

data class CachedSubassembliesSnapshot(
    val items: List<SubassemblyItem>,
    val lastUpdatedTime: String,
)

@JsonClass(generateAdapter = true)
internal data class CachedStatusHistoryRecord(
    val statusName: String,
    val statusLabel: String,
    val date: String,
)

@JsonClass(generateAdapter = true)
internal data class CachedSubassemblyRecord(
    val id: String,
    val componentName: String,
    val prototypeCode: String,
    val year: Int,
    val monthCode: String,
    val monthName: String,
    val monthOrder: Int,
    val statusName: String,
    val statusLabel: String,
    val imageUrl: String,
    val cliente: String = "SIN CLIENTE",
    val entryDate: String = "",
    val statusHistory: List<CachedStatusHistoryRecord> = emptyList(),
    val detainReason: String = "",
    val statusStampName: String = StatusStampType.NONE.name,
)

@JsonClass(generateAdapter = true)
internal data class CachedSnapshotJson(
    val lastUpdatedTime: String,
    val items: List<CachedSubassemblyRecord>,
)

interface FilterPreferences {
    suspend fun loadSelection(): SavedFilterSelection
    suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String? = null,
    )
    suspend fun saveMusicEnabled(enabled: Boolean)
    suspend fun loadCachedSubassemblies(): CachedSubassembliesSnapshot? = null
    suspend fun saveCachedSubassemblies(snapshot: CachedSubassembliesSnapshot) {}
}

class InMemoryFilterPreferences(
    initial: SavedFilterSelection = SavedFilterSelection(),
    initialCache: CachedSubassembliesSnapshot? = null,
) : FilterPreferences {
    private var current: SavedFilterSelection = initial
    private var cachedSnapshot: CachedSubassembliesSnapshot? = initialCache

    override suspend fun loadSelection(): SavedFilterSelection = current

    override suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String?,
    ) {
        current = current.copy(
            year = year,
            monthCode = monthCode,
            prototypeCode = prototypeCode,
            cliente = cliente,
        )
    }

    override suspend fun saveMusicEnabled(enabled: Boolean) {
        current = current.copy(musicEnabled = enabled)
    }

    override suspend fun loadCachedSubassemblies(): CachedSubassembliesSnapshot? = cachedSnapshot

    override suspend fun saveCachedSubassemblies(snapshot: CachedSubassembliesSnapshot) {
        cachedSnapshot = snapshot
    }
}

private val Context.filterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "prototype_filter_preferences",
)

class DataStoreFilterPreferences(
    context: Context,
) : FilterPreferences {

    private val appContext = context.applicationContext

    override suspend fun loadSelection(): SavedFilterSelection {
        val prefs = appContext.filterDataStore.data.first()
        return SavedFilterSelection(
            year = prefs[KEY_YEAR],
            monthCode = prefs[KEY_MONTH_CODE],
            prototypeCode = prefs[KEY_PROTOTYPE_CODE],
            cliente = prefs[KEY_CLIENTE],
            musicEnabled = prefs[KEY_MUSIC_ENABLED] ?: true,
        )
    }

    override suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String?,
    ) {
        appContext.filterDataStore.edit { prefs ->
            if (year != null) {
                prefs[KEY_YEAR] = year
            } else {
                prefs.remove(KEY_YEAR)
            }

            if (!monthCode.isNullOrBlank()) {
                prefs[KEY_MONTH_CODE] = monthCode
            } else {
                prefs.remove(KEY_MONTH_CODE)
            }

            if (!prototypeCode.isNullOrBlank()) {
                prefs[KEY_PROTOTYPE_CODE] = prototypeCode
            } else {
                prefs.remove(KEY_PROTOTYPE_CODE)
            }

            if (!cliente.isNullOrBlank()) {
                prefs[KEY_CLIENTE] = cliente
            } else {
                prefs.remove(KEY_CLIENTE)
            }
        }
    }

    override suspend fun saveMusicEnabled(enabled: Boolean) {
        appContext.filterDataStore.edit { prefs ->
            prefs[KEY_MUSIC_ENABLED] = enabled
        }
    }

    override suspend fun loadCachedSubassemblies(): CachedSubassembliesSnapshot? {
        val prefs = appContext.filterDataStore.data.first()
        val rawJson = prefs[KEY_CACHED_DATA_JSON] ?: return null
        val parsed = runCatching { snapshotAdapter.fromJson(rawJson) }.getOrNull() ?: return null
        val restoredItems = parsed.items.map { record ->
            val savedStatus = runCatching { ValidationStatus.valueOf(record.statusName) }
                .getOrDefault(ValidationStatus.OTRO)
            val (reparsedStatus, reparsedLabel) = PrototypeParser.parseStatus(record.statusLabel)
            val finalStatus = if (reparsedStatus != ValidationStatus.OTRO) reparsedStatus else savedStatus
            val finalLabel = when {
                reparsedStatus != ValidationStatus.OTRO -> reparsedLabel
                finalStatus == ValidationStatus.DETENIDO -> "DETENIDO"
                else -> record.statusLabel
            }
            val trimmedEntryDate = record.entryDate.trim()
            val restoredHistory = record.statusHistory.mapNotNull { entry ->
                val entryDate = entry.date.trim()
                if (entryDate.isEmpty()) return@mapNotNull null
                val savedEntryStatus = runCatching { ValidationStatus.valueOf(entry.statusName) }
                    .getOrDefault(ValidationStatus.OTRO)
                val (reparsedEntryStatus, reparsedEntryLabel) = PrototypeParser.parseStatus(entry.statusLabel)
                val finalEntryStatus =
                    if (reparsedEntryStatus != ValidationStatus.OTRO) reparsedEntryStatus else savedEntryStatus
                val finalEntryLabel = when {
                    reparsedEntryStatus != ValidationStatus.OTRO -> reparsedEntryLabel
                    finalEntryStatus == ValidationStatus.DETENIDO -> "DETENIDO"
                    else -> entry.statusLabel
                }
                StatusHistoryEntry(
                    status = finalEntryStatus,
                    statusLabel = finalEntryLabel,
                    date = entryDate,
                )
            }.ifEmpty {
                if (trimmedEntryDate.isNotEmpty()) {
                    listOf(StatusHistoryEntry(finalStatus, finalLabel, trimmedEntryDate))
                } else {
                    emptyList()
                }
            }
            val restoredStampType = runCatching {
                StatusStampType.valueOf(record.statusStampName)
            }.getOrDefault(StatusStampType.NONE)
            SubassemblyItem(
                id = record.id,
                componentName = record.componentName,
                prototypeCode = record.prototypeCode,
                year = record.year,
                month = MonthInfo(
                    code = record.monthCode,
                    name = record.monthName,
                    order = record.monthOrder,
                ),
                status = finalStatus,
                statusLabel = finalLabel,
                imageUrl = record.imageUrl,
                cliente = record.cliente,
                entryDate = trimmedEntryDate,
                statusHistory = restoredHistory,
                detainReason = record.detainReason.trim(),
                statusStampType = restoredStampType,
            )
        }
        return CachedSubassembliesSnapshot(
            items = restoredItems,
            lastUpdatedTime = parsed.lastUpdatedTime,
        )
    }

    override suspend fun saveCachedSubassemblies(snapshot: CachedSubassembliesSnapshot) {
        val payload = CachedSnapshotJson(
            lastUpdatedTime = snapshot.lastUpdatedTime,
            items = snapshot.items.map { item ->
                CachedSubassemblyRecord(
                    id = item.id,
                    componentName = item.componentName,
                    prototypeCode = item.prototypeCode,
                    year = item.year,
                    monthCode = item.month.code,
                    monthName = item.month.name,
                    monthOrder = item.month.order,
                    statusName = item.status.name,
                    statusLabel = item.statusLabel,
                    imageUrl = item.imageUrl,
                    cliente = item.cliente,
                    entryDate = item.entryDate,
                    statusHistory = item.statusHistory.map { historyEntry ->
                        CachedStatusHistoryRecord(
                            statusName = historyEntry.status.name,
                            statusLabel = historyEntry.statusLabel,
                            date = historyEntry.date,
                        )
                    },
                    detainReason = item.detainReason,
                    statusStampName = item.statusStampType.name,
                )
            },
        )
        val json = runCatching { snapshotAdapter.toJson(payload) }.getOrNull() ?: return
        appContext.filterDataStore.edit { prefs ->
            prefs[KEY_CACHED_DATA_JSON] = json
        }
    }

    private companion object {
        val KEY_YEAR = intPreferencesKey("selected_year")
        val KEY_MONTH_CODE = stringPreferencesKey("selected_month_code")
        val KEY_PROTOTYPE_CODE = stringPreferencesKey("selected_prototype_code")
        val KEY_CLIENTE = stringPreferencesKey("selected_cliente")
        val KEY_MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val KEY_CACHED_DATA_JSON = stringPreferencesKey("cached_subassemblies_json")

        val moshi: Moshi by lazy {
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
        }
        val snapshotAdapter by lazy {
            moshi.adapter(CachedSnapshotJson::class.java)
        }
    }
}
