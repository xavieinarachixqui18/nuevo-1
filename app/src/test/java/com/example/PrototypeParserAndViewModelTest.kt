package com.example

import com.example.data.InMemoryFilterPreferences
import com.example.data.SubassemblyRepository
import com.example.data.remote.PrototypeApiService
import com.example.data.remote.SubassemblyDto
import com.example.domain.PrototypeParser
import com.example.domain.ValidationStatus
import com.example.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `parse status maps VALIDADO, NO REVISADO, DETENIDO`() {
        assertEquals(ValidationStatus.VALIDADO, PrototypeParser.parseStatus("VALIDADO").first)
        assertEquals(ValidationStatus.NO_REVISADO, PrototypeParser.parseStatus("NO REVISADO").first)
        assertEquals(ValidationStatus.DETENIDO, PrototypeParser.parseStatus("DETENIDO").first)
    }

    @Test
    fun `cascading filters update months, prototypes, automatic cliente display, and components`() = runTest {
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "JCI"),
                SubassemblyDto("VALVULA", "PR26-003DC", "DETENIDO", "https://example.com/2.jpg", "JCI"),
                SubassemblyDto("SENSOR", "PR26-001NV", "NO REVISADO", "https://example.com/3.jpg", "LG"),
                SubassemblyDto("BOMBA", "PR25-002EN", "VALIDADO", "https://example.com/4.jpg", "MABE"),
            )
        }

        val viewModel = MainViewModel(SubassemblyRepository(fakeService, testDispatcher))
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

        // Al seleccionar PR26-003DC muestra inmediatamente componentes y nombre del cliente (JCI)
        viewModel.selectPrototype("PR26-003DC")
        state = viewModel.uiState.value
        assertEquals("JCI", state.selectedCliente)
        assertEquals(2, state.filteredComponents.size)
        assertEquals(1, state.validadoCount)
        assertEquals(0, state.noRevisadoCount)
        assertEquals(1, state.detenidoCount)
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
}
