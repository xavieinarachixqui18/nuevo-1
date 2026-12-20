package com.example

import com.example.data.InMemoryFilterPreferences
import com.example.data.SubassemblyRepository
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.GitHubAppUpdateChecker
import com.example.data.remote.PrototypeApiService
import com.example.data.remote.QueretaroNow
import com.example.data.remote.QueretaroTimeProvider
import com.example.data.remote.RemoteQueretaroTimeProvider
import com.example.data.remote.StatusHistoryDto
import com.example.data.remote.SubassemblyDto
import com.example.data.remote.SystemQueretaroTimeProvider
import com.example.data.remote.TimeApiZoneDto
import com.example.data.remote.UpdateCheckResult
import com.example.domain.PrototypeParser
import com.example.domain.StatusStampType
import com.example.domain.SubassemblyItem
import com.example.domain.ValidationStatus
import com.example.ui.MainViewModel
import com.example.ui.UpdateFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrototypeParserAndViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `parse all 12 month codes and years accurately`() {
        val cases = listOf(
            "PR26-001EN" to (2026 to "Enero"),
            "PR26-002FB" to (2026 to "Febrero"),
            "PR26-003MZ" to (2026 to "Marzo"),
            "PR26-004AB" to (2026 to "Abril"),
            "PR26-005MY" to (2026 to "Mayo"),
            "PR26-006JN" to (2026 to "Junio"),
            "PR26-007JL" to (2026 to "Julio"),
            "PR26-008AG" to (2026 to "Agosto"),
            "PR26-009SP" to (2026 to "Septiembre"),
            "PR26-010OCT" to (2026 to "Octubre"),
            "PR25-011NV" to (2025 to "Noviembre"),
            "PR26-003DC" to (2026 to "Diciembre"),
        )

        cases.forEach { (code, expected) ->
            val parsed = PrototypeParser.parsePrototypeCode(code)
            assertNotNull("Expected $code to parse", parsed)
            assertEquals(expected.first, parsed!!.year)
            assertEquals(expected.second, parsed.month.name)
        }
    }

    @Test
    fun `parse status maps VALIDADO, NO REVISADO, DETENIDO, MANUFACTURA, and INGENIERIA`() {
        assertEquals(ValidationStatus.VALIDADO to "VALIDADO", PrototypeParser.parseStatus("VALIDADO"))
        assertEquals(ValidationStatus.NO_REVISADO to "NO REVISADO", PrototypeParser.parseStatus("NO REVISADO"))
        assertEquals(ValidationStatus.DETENIDO to "DETENIDO", PrototypeParser.parseStatus("DETENIDO"))
        assertEquals(
            ValidationStatus.DETENIDO to "DETENIDO",
            PrototypeParser.parseStatus("DETENIDO DIMENSIONES"),
        )
        assertEquals(
            ValidationStatus.DETENIDO to "DETENIDO",
            PrototypeParser.parseStatus("MANUFACTURA"),
        )
        assertEquals(
            ValidationStatus.DETENIDO to "DETENIDO",
            PrototypeParser.parseStatus("ingeniería"),
        )
        assertEquals(
            ValidationStatus.DETENIDO to "DETENIDO",
            PrototypeParser.parseStatus("USE AS IS MFG"),
        )
        assertEquals(
            ValidationStatus.DETENIDO to "DETENIDO",
            PrototypeParser.parseStatus("use as is ing"),
        )
        assertEquals(
            ValidationStatus.OTRO to "ACTUALIZACIÓN INGENIERÍA",
            PrototypeParser.parseStatus("ACTUALIZACIÓN INGENIERÍA"),
        )

        assertEquals(StatusStampType.MANUFACTURA, PrototypeParser.parseStatusStamp("manufactura"))
        assertEquals(StatusStampType.MANUFACTURA, PrototypeParser.parseStatusStamp("USE AS IS MFG"))
        assertEquals(StatusStampType.INGENIERIA, PrototypeParser.parseStatusStamp("INGENIERÍA"))
        assertEquals(StatusStampType.INGENIERIA, PrototypeParser.parseStatusStamp("ingenieria"))
        assertEquals(StatusStampType.INGENIERIA, PrototypeParser.parseStatusStamp("use as is ing"))
        assertEquals(StatusStampType.NONE, PrototypeParser.parseStatusStamp("DETENIDO"))
        assertEquals(StatusStampType.NONE, PrototypeParser.parseStatusStamp("VALIDADO"))
    }

    @Test
    fun `detenido heartbeat starts red normal size, pulses yellow enlarged, and returns to red normal size`() {
        val start = com.example.ui.SubassemblyAdapter.evaluateHeartbeat(0f)
        assertEquals(0f, start.first, 0.001f)
        assertEquals(1f, start.second, 0.001f)

        val peak = com.example.ui.SubassemblyAdapter.evaluateHeartbeat(0.15f)
        assertTrue(peak.first > 0.9f)
        assertTrue(peak.second > 1.05f)

        val rest = com.example.ui.SubassemblyAdapter.evaluateHeartbeat(0.85f)
        assertEquals(0f, rest.first, 0.001f)
        assertEquals(1f, rest.second, 0.001f)
    }

    @Test
    fun `validado twinkle and acceptance stars oscillate smoothly and return to rest`() {
        val start = com.example.ui.SubassemblyAdapter.evaluateValidadoTwinkle(0f)
        assertEquals(0f, start.first, 0.001f)
        assertEquals(1f, start.second, 0.001f)

        val peak = com.example.ui.SubassemblyAdapter.evaluateValidadoTwinkle(0.20f)
        assertTrue(peak.first > 0.9f)
        assertTrue(peak.second < 0.9f)

        val starPeak = com.example.ui.SubassemblyAdapter.evaluateStarBlink(0.25f, 0f)
        assertEquals(1f, starPeak.first, 0.001f)
        assertEquals(1.2f, starPeak.second, 0.001f)

        val starRest = com.example.ui.SubassemblyAdapter.evaluateStarBlink(0.75f, 0f)
        assertEquals(0.12f, starRest.first, 0.001f)
        assertEquals(0.42f, starRest.second, 0.001f)
    }

    @Test
    fun `parseEntryDate normalizes ISO, dmy, and JS date strings to dd_MM_yyyy`() {
        assertEquals("09/12/2026", PrototypeParser.parseEntryDate("09/12/2026"))
        assertEquals("09/12/2026", PrototypeParser.parseEntryDate("9/12/2026"))
        assertEquals("09/12/2026", PrototypeParser.parseEntryDate("2026-12-09"))
        assertEquals("09/12/2026", PrototypeParser.parseEntryDate("2026-12-09T06:00:00.000Z"))
        assertEquals("09/12/2026", PrototypeParser.parseEntryDate("Wed Dec 09 2026 00:00:00 GMT-0600"))
        assertEquals("", PrototypeParser.parseEntryDate("   "))
    }

    @Test
    fun `QueretaroTimeProvider formats timeapi DTO and system clock in America_Mexico_City`() = runTest {
        val fromDto = RemoteQueretaroTimeProvider.formatFromDto(
            TimeApiZoneDto(year = 2026, month = 12, day = 9, hour = 12, minute = 18, seconds = 5),
        )
        assertEquals(QueretaroNow("09/12/2026 12:18", "09/12 12:18:05"), fromDto)

        // 2026-12-09T18:18:05Z -> 12:18:05 en Querétaro (UTC-6)
        val fixedUtcMillis = 1796840285000L
        val systemNow = SystemQueretaroTimeProvider { fixedUtcMillis }.getCurrentTime()
        assertEquals("09/12/2026 12:18", systemNow.entryStamp)
        assertEquals("09/12 12:18:05", systemNow.headerStamp)
    }

    @Test
    fun `cascading filters update months, prototypes, automatic cliente display, entryDate, and components`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
                SubassemblyDto("VALVULA", "PR26-003DC", "DETENIDO DIMENSIONES", "https://example.com/2.jpg", "JCI"),
                SubassemblyDto("SENSOR", "PR26-001NV", "NO REVISADO", "https://example.com/3.jpg", "LG"),
                SubassemblyDto("BOMBA", "PR25-002EN", "VALIDADO", "https://example.com/4.jpg", "MABE"),
            )
        }
        val fixedTimeProvider = object : QueretaroTimeProvider {
            override suspend fun getCurrentTime() = QueretaroNow("09/12/2026 12:18", "09/12 12:18:00")
        }

        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            timeProvider = fixedTimeProvider,
        )
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(listOf(2026, 2025), state.availableYears)

        viewModel.selectYear(2026)
        state = viewModel.uiState.value
        assertEquals(listOf("Noviembre", "Diciembre"), state.availableMonths.map { it.name })
        assertNull(state.selectedMonth)
        assertNull(state.selectedCliente)

        val december = state.availableMonths.first { it.code == "DC" }
        viewModel.selectMonth(december)
        state = viewModel.uiState.value
        assertEquals(listOf("PR26-003DC"), state.availablePrototypes)
        assertNull(state.selectedCliente)

        // Al seleccionar PR26-003DC muestra inmediatamente componentes, horario Querétaro y cliente (JCI)
        viewModel.selectPrototype("PR26-003DC")
        state = viewModel.uiState.value
        assertEquals("JCI", state.selectedCliente)
        assertEquals(2, state.filteredComponents.size)
        assertEquals("09/12/2026 12:18", state.filteredComponents[0].entryDate)
        assertEquals("09/12/2026 12:18", state.filteredComponents[1].entryDate)
        assertEquals(1, state.validadoCount)
        assertEquals(0, state.noRevisadoCount)
        assertEquals(1, state.detenidoCount)
    }

    @Test
    fun `refresh preserves timestamp for unchanged status and updates only changed or new components`() = runTest {
        var serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
            SubassemblyDto("VALVULA", "PR26-003DC", "NO REVISADO", "https://example.com/2.jpg", "JCI"),
        )
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = serverItems
        }
        var currentNow = QueretaroNow("09/12/2026 12:18", "09/12 12:18:00")
        val timeProvider = object : QueretaroTimeProvider {
            override suspend fun getCurrentTime() = currentNow
        }
        val prefs = InMemoryFilterPreferences()

        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = prefs,
            timeProvider = timeProvider,
        )
        advanceUntilIdle()
        viewModel.selectYear(2026)
        viewModel.selectMonth(viewModel.uiState.value.availableMonths.first { it.code == "DC" })
        viewModel.selectPrototype("PR26-003DC")

        // Más tarde en Querétaro: VALVULA cambia de estatus y se agrega TUBO; MANIFOLD sigue igual
        currentNow = QueretaroNow("09/12/2026 15:40", "09/12 15:40:00")
        serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
            SubassemblyDto("VALVULA", "PR26-003DC", "VALIDADO", "https://example.com/2.jpg", "JCI"),
            SubassemblyDto("TUBO", "PR26-003DC", "DETENIDO DIMENSIONES", "https://example.com/3.jpg", "JCI"),
        )
        viewModel.refresh()
        advanceUntilIdle()

        val components = viewModel.uiState.value.filteredComponents
        assertEquals(3, components.size)
        assertEquals("09/12/2026 12:18", components[0].entryDate) // MANIFOLD conservó su hora original
        assertEquals(1, components[0].statusHistory.size)
        assertEquals(ValidationStatus.VALIDADO, components[0].statusHistory[0].status)
        assertEquals("09/12/2026 12:18", components[0].statusHistory[0].date)

        assertEquals("09/12/2026 15:40", components[1].entryDate) // VALVULA cambió estatus -> nueva hora + historial
        assertEquals(2, components[1].statusHistory.size)
        assertEquals(ValidationStatus.VALIDADO, components[1].statusHistory[0].status)
        assertEquals("09/12/2026 15:40", components[1].statusHistory[0].date)
        assertEquals(ValidationStatus.NO_REVISADO, components[1].statusHistory[1].status)
        assertEquals("09/12/2026 12:18", components[1].statusHistory[1].date)

        assertEquals("09/12/2026 15:40", components[2].entryDate) // TUBO es nuevo -> nueva hora
        assertEquals(1, components[2].statusHistory.size)
        assertEquals(ValidationStatus.DETENIDO, components[2].statusHistory[0].status)
    }

    @Test
    fun `last selection in dropdowns persists and restores in a new ViewModel instance`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
                SubassemblyDto("VALVULA", "PR26-003DC", "DETENIDO", "https://example.com/2.jpg", "JCI"),
                SubassemblyDto("SENSOR", "PR26-001NV", "NO REVISADO", "https://example.com/3.jpg", "LG"),
            )
        }
        val prefs = InMemoryFilterPreferences()

        val firstSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()

        firstSession.selectYear(2026)
        val december = firstSession.uiState.value.availableMonths.first { it.code == "DC" }
        firstSession.selectMonth(december)
        firstSession.selectPrototype("PR26-003DC")
        advanceUntilIdle()

        // Simula reapertura de la app creando un nuevo ViewModel con el mismo almacenamiento
        val secondSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()

        val restored = secondSession.uiState.value
        assertEquals(2026, restored.selectedYear)
        assertEquals("DC", restored.selectedMonth?.code)
        assertEquals("PR26-003DC", restored.selectedPrototype)
        assertEquals("JCI", restored.selectedCliente)
        assertEquals(2, restored.filteredComponents.size)
        assertEquals(true, restored.isMusicEnabled)

        secondSession.toggleMusic()
        advanceUntilIdle()
        assertEquals(false, secondSession.uiState.value.isMusicEnabled)

        val thirdSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()
        assertEquals(false, thirdSession.uiState.value.isMusicEnabled)
    }

    @Test
    fun `reopening app uses cached data without network call and updates only on manual refresh`() = runTest {
        var fetchCalls = 0
        var serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
        )
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> {
                fetchCalls++
                return serverItems
            }
        }
        val prefs = InMemoryFilterPreferences()

        // Primera apertura: consulta el servidor y guarda caché
        val firstSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertEquals(1, firstSession.uiState.value.totalRecordsLoaded)

        firstSession.selectYear(2026)
        val december = firstSession.uiState.value.availableMonths.first { it.code == "DC" }
        firstSession.selectMonth(december)
        firstSession.selectPrototype("PR26-003DC")
        advanceUntilIdle()

        // Cambian los datos en el servidor mientras la app está cerrada
        serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
            SubassemblyDto("COMPRESOR", "PR26-003DC", "DETENIDO", "https://example.com/2.jpg", "JCI"),
        )

        // Segunda apertura: debe cargar la última información guardada SIN llamar a la API
        val secondSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertEquals(1, secondSession.uiState.value.totalRecordsLoaded)
        assertEquals(1, secondSession.uiState.value.filteredComponents.size)
        assertEquals("JCI", secondSession.uiState.value.selectedCliente)

        // Solo al presionar ACTUALIZAR (refresh) vuelve a consultar al servidor y actualiza la caché
        secondSession.refresh()
        advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertEquals(2, secondSession.uiState.value.totalRecordsLoaded)
        assertEquals(2, secondSession.uiState.value.filteredComponents.size)
        assertEquals(1, secondSession.uiState.value.detenidoCount)

        // Tercera apertura: ya refleja los 2 componentes guardados sin volver a consultar red
        val thirdSession = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertEquals(2, thirdSession.uiState.value.totalRecordsLoaded)
    }

    @Test
    fun `manual refresh failure preserves cached records and selected prototype`() = runTest {
        var shouldFail = false
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> {
                if (shouldFail) throw RuntimeException("Sin conexión")
                return listOf(
                    SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
                )
            }
        }
        val prefs = InMemoryFilterPreferences()

        val session = MainViewModel(SubassemblyRepository(fakeService, testDispatcher), prefs)
        advanceUntilIdle()
        session.selectYear(2026)
        val december = session.uiState.value.availableMonths.first { it.code == "DC" }
        session.selectMonth(december)
        session.selectPrototype("PR26-003DC")
        advanceUntilIdle()

        shouldFail = true
        session.refresh()
        advanceUntilIdle()

        val state = session.uiState.value
        assertEquals("Sin conexión", state.errorMessage)
        assertEquals(1, state.totalRecordsLoaded)
        assertEquals(1, state.filteredComponents.size)
        assertEquals("JCI", state.selectedCliente)
    }

    @Test
    fun `isNewerVersion compares semantic version tags accurately`() {
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("v1.10.0", "v1.2.0"))
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertFalse(GitHubAppUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubAppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(GitHubAppUpdateChecker.isNewerVersion("", "1.0.0"))
    }

    @Test
    fun `automatic startup update check exposes available update and supports dialog dismissal`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = emptyList()
        }
        val expectedUpdate = AppUpdateInfo(
            latestVersion = "1.0.2",
            tagName = "v1.0.2",
            downloadUrl = "https://github.com/xavieinarachixqui18/nuevo-1/releases/download/v1.0.2/app-release.apk",
            releaseNotes = "Mejoras de estatus",
        )
        val fakeUpdater = object : AppUpdateChecker {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.UpdateAvailable(expectedUpdate)
        }

        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
            updateChecker = fakeUpdater,
        )
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(expectedUpdate, state.availableUpdate)
        assertTrue(state.shouldShowUpdateDialog)
        assertFalse(state.isCheckingUpdate)
        assertNull(state.updateFeedback)

        viewModel.dismissUpdateDialog()
        state = viewModel.uiState.value
        assertFalse(state.shouldShowUpdateDialog)
        assertEquals(expectedUpdate, state.availableUpdate)
    }

    @Test
    fun `manual update check reports up to date or error feedback only on user request`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = emptyList()
        }
        var nextResult: UpdateCheckResult = UpdateCheckResult.Error("Sin red")
        val fakeUpdater = object : AppUpdateChecker {
            override suspend fun checkForUpdate(): UpdateCheckResult = nextResult
        }

        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
            updateChecker = fakeUpdater,
        )
        advanceUntilIdle()

        // El chequeo automático silencioso no muestra errores de red como feedback
        assertNull(viewModel.uiState.value.updateFeedback)

        // Al verificar manualmente cuando está al día, sí emite feedback
        nextResult = UpdateCheckResult.UpToDate("1.0.0")
        viewModel.checkForUpdates(userInitiated = true)
        advanceUntilIdle()

        assertEquals(UpdateFeedback.UpToDate("1.0.0"), viewModel.uiState.value.updateFeedback)
        assertNull(viewModel.uiState.value.availableUpdate)

        viewModel.clearUpdateFeedback()
        assertNull(viewModel.uiState.value.updateFeedback)
    }

    @Test
    fun `server-provided historial and fechaCambio override local history fallback`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto(
                    componente = "MANIFOLD",
                    prototipo = "PR26-003DC",
                    estatus = "VALIDADO",
                    imagen = "https://example.com/1.jpg",
                    cliente = "JCI",
                    fechaCambio = "10/12/2026 14:20",
                    historial = listOf(
                        StatusHistoryDto(estatus = "VALIDADO", fecha = "10/12/2026 14:20"),
                        StatusHistoryDto(estatus = "DETENIDO", fecha = "10/12/2026 11:05"),
                        StatusHistoryDto(estatus = "NO REVISADO", fecha = "09/12/2026 09:00"),
                    ),
                ),
            )
        }
        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
        )
        advanceUntilIdle()
        viewModel.selectYear(2026)
        viewModel.selectMonth(viewModel.uiState.value.availableMonths.first { it.code == "DC" })
        viewModel.selectPrototype("PR26-003DC")

        val item = viewModel.uiState.value.filteredComponents.single()
        assertEquals("10/12/2026 14:20", item.entryDate)
        assertEquals(3, item.statusHistory.size)
        assertEquals(ValidationStatus.VALIDADO, item.statusHistory[0].status)
        assertEquals(ValidationStatus.DETENIDO, item.statusHistory[1].status)
        assertEquals("DETENIDO", item.statusHistory[1].statusLabel)
        assertEquals(ValidationStatus.NO_REVISADO, item.statusHistory[2].status)
    }

    @Test
    fun `buildMonthlyDetainedSummary returns only months with detained items and lists detained subassemblies with reason`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("PUERTA", "PR26-010DC", "DETENIDO", "https://example.com/10.jpg", "MABE", motivo = "Falta tornillería"),
                SubassemblyDto("VALVULA", "PR26-002DC", "DETENIDO DIMENSIONES", "https://example.com/2.jpg", "MABE", motivo = "Barreno fuera de tolerancia"),
                SubassemblyDto("MANIFOLD", "PR26-003DC", "DETENIDO", "https://example.com/3.jpg", "JCI", motivo = "Pendiente proveedor"),
                SubassemblyDto("COMPRESOR", "PR26-003DC", "DETENIDO", "https://example.com/3b.jpg", "JCI"),
                SubassemblyDto("SENSOR", "PR26-004DC", "VALIDADO", "https://example.com/4.jpg", "LG"),
                SubassemblyDto("MOTOR", "PR26-001EN", "DETENIDO", "https://example.com/1.jpg", "LG", motivo = "Ruido en prueba"),
                SubassemblyDto("BOMBA", "PR25-002EN", "DETENIDO", "https://example.com/old.jpg", "MABE", motivo = "Revisión año previo"),
            )
        }
        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
        )
        advanceUntilIdle()
        viewModel.selectYear(2026)

        val state = viewModel.uiState.value
        assertEquals(2026, state.detailYear)
        assertEquals(listOf("EN", "DC"), state.monthlyDetainedSummary.map { it.month.code })

        val jan = state.monthlyDetainedSummary.first { it.month.code == "EN" }
        assertEquals(listOf("PR26-001EN"), jan.detainedPrototypes.map { it.prototypeCode })
        assertEquals(listOf("MOTOR"), jan.detainedPrototypes[0].detainedComponents)
        assertEquals("Ruido en prueba", jan.detainedPrototypes[0].detainedItems[0].reason)

        val dec = state.monthlyDetainedSummary.first { it.month.code == "DC" }
        assertEquals(
            listOf("PR26-002DC", "PR26-003DC", "PR26-010DC"),
            dec.detainedPrototypes.map { it.prototypeCode },
        )
        assertEquals(listOf("VALVULA"), dec.detainedPrototypes[0].detainedComponents)
        assertEquals("Barreno fuera de tolerancia", dec.detainedPrototypes[0].detainedItems[0].reason)
        assertEquals(listOf("MANIFOLD", "COMPRESOR"), dec.detainedPrototypes[1].detainedComponents)
        assertEquals("Pendiente proveedor", dec.detainedPrototypes[1].detainedItems[0].reason)
        assertEquals("", dec.detainedPrototypes[1].detainedItems[1].reason)
        assertEquals(2, dec.detainedPrototypes[1].detainedCount)

        viewModel.selectPrototypeFromDetail(2026, dec.month, "PR26-003DC")
        val afterJump = viewModel.uiState.value
        assertEquals(2026, afterJump.selectedYear)
        assertEquals("DC", afterJump.selectedMonth?.code)
        assertEquals("PR26-003DC", afterJump.selectedPrototype)
        assertEquals("JCI", afterJump.selectedCliente)
        assertEquals(2, afterJump.filteredComponents.size)
    }

    @Test
    fun `AnimatedPotrotiposHorseView turns head forward every 10s, paws front legs, and keeps POTROTIPOS text static`() {
        // Cada 10s mira hacia el frente (~1.2s y ~11.2s) y vuelve a perfil (~5.0s)
        assertEquals(1f, com.example.ui.AnimatedPotrotiposHorseView.evaluateFrontLookFactor(1.2f), 0.001f)
        assertEquals(1f, com.example.ui.AnimatedPotrotiposHorseView.evaluateFrontLookFactor(11.2f), 0.001f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.evaluateFrontLookFactor(5.0f), 0.001f)

        // Patas delanteras relinchan y cabeza asiente suavemente
        assertTrue(kotlin.math.abs(com.example.ui.AnimatedPotrotiposHorseView.evaluateFrontLegAngleRad(0.55f, true)) > 0.02f)
        assertTrue(kotlin.math.abs(com.example.ui.AnimatedPotrotiposHorseView.evaluateHeadAngleRad(0.35f)) > 0.01f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.evaluateHeadAngleRad(3.1f), 0.0001f)

        // Regiones de cabeza, patas delanteras, crines y cola tienen peso positivo
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.headWeight(0.30f, 0.18f) > 0.5f)
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.frontLegWeight(0.24f, 0.48f) > 0.5f)
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.maneWeight(0.50f, 0.22f) > 0.5f)
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.tailWeight(0.80f, 0.52f) > 0.5f)

        // Texto inferior POTROTIPOS (v > 0.72) permanece completamente quieto
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.headWeight(0.30f, 0.80f), 0.0001f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.frontLegWeight(0.24f, 0.76f), 0.0001f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.maneWeight(0.50f, 0.80f), 0.0001f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.tailWeight(0.80f, 0.80f), 0.0001f)
    }

    @Test
    fun `moshi parses live apps script json motivo into monthly detained summary`() = runTest {
        val rawJson = """
            [
              {"componente":"MANIFOLD","prototipo":"PR26-011DC","estatus":"DETENIDO","imagen":"","cliente":"JCI","motivo":"Dimension de cople a centro de cabezal FE","fechaCambio":"10/12/2026 17:56","historial":[{"estatus":"DETENIDO","fecha":"10/12/2026 17:56"}]},
              {"componente":"CABECERA ENCODAR","prototipo":"PR26-012DC","estatus":"DETENIDO","imagen":"","cliente":"NIDEC","motivo":"Rebabas","fechaCambio":"15/12/2026 15:47","historial":[{"estatus":"DETENIDO","fecha":"15/12/2026 15:47"}]}
            ]
        """.trimIndent()
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val listType = com.squareup.moshi.Types.newParameterizedType(List::class.java, SubassemblyDto::class.java)
        val adapter = moshi.adapter<List<SubassemblyDto>>(listType)
        val dtos = adapter.fromJson(rawJson).orEmpty()

        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = dtos
        }
        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
        )
        advanceUntilIdle()

        val summary = viewModel.uiState.value.monthlyDetainedSummary
        assertEquals(1, summary.size)
        val dec = summary.first()
        assertEquals("Dimension de cople a centro de cabezal FE", dec.detainedPrototypes[0].detainedItems[0].reason)
        assertEquals("Rebabas", dec.detainedPrototypes[1].detainedItems[0].reason)
    }

    @Test
    fun `horse tap reaction shakes and rears body while keeping POTROTIPOS text static and synthesizing neigh audio`() {
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionEnvelope(-1f), 0.0001f)
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionEnvelope(0.25f) > 0.7f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionEnvelope(1.30f), 0.0001f)

        val (shakeX, shakeY) = com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionShakeOffset(0.20f)
        assertTrue(kotlin.math.abs(shakeX) > 0.005f)
        assertTrue(kotlin.math.abs(shakeY) > 0.005f)
        assertTrue(kotlin.math.abs(com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionHeadAngleRad(0.25f)) > 0.05f)
        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.evaluateReactionLegAngleRad(0.25f) > 0.05f)

        assertTrue(com.example.ui.AnimatedPotrotiposHorseView.bodyWeight(0.45f, 0.35f) > 0.8f)
        assertEquals(0f, com.example.ui.AnimatedPotrotiposHorseView.bodyWeight(0.45f, 0.76f), 0.0001f)

        val pcm = com.example.audio.HorseNeighPlayer.synthesizeNeighSamples()
        assertTrue(pcm.size > com.example.audio.HorseNeighPlayer.SAMPLE_RATE)
        assertTrue(pcm.any { kotlin.math.abs(it.toInt()) > 5000 })
    }

    @Test
    fun `USE AS IS MFG and USE AS IS ING are excluded from monthly summary while plain DETENIDO remains`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("CABECERA", "PR26-005DC", "USE AS IS MFG", "https://example.com/1.jpg", "JCI", motivo = "Tolerancia menor"),
                SubassemblyDto("TUBO", "PR26-006DC", "use as is ING", "https://example.com/2.jpg", "NIDEC", motivo = "Ajuste de plano"),
                SubassemblyDto("BRIDA", "PR26-007DC", "DETENIDO", "https://example.com/4.jpg", "JCI", motivo = "Espera ajuste"),
                SubassemblyDto("ALETAS", "PR26-005DC", "VALIDADO", "https://example.com/3.jpg", "JCI"),
            )
        }
        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
        )
        advanceUntilIdle()

        viewModel.selectYear(2026)
        viewModel.selectMonth(viewModel.uiState.value.availableMonths.first { it.code == "DC" })
        viewModel.selectPrototype("PR26-005DC")

        val state = viewModel.uiState.value
        assertEquals(1, state.validadoCount)
        assertEquals(1, state.detenidoCount)
        val mfgItem = state.filteredComponents.first { it.componentName == "CABECERA" }
        assertEquals(ValidationStatus.DETENIDO, mfgItem.status)
        assertEquals("DETENIDO", mfgItem.statusLabel)
        assertEquals(StatusStampType.MANUFACTURA, mfgItem.statusStampType)

        val dec = state.monthlyDetainedSummary.single()
        assertEquals(listOf("PR26-007DC"), dec.detainedPrototypes.map { it.prototypeCode })
        assertEquals(listOf("BRIDA"), dec.detainedPrototypes.single().detainedComponents)
        assertTrue(dec.detainedPrototypes.single().stampTypes.isEmpty())
    }

    @Test
    fun `buildDetainedYearStats excludes stamped items and aggregates remaining detained rankings accurately`() {
        val dec = PrototypeParser.monthForCode("DC")!!
        val nov = PrototypeParser.monthForCode("NV")!!
        val items = listOf(
            SubassemblyItem(
                id = "1", componentName = "MANIFOLD", prototypeCode = "PR26-001DC",
                year = 2026, month = dec, status = ValidationStatus.DETENIDO, statusLabel = "DETENIDO",
                imageUrl = "", detainReason = "Falta de plano",
            ),
            SubassemblyItem(
                id = "2", componentName = "MANIFOLD", prototypeCode = "PR26-002DC",
                year = 2026, month = dec, status = ValidationStatus.DETENIDO, statusLabel = "DETENIDO",
                imageUrl = "", detainReason = "falta de plano ",
            ),
            SubassemblyItem(
                id = "3", componentName = "VALVULA", prototypeCode = "PR26-003NV",
                year = 2026, month = nov, status = ValidationStatus.DETENIDO, statusLabel = "DETENIDO",
                imageUrl = "", detainReason = "Tolerancia", statusStampType = StatusStampType.MANUFACTURA,
            ),
            SubassemblyItem(
                id = "4", componentName = "BRIDA", prototypeCode = "PR26-004NV",
                year = 2026, month = nov, status = ValidationStatus.DETENIDO, statusLabel = "DETENIDO",
                imageUrl = "", detainReason = "",
            ),
            SubassemblyItem(
                id = "5", componentName = "ALETAS", prototypeCode = "PR26-001DC",
                year = 2026, month = dec, status = ValidationStatus.VALIDADO, statusLabel = "VALIDADO",
                imageUrl = "",
            ),
        )

        val stats = PrototypeParser.buildDetainedYearStats(items, 2026)
        assertEquals(3, stats.totalDetainedCount)
        assertEquals(3, stats.affectedPrototypesCount)
        assertEquals(2, stats.distinctComponentsCount)
        assertEquals(1, stats.distinctReasonsCount)

        assertEquals("MANIFOLD", stats.componentStats.first().componentName)
        assertEquals(2, stats.componentStats.first().count)
        assertEquals(67, stats.componentStats.first().percentage)
        assertEquals(2, stats.componentStats.first().prototypeCount)

        assertEquals(2, stats.reasonStats.first().count)
        assertEquals(67, stats.reasonStats.first().percentage)
        assertTrue(stats.reasonStats.any { it.isUnspecified && it.reasonLabel == "Sin motivo especificado" && it.count == 1 })

        assertEquals(0f, com.example.ui.SubassemblyAdapter.evaluateStampInkFraction(0f), 0.001f)
        assertEquals(1f, com.example.ui.SubassemblyAdapter.evaluateStampInkFraction(0.25f), 0.001f)
        assertEquals(0f, com.example.ui.SubassemblyAdapter.evaluateStampInkFraction(0.50f), 0.001f)
        assertEquals(1f, com.example.ui.SubassemblyAdapter.evaluateStampScale(0f), 0.001f)
        assertEquals(1.15f, com.example.ui.SubassemblyAdapter.evaluateStampScale(0.25f), 0.001f)
        assertEquals(1f, com.example.ui.SubassemblyAdapter.evaluateStampScale(0.50f), 0.001f)
    }

    @Test
    fun `detectStatusChanges and ViewModel refresh emit events only when a status actually changes`() = runTest {
        var serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-011DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
            SubassemblyDto("TUBO", "PR26-011DC", "NO REVISADO", "https://example.com/2.jpg", "JCI"),
        )
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = serverItems
        }
        val viewModel = MainViewModel(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            filterPreferences = InMemoryFilterPreferences(),
        )
        val collected = mutableListOf<List<com.example.domain.StatusChangeEvent>>()
        val job = backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            viewModel.statusChangeEvents.collect { collected.add(it) }
        }
        advanceUntilIdle()
        assertTrue(collected.isEmpty())

        // Refresh sin cambios -> no emite evento
        viewModel.refresh(silent = true)
        advanceUntilIdle()
        assertTrue(collected.isEmpty())

        // Cambia TUBO a DETENIDO y MANIFOLD a MANUFACTURA -> emite 2 cambios
        serverItems = listOf(
            SubassemblyDto("MANIFOLD", "PR26-011DC", "MANUFACTURA", "https://example.com/1.jpg", "JCI"),
            SubassemblyDto("TUBO", "PR26-011DC", "DETENIDO", "https://example.com/2.jpg", "JCI", motivo = "Rebabas"),
        )
        viewModel.refresh(silent = true)
        advanceUntilIdle()

        assertEquals(1, collected.size)
        val events = collected.single()
        assertEquals(2, events.size)
        assertEquals("VALIDADO", events[0].previousStatusLabel)
        assertEquals("USE AS IS MFG", events[0].newStatusLabel)
        assertEquals("NO REVISADO", events[1].previousStatusLabel)
        assertEquals("DETENIDO", events[1].newStatusLabel)
        assertEquals("Rebabas", events[1].detainReason)
        job.cancel()
    }
}

