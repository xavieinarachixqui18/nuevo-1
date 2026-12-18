package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CachedSubassembliesSnapshot
import com.example.data.FilterPreferences
import com.example.data.InMemoryFilterPreferences
import com.example.data.SavedFilterSelection
import com.example.data.SubassemblyRepository
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.NoOpAppUpdateChecker
import com.example.data.remote.QueretaroTimeProvider
import com.example.data.remote.SystemQueretaroTimeProvider
import com.example.data.remote.UpdateCheckResult
import com.example.domain.DetainedYearStats
import com.example.domain.MonthInfo
import com.example.domain.MonthlyDetainedSummary
import com.example.domain.PrototypeParser
import com.example.domain.StatusHistoryEntry
import com.example.domain.SubassemblyItem
import com.example.domain.ValidationStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class UpdateFeedback {
    data class UpToDate(val currentVersion: String) : UpdateFeedback()
    data class NoReleasesYet(val currentVersion: String) : UpdateFeedback()
    data object CheckError : UpdateFeedback()
}

data class MainUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val totalRecordsLoaded: Int = 0,
    val lastUpdatedTime: String? = null,
    val availableYears: List<Int> = emptyList(),
    val selectedYear: Int? = null,
    val availableMonths: List<MonthInfo> = emptyList(),
    val selectedMonth: MonthInfo? = null,
    val availablePrototypes: List<String> = emptyList(),
    val selectedPrototype: String? = null,
    val selectedCliente: String? = null,
    val filteredComponents: List<SubassemblyItem> = emptyList(),
    val validadoCount: Int = 0,
    val noRevisadoCount: Int = 0,
    val detenidoCount: Int = 0,
    val isMusicEnabled: Boolean = true,
    val availableUpdate: AppUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val shouldShowUpdateDialog: Boolean = false,
    val updateFeedback: UpdateFeedback? = null,
    val detailYear: Int? = null,
    val monthlyDetainedSummary: List<MonthlyDetainedSummary> = emptyList(),
    val detainedYearStats: DetainedYearStats = DetainedYearStats(),
)

class MainViewModel(
    private val repository: SubassemblyRepository = SubassemblyRepository(),
    private val filterPreferences: FilterPreferences = InMemoryFilterPreferences(),
    private val updateChecker: AppUpdateChecker = NoOpAppUpdateChecker,
    private val timeProvider: QueretaroTimeProvider = SystemQueretaroTimeProvider(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState(isLoading = true))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var allItems: List<SubassemblyItem> = emptyList()
    private var hasRestoredSavedSelection: Boolean = false

    init {
        loadInitialData()
        checkForUpdates(userInitiated = false)
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val savedSelection = runCatching { filterPreferences.loadSelection() }.getOrNull()
            val cachedSnapshot = runCatching { filterPreferences.loadCachedSubassemblies() }.getOrNull()

            if (cachedSnapshot != null) {
                val hasMissingTimestamps = cachedSnapshot.items.any { it.entryDate.isBlank() }
                val hasMissingHistory = cachedSnapshot.items.any { it.statusHistory.isEmpty() }
                val resolvedItems = if ((hasMissingTimestamps || hasMissingHistory) && cachedSnapshot.items.isNotEmpty()) {
                    val now = if (hasMissingTimestamps) resolveCurrentQueretaroTime() else null
                    cachedSnapshot.items.map { item ->
                        val resolvedDate = item.entryDate.ifBlank { now?.entryStamp.orEmpty() }
                        val resolvedHistory = item.statusHistory.ifEmpty {
                            if (resolvedDate.isNotBlank()) {
                                listOf(
                                    StatusHistoryEntry(
                                        status = item.status,
                                        statusLabel = item.statusLabel,
                                        date = resolvedDate,
                                    ),
                                )
                            } else {
                                emptyList()
                            }
                        }
                        item.copy(
                            entryDate = resolvedDate,
                            statusHistory = resolvedHistory,
                        )
                    }.also { updated ->
                        runCatching {
                            filterPreferences.saveCachedSubassemblies(
                                CachedSubassembliesSnapshot(
                                    items = updated,
                                    lastUpdatedTime = cachedSnapshot.lastUpdatedTime,
                                ),
                            )
                        }
                    }
                } else {
                    cachedSnapshot.items
                }
                applyLoadedItems(
                    items = resolvedItems,
                    updatedTime = cachedSnapshot.lastUpdatedTime,
                    savedSelection = savedSelection,
                )
            } else {
                fetchFromServer(savedSelection)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val savedSelection = if (!hasRestoredSavedSelection && _uiState.value.selectedYear == null) {
                runCatching { filterPreferences.loadSelection() }.getOrNull()
            } else {
                null
            }
            fetchFromServer(savedSelection)
        }
    }

    private suspend fun fetchFromServer(savedSelection: SavedFilterSelection?) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        repository.getSubassemblies()
            .onSuccess { rawItems ->
                val now = resolveCurrentQueretaroTime()
                val previousItems = allItems.ifEmpty {
                    runCatching { filterPreferences.loadCachedSubassemblies()?.items }.getOrNull().orEmpty()
                }
                val stampedItems = applyStatusTimestamps(
                    newItems = rawItems,
                    previousItems = previousItems,
                    queretaroEntryStamp = now.entryStamp,
                )
                val updatedTime = now.headerStamp
                runCatching {
                    filterPreferences.saveCachedSubassemblies(
                        CachedSubassembliesSnapshot(
                            items = stampedItems,
                            lastUpdatedTime = updatedTime,
                        ),
                    )
                }
                applyLoadedItems(
                    items = stampedItems,
                    updatedTime = updatedTime,
                    savedSelection = savedSelection,
                )
            }
            .onFailure { throwable ->
                val detail = throwable.localizedMessage ?: "Error de red inesperado"
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = detail,
                        isMusicEnabled = savedSelection?.musicEnabled ?: it.isMusicEnabled,
                    )
                }
            }
    }

    private suspend fun resolveCurrentQueretaroTime() =
        runCatching { timeProvider.getCurrentTime() }.getOrNull()
            ?: SystemQueretaroTimeProvider().getCurrentTime()

    private fun applyStatusTimestamps(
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

    private fun keyItemsWithOccurrence(items: List<SubassemblyItem>): List<Pair<String, SubassemblyItem>> {
        val counts = mutableMapOf<String, Int>()
        return items.map { item ->
            val baseKey = "${item.prototypeCode.trim().uppercase()}|${item.componentName.trim().uppercase()}"
            val occurrence = counts.getOrDefault(baseKey, 0)
            counts[baseKey] = occurrence + 1
            "$baseKey|$occurrence" to item
        }
    }

    private fun applyLoadedItems(
        items: List<SubassemblyItem>,
        updatedTime: String,
        savedSelection: SavedFilterSelection?,
    ) {
        allItems = items
        hasRestoredSavedSelection = true
        val years = items.map { it.year }.distinct().sortedDescending()

        val targetYear = _uiState.value.selectedYear ?: savedSelection?.year
        val nextYear = targetYear?.takeIf { it in years }

        val nextMonths = if (nextYear != null) {
            monthsForYear(nextYear)
        } else {
            emptyList()
        }
        val targetMonthCode = _uiState.value.selectedMonth?.code ?: savedSelection?.monthCode
        val nextMonth = targetMonthCode?.let { code ->
            nextMonths.firstOrNull { it.code == code }
        }

        val nextPrototypes = if (nextYear != null && nextMonth != null) {
            prototypesFor(nextYear, nextMonth)
        } else {
            emptyList()
        }
        val targetPrototype = _uiState.value.selectedPrototype ?: savedSelection?.prototypeCode
        val nextPrototype = targetPrototype?.takeIf { it in nextPrototypes }

        val components = if (nextYear != null && nextMonth != null && nextPrototype != null) {
            componentsFor(nextYear, nextMonth, nextPrototype)
        } else {
            emptyList()
        }
        val nextCliente = if (nextPrototype != null) {
            resolveClienteLabel(components)
        } else {
            null
        }

        if (savedSelection != null &&
            (savedSelection.year != nextYear ||
                savedSelection.monthCode != nextMonth?.code ||
                savedSelection.prototypeCode != nextPrototype)
        ) {
            persistSelection(nextYear, nextMonth?.code, nextPrototype)
        }

        val resolvedDetailYear = nextYear ?: years.firstOrNull()
        val detainedSummary = PrototypeParser.buildMonthlyDetainedSummary(items, resolvedDetailYear)
        val yearStats = PrototypeParser.buildDetainedYearStats(items, resolvedDetailYear)

        _uiState.update {
            it.copy(
                isLoading = false,
                errorMessage = null,
                totalRecordsLoaded = items.size,
                lastUpdatedTime = updatedTime,
                availableYears = years,
                selectedYear = nextYear,
                availableMonths = nextMonths,
                selectedMonth = nextMonth,
                availablePrototypes = nextPrototypes,
                selectedPrototype = nextPrototype,
                selectedCliente = nextCliente,
                filteredComponents = components,
                validadoCount = components.count { c -> c.status == ValidationStatus.VALIDADO },
                noRevisadoCount = components.count { c -> c.status == ValidationStatus.NO_REVISADO },
                detenidoCount = components.count { c -> c.status == ValidationStatus.DETENIDO },
                isMusicEnabled = savedSelection?.musicEnabled ?: it.isMusicEnabled,
                detailYear = resolvedDetailYear,
                monthlyDetainedSummary = detainedSummary,
                detainedYearStats = yearStats,
            )
        }
    }

    fun toggleMusic() {
        val nextEnabled = !_uiState.value.isMusicEnabled
        _uiState.update { it.copy(isMusicEnabled = nextEnabled) }
        viewModelScope.launch {
            runCatching {
                filterPreferences.saveMusicEnabled(nextEnabled)
            }
        }
    }

    fun checkForUpdates(userInitiated: Boolean = true) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateFeedback = null,
                )
            }
            when (val result = runCatching { updateChecker.checkForUpdate() }.getOrElse {
                UpdateCheckResult.Error(it.localizedMessage ?: "")
            }) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = result.info,
                            shouldShowUpdateDialog = true,
                            updateFeedback = null,
                        )
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            shouldShowUpdateDialog = false,
                            updateFeedback = if (userInitiated) {
                                UpdateFeedback.UpToDate(result.currentVersion)
                            } else {
                                null
                            },
                        )
                    }
                }

                is UpdateCheckResult.NoReleasesYet -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            shouldShowUpdateDialog = false,
                            updateFeedback = if (userInitiated) {
                                UpdateFeedback.NoReleasesYet(result.currentVersion)
                            } else {
                                null
                            },
                        )
                    }
                }

                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateFeedback = if (userInitiated) UpdateFeedback.CheckError else null,
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(shouldShowUpdateDialog = false) }
    }

    fun clearUpdateFeedback() {
        _uiState.update { it.copy(updateFeedback = null) }
    }

    fun selectYear(year: Int) {
        if (_uiState.value.selectedYear == year) return
        hasRestoredSavedSelection = true
        val months = monthsForYear(year)
        val detainedSummary = PrototypeParser.buildMonthlyDetainedSummary(allItems, year)
        val yearStats = PrototypeParser.buildDetainedYearStats(allItems, year)
        _uiState.update {
            it.copy(
                selectedYear = year,
                availableMonths = months,
                selectedMonth = null,
                availablePrototypes = emptyList(),
                selectedPrototype = null,
                selectedCliente = null,
                filteredComponents = emptyList(),
                validadoCount = 0,
                noRevisadoCount = 0,
                detenidoCount = 0,
                detailYear = year,
                monthlyDetainedSummary = detainedSummary,
                detainedYearStats = yearStats,
            )
        }
        persistSelection(year = year, monthCode = null, prototypeCode = null)
    }

    fun selectMonth(month: MonthInfo) {
        val currentYear = _uiState.value.selectedYear ?: return
        if (_uiState.value.selectedMonth?.code == month.code) return
        hasRestoredSavedSelection = true
        val prototypes = prototypesFor(currentYear, month)
        _uiState.update {
            it.copy(
                selectedYear = currentYear,
                selectedMonth = month,
                availablePrototypes = prototypes,
                selectedPrototype = null,
                selectedCliente = null,
                filteredComponents = emptyList(),
                validadoCount = 0,
                noRevisadoCount = 0,
                detenidoCount = 0,
            )
        }
        persistSelection(year = currentYear, monthCode = month.code, prototypeCode = null)
    }

    fun selectPrototype(prototypeCode: String) {
        val currentYear = _uiState.value.selectedYear ?: return
        val currentMonth = _uiState.value.selectedMonth ?: return
        hasRestoredSavedSelection = true
        val components = componentsFor(currentYear, currentMonth, prototypeCode)
        val clienteLabel = resolveClienteLabel(components)
        _uiState.update {
            it.copy(
                selectedYear = currentYear,
                selectedMonth = currentMonth,
                selectedPrototype = prototypeCode,
                selectedCliente = clienteLabel,
                filteredComponents = components,
                validadoCount = components.count { c -> c.status == ValidationStatus.VALIDADO },
                noRevisadoCount = components.count { c -> c.status == ValidationStatus.NO_REVISADO },
                detenidoCount = components.count { c -> c.status == ValidationStatus.DETENIDO },
            )
        }
        persistSelection(
            year = currentYear,
            monthCode = currentMonth.code,
            prototypeCode = prototypeCode,
        )
    }

    fun selectPrototypeFromDetail(
        year: Int,
        month: MonthInfo,
        prototypeCode: String,
    ) {
        hasRestoredSavedSelection = true
        val months = monthsForYear(year)
        val prototypes = prototypesFor(year, month)
        val components = componentsFor(year, month, prototypeCode)
        val clienteLabel = resolveClienteLabel(components)
        val detainedSummary = PrototypeParser.buildMonthlyDetainedSummary(allItems, year)
        val yearStats = PrototypeParser.buildDetainedYearStats(allItems, year)
        _uiState.update {
            it.copy(
                selectedYear = year,
                availableMonths = months,
                selectedMonth = month,
                availablePrototypes = prototypes,
                selectedPrototype = prototypeCode,
                selectedCliente = clienteLabel,
                filteredComponents = components,
                validadoCount = components.count { c -> c.status == ValidationStatus.VALIDADO },
                noRevisadoCount = components.count { c -> c.status == ValidationStatus.NO_REVISADO },
                detenidoCount = components.count { c -> c.status == ValidationStatus.DETENIDO },
                detailYear = year,
                monthlyDetainedSummary = detainedSummary,
                detainedYearStats = yearStats,
            )
        }
        persistSelection(
            year = year,
            monthCode = month.code,
            prototypeCode = prototypeCode,
        )
    }

    private fun persistSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
    ) {
        viewModelScope.launch {
            runCatching {
                filterPreferences.saveSelection(year, monthCode, prototypeCode)
            }
        }
    }

    private fun resolveClienteLabel(components: List<SubassemblyItem>): String? {
        if (components.isEmpty()) return null
        val namedClients = components
            .map { it.cliente }
            .filter { it.isNotBlank() && it != "SIN CLIENTE" }
            .distinct()
        return if (namedClients.isNotEmpty()) {
            namedClients.joinToString(", ")
        } else {
            "SIN CLIENTE"
        }
    }

    private fun monthsForYear(year: Int): List<MonthInfo> {
        return allItems
            .asSequence()
            .filter { it.year == year }
            .map { it.month }
            .distinctBy { it.code }
            .sortedBy { it.order }
            .toList()
    }

    private fun prototypesFor(year: Int, month: MonthInfo): List<String> {
        return allItems
            .asSequence()
            .filter { it.year == year && it.month.code == month.code }
            .map { it.prototypeCode }
            .distinct()
            .sorted()
            .toList()
    }

    private fun componentsFor(
        year: Int,
        month: MonthInfo,
        prototypeCode: String,
    ): List<SubassemblyItem> {
        return allItems.filter {
            it.year == year &&
                it.month.code == month.code &&
                it.prototypeCode == prototypeCode
        }
    }

    class Factory(
        private val repository: SubassemblyRepository = SubassemblyRepository(),
        private val filterPreferences: FilterPreferences = InMemoryFilterPreferences(),
        private val updateChecker: AppUpdateChecker = NoOpAppUpdateChecker,
        private val timeProvider: QueretaroTimeProvider = SystemQueretaroTimeProvider(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, filterPreferences, updateChecker, timeProvider) as T
        }
    }
}
