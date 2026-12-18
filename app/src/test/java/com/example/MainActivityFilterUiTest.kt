package com.example

import android.widget.AutoCompleteTextView
import androidx.recyclerview.widget.RecyclerView
import com.example.data.SubassemblyRepository
import com.example.data.remote.PrototypeApiService
import com.example.data.remote.QueretaroNow
import com.example.data.remote.QueretaroTimeProvider
import com.example.data.remote.SubassemblyDto
import com.example.ui.MainViewModel
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityFilterUiTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val fakeService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("MANIFOLD", "PR26-003DC", "VALIDADO", "https://example.com/1.jpg", "MABE"),
                SubassemblyDto("VALVULA", "PR26-003DC", "DETENIDO", "https://example.com/2.jpg", "MABE", motivo = "Dimensiones fuera de tolerancia"),
                SubassemblyDto("COMPRESOR", "PR26-003DC", "NO REVISADO", "https://example.com/5.jpg", "WHIRLPOOL"),
                SubassemblyDto("SENSOR", "PR26-001NV", "NO REVISADO", "https://example.com/3.jpg", "LG"),
                SubassemblyDto("BOMBA", "PR25-002EN", "VALIDADO", "https://example.com/4.jpg", "MABE"),
            )
        }
        val fakeTimeProvider = object : QueretaroTimeProvider {
            override suspend fun getCurrentTime() = QueretaroNow("09/12/2026 12:18", "09/12 12:18:00")
        }
        MainActivity.viewModelFactoryOverride = MainViewModel.Factory(
            repository = SubassemblyRepository(fakeService, testDispatcher),
            timeProvider = fakeTimeProvider,
        )
    }

    @After
    fun tearDown() {
        MainActivity.viewModelFactoryOverride = null
        Dispatchers.resetMain()
    }

    @Test
    fun `selecting year, month, and prototype keeps all parent dropdown texts visible`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val dropdownYear = activity.findViewById<AutoCompleteTextView>(R.id.dropdownYear)
        val dropdownMonth = activity.findViewById<AutoCompleteTextView>(R.id.dropdownMonth)
        val dropdownPrototype = activity.findViewById<AutoCompleteTextView>(R.id.dropdownPrototype)
        val tvClienteValue = activity.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.tvClienteValue)
        val tilMonth = activity.findViewById<TextInputLayout>(R.id.tilMonth)
        val tilPrototype = activity.findViewById<TextInputLayout>(R.id.tilPrototype)
        val tilCliente = activity.findViewById<TextInputLayout>(R.id.tilCliente)
        val recyclerView = activity.findViewById<RecyclerView>(R.id.rvComponents)

        // Inicialmente: solo Año habilitado, nada seleccionado
        assertTrue(dropdownYear.adapter.count == 2)
        assertFalse(tilMonth.isEnabled)
        assertFalse(tilPrototype.isEnabled)
        assertFalse(tilCliente.isEnabled)

        // 1. Seleccionar Año 2026
        val yearPos = (0 until dropdownYear.adapter.count)
            .first { dropdownYear.adapter.getItem(it).toString() == "2026" }
        dropdownYear.onItemClickListener.onItemClick(
            null,
            null,
            yearPos,
            dropdownYear.adapter.getItemId(yearPos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("2026", dropdownYear.text.toString())
        assertEquals("", dropdownMonth.text.toString())
        assertEquals("", dropdownPrototype.text.toString())
        assertEquals("", tvClienteValue.text.toString())
        assertTrue(tilMonth.isEnabled)
        assertFalse(tilPrototype.isEnabled)
        assertFalse(tilCliente.isEnabled)

        // 2. Seleccionar Mes Diciembre -> Año debe seguir visible ("2026")
        val decPos = (0 until dropdownMonth.adapter.count)
            .first { dropdownMonth.adapter.getItem(it).toString() == "Diciembre" }
        dropdownMonth.onItemClickListener.onItemClick(
            null,
            null,
            decPos,
            dropdownMonth.adapter.getItemId(decPos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("2026", dropdownYear.text.toString())
        assertEquals("Diciembre", dropdownMonth.text.toString())
        assertEquals("", dropdownPrototype.text.toString())
        assertEquals("", tvClienteValue.text.toString())
        assertTrue(tilPrototype.isEnabled)
        assertFalse(tilCliente.isEnabled)

        // 3. Seleccionar Prototipo PR26-003DC -> muestra componentes y el cliente automáticamente
        val protoPos = (0 until dropdownPrototype.adapter.count)
            .first { dropdownPrototype.adapter.getItem(it).toString() == "PR26-003DC" }
        dropdownPrototype.onItemClickListener.onItemClick(
            null,
            null,
            protoPos,
            dropdownPrototype.adapter.getItemId(protoPos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("2026", dropdownYear.text.toString())
        assertEquals("Diciembre", dropdownMonth.text.toString())
        assertEquals("PR26-003DC", dropdownPrototype.text.toString())
        assertTrue(tilCliente.isEnabled)
        assertEquals("MABE, WHIRLPOOL", tvClienteValue.text.toString())
        assertEquals(3, recyclerView.adapter?.itemCount)

        recyclerView.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.AT_MOST),
        )
        recyclerView.layout(0, 0, 1080, 1920)
        val firstHolder = recyclerView.findViewHolderForAdapterPosition(0)
        val secondHolder = recyclerView.findViewHolderForAdapterPosition(1)
        val thirdHolder = recyclerView.findViewHolderForAdapterPosition(2)
        val firstRowDate = firstHolder?.itemView?.findViewById<android.widget.TextView>(R.id.tvEntryDate)
        val secondRowDate = secondHolder?.itemView?.findViewById<android.widget.TextView>(R.id.tvEntryDate)
        assertEquals(android.view.View.VISIBLE, firstRowDate?.visibility)
        assertEquals("09/12/2026 12:18", firstRowDate?.text?.toString())
        assertEquals(android.view.View.VISIBLE, secondRowDate?.visibility)
        assertEquals("09/12/2026 12:18", secondRowDate?.text?.toString())

        val validadoImage = firstHolder?.itemView?.findViewById<android.view.View>(R.id.ivComponentImage)
        val detenidoImage = secondHolder?.itemView?.findViewById<android.view.View>(R.id.ivComponentImage)
        val noRevisadoImage = thirdHolder?.itemView?.findViewById<android.view.View>(R.id.ivComponentImage)
        assertEquals(validadoImage?.width, detenidoImage?.width)
        assertTrue((validadoImage?.width ?: 0) < (noRevisadoImage?.width ?: 0))
        assertTrue((detenidoImage?.width ?: 0) < (noRevisadoImage?.width ?: 0))
        assertEquals(
            android.view.View.VISIBLE,
            firstHolder?.itemView?.findViewById<android.view.View>(R.id.ivSparkleOne)?.visibility,
        )
        assertEquals(
            android.view.View.GONE,
            secondHolder?.itemView?.findViewById<android.view.View>(R.id.ivSparkleOne)?.visibility,
        )

        val horseFooter = activity.findViewById<com.example.ui.AnimatedPotrotiposHorseView>(R.id.ivPotrotiposFooter)
        assertTrue(horseFooter.isClickable)
        assertTrue(horseFooter.performClick())
        shadowOf(Looper.getMainLooper()).idle()

        // 4. Cambiar Mes a Noviembre -> reinicia Prototipo y Cliente
        val novPos = (0 until dropdownMonth.adapter.count)
            .first { dropdownMonth.adapter.getItem(it).toString() == "Noviembre" }
        dropdownMonth.onItemClickListener.onItemClick(
            null,
            null,
            novPos,
            dropdownMonth.adapter.getItemId(novPos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("2026", dropdownYear.text.toString())
        assertEquals("Noviembre", dropdownMonth.text.toString())
        assertEquals("", dropdownPrototype.text.toString())
        assertEquals("", tvClienteValue.text.toString())

        // 5. Cambiar Año a 2025 -> reinicia Mes, Prototipo y Cliente
        val year2025Pos = (0 until dropdownYear.adapter.count)
            .first { dropdownYear.adapter.getItem(it).toString() == "2025" }
        dropdownYear.onItemClickListener.onItemClick(
            null,
            null,
            year2025Pos,
            dropdownYear.adapter.getItemId(year2025Pos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("2025", dropdownYear.text.toString())
        assertEquals("", dropdownMonth.text.toString())
        assertEquals("", dropdownPrototype.text.toString())
        assertEquals("", tvClienteValue.text.toString())

        // Verificar que al tocar el dropdown de Año se abre la lista desplegable
        dropdownYear.dispatchTouchEvent(
            android.view.MotionEvent.obtain(
                0L,
                0L,
                android.view.MotionEvent.ACTION_UP,
                10f,
                10f,
                0,
            ),
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(dropdownYear.isPopupShowing)
        dropdownYear.dismissDropDown()

        // Verificar que el NoFilterArrayAdapter nunca oculta opciones tras filtrar
        dropdownYear.adapter.let { adapter ->
            (adapter as android.widget.Filterable).filter.filter("2025")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(2, adapter.count)
        }
    }

    @Test
    fun `clicking RESUMEN shows selected year, only months with detained items, and detained subassemblies`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val dropdownYear = activity.findViewById<AutoCompleteTextView>(R.id.dropdownYear)
        val yearPos = (0 until dropdownYear.adapter.count)
            .first { dropdownYear.adapter.getItem(it).toString() == "2026" }
        dropdownYear.onItemClickListener.onItemClick(
            null,
            null,
            yearPos,
            dropdownYear.adapter.getItemId(yearPos),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val detalleContainer = activity.findViewById<android.view.View>(R.id.detalleScreenContainer)
        val btnDetalle = activity.findViewById<android.widget.Button>(R.id.btnDetalle)
        val btnDetalleBack = activity.findViewById<android.view.View>(R.id.btnDetalleBack)
        val tvDetalleYearBanner = activity.findViewById<android.widget.TextView>(R.id.tvDetalleYearBanner)
        val layoutDetalleMonthsList = activity.findViewById<android.widget.LinearLayout>(R.id.layoutDetalleMonthsList)

        assertEquals("RESUMEN", btnDetalle.text.toString())
        assertEquals(android.view.View.GONE, detalleContainer.visibility)

        btnDetalle.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(android.view.View.VISIBLE, detalleContainer.visibility)
        assertEquals("AÑO 2026", tvDetalleYearBanner.text.toString())
        assertEquals(1, layoutDetalleMonthsList.childCount)

        val decemberRow = layoutDetalleMonthsList.getChildAt(0)
        assertEquals(
            "DICIEMBRE",
            decemberRow.findViewById<android.widget.TextView>(R.id.tvMonthName).text.toString(),
        )
        val protosContainer = decemberRow.findViewById<android.widget.LinearLayout>(R.id.llMonthPrototypes)
        assertEquals(1, protosContainer.childCount)
        val protoCard = protosContainer.getChildAt(0)
        assertEquals(
            "PR26-003DC",
            protoCard.findViewById<android.widget.TextView>(R.id.tvPrototypeCodeChip).text.toString(),
        )
        val subassembliesText =
            protoCard.findViewById<android.widget.TextView>(R.id.tvDetainedSubassemblies).text.toString()
        assertTrue(subassembliesText.contains("VALVULA"))
        assertTrue(subassembliesText.contains("Dimensiones fuera de tolerancia"))

        btnDetalleBack.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(android.view.View.GONE, detalleContainer.visibility)
    }

    @Test
    fun `MANUFACTURA and INGENIERIA replace DETENIDO badge with centered red-black stamp in list and remain DETENIDO without stamp in RESUMEN`() {
        val stampService = object : PrototypeApiService {
            override suspend fun fetchSubassemblies(url: String): List<SubassemblyDto> = listOf(
                SubassemblyDto("MANIFOLD", "PR26-009DC", "manufactura", "https://example.com/1.jpg", "JCI", motivo = "Uso autorizado"),
                SubassemblyDto("VALVULA", "PR26-009DC", "INGENIERÍA", "https://example.com/2.jpg", "JCI", motivo = "Plano vigente"),
                SubassemblyDto("BRIDA", "PR26-009DC", "DETENIDO", "https://example.com/4.jpg", "JCI", motivo = "Espera ajuste"),
                SubassemblyDto("SENSOR", "PR26-009DC", "NO REVISADO", "https://example.com/3.jpg", "JCI"),
            )
        }
        val fakeTimeProvider = object : QueretaroTimeProvider {
            override suspend fun getCurrentTime() = QueretaroNow("09/12/2026 12:18", "09/12 12:18:00")
        }
        MainActivity.viewModelFactoryOverride = MainViewModel.Factory(
            repository = SubassemblyRepository(stampService, testDispatcher),
            timeProvider = fakeTimeProvider,
        )

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val dropdownYear = activity.findViewById<AutoCompleteTextView>(R.id.dropdownYear)
        dropdownYear.onItemClickListener.onItemClick(null, null, 0, dropdownYear.adapter.getItemId(0))
        shadowOf(Looper.getMainLooper()).idle()

        val dropdownMonth = activity.findViewById<AutoCompleteTextView>(R.id.dropdownMonth)
        dropdownMonth.onItemClickListener.onItemClick(null, null, 0, dropdownMonth.adapter.getItemId(0))
        shadowOf(Looper.getMainLooper()).idle()

        val dropdownPrototype = activity.findViewById<AutoCompleteTextView>(R.id.dropdownPrototype)
        dropdownPrototype.onItemClickListener.onItemClick(null, null, 0, dropdownPrototype.adapter.getItemId(0))
        shadowOf(Looper.getMainLooper()).idle()

        val recyclerView = activity.findViewById<RecyclerView>(R.id.rvComponents)
        recyclerView.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.AT_MOST),
        )
        recyclerView.layout(0, 0, 1080, 1920)

        val holdersByName = (0 until recyclerView.adapter!!.itemCount).associate { idx ->
            val holder = recyclerView.findViewHolderForAdapterPosition(idx)!!
            val name = holder.itemView.findViewById<android.widget.TextView>(R.id.tvComponentName).text.toString()
            name to holder
        }

        val mfgHolder = holdersByName.getValue("MANIFOLD")
        val ingHolder = holdersByName.getValue("VALVULA")
        val detenidoHolder = holdersByName.getValue("BRIDA")
        val nrHolder = holdersByName.getValue("SENSOR")

        val expectedRedInk = androidx.core.content.ContextCompat.getColor(activity, R.color.stamp_ink_red)

        val mfgBadge = mfgHolder.itemView.findViewById<android.view.View>(R.id.layoutStatusBadge)
        val ingBadge = ingHolder.itemView.findViewById<android.view.View>(R.id.layoutStatusBadge)
        val detenidoBadge = detenidoHolder.itemView.findViewById<android.view.View>(R.id.layoutStatusBadge)
        val nrBadge = nrHolder.itemView.findViewById<android.view.View>(R.id.layoutStatusBadge)

        assertEquals(android.view.View.GONE, mfgBadge.visibility)
        assertEquals(android.view.View.GONE, ingBadge.visibility)
        assertEquals(android.view.View.VISIBLE, detenidoBadge.visibility)
        assertEquals(
            "DETENIDO",
            detenidoHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusLabel).text.toString(),
        )
        assertEquals(android.view.View.VISIBLE, nrBadge.visibility)
        assertEquals(
            "NO REVISADO",
            nrHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusLabel).text.toString(),
        )

        val mfgStamp = mfgHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusStampOverlay)
        val ingStamp = ingHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusStampOverlay)
        val detenidoStamp = detenidoHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusStampOverlay)
        val nrStamp = nrHolder.itemView.findViewById<android.widget.TextView>(R.id.tvStatusStampOverlay)
        val mfgImage = mfgHolder.itemView.findViewById<android.view.View>(R.id.ivComponentImage)
        val ingImage = ingHolder.itemView.findViewById<android.view.View>(R.id.ivComponentImage)
        val nrImage = nrHolder.itemView.findViewById<android.view.View>(R.id.ivComponentImage)
        val mfgDateTrigger = mfgHolder.itemView.findViewById<android.view.View>(R.id.layoutEntryDateTrigger)
        val ingDateTrigger = ingHolder.itemView.findViewById<android.view.View>(R.id.layoutEntryDateTrigger)

        assertEquals(android.view.View.VISIBLE, mfgStamp.visibility)
        assertEquals("Manufactura lo usará así, sin desviación", mfgStamp.text.toString())
        assertTrue(mfgStamp.alpha < 0.8f)
        assertEquals(expectedRedInk, mfgStamp.currentTextColor)
        assertTrue(
            "Expected bold stamp (style=${mfgStamp.typeface?.style})",
            mfgStamp.typeface?.style == android.graphics.Typeface.BOLD || mfgStamp.typeface?.isBold == true,
        )
        assertTrue(
            "Expected stamp (${mfgStamp.left}..${mfgStamp.right}) within slot (${mfgImage.right}..${mfgDateTrigger.left})",
            mfgStamp.left >= mfgImage.right && mfgStamp.right <= mfgDateTrigger.left,
        )

        assertEquals(android.view.View.VISIBLE, ingStamp.visibility)
        assertEquals("Ingeniería lo usará así, sin desviación", ingStamp.text.toString())
        assertEquals(expectedRedInk, ingStamp.currentTextColor)
        assertTrue(
            "Expected Ingenieria stamp (${ingStamp.left}..${ingStamp.right}) within slot (${ingImage.right}..${ingDateTrigger.left})",
            ingStamp.left >= ingImage.right && ingStamp.right <= ingDateTrigger.left,
        )
        assertEquals(android.view.View.GONE, detenidoStamp.visibility)
        assertEquals(android.view.View.GONE, nrStamp.visibility)

        assertTrue(mfgImage.width < nrImage.width)

        activity.findViewById<android.widget.Button>(R.id.btnDetalle).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val decRow = activity.findViewById<android.widget.LinearLayout>(R.id.layoutDetalleMonthsList).getChildAt(0)
        val protoCard = decRow.findViewById<android.widget.LinearLayout>(R.id.llMonthPrototypes).getChildAt(0)
        val detainedText = protoCard.findViewById<android.widget.TextView>(R.id.tvDetainedSubassemblies).text.toString()
        assertTrue(detainedText.contains("MANIFOLD"))
        assertTrue(detainedText.contains("VALVULA"))
        assertTrue(detainedText.contains("BRIDA"))
        assertTrue(protoCard.contentDescription.toString().contains("DETENIDO"))
        assertTrue(!protoCard.contentDescription.toString().contains("Manufactura lo usará así"))
        assertTrue(!protoCard.contentDescription.toString().contains("Ingeniería lo usará así"))

        val btnStat = activity.findViewById<android.widget.Button>(R.id.btnStat)
        val statContainer = activity.findViewById<android.view.View>(R.id.layoutStatScreen)
        assertEquals("STAT", btnStat.text.toString())
        assertEquals(android.view.View.GONE, btnStat.visibility)
        assertEquals(0f, btnStat.alpha, 0.001f)
        assertFalse(btnStat.isEnabled)
        assertFalse(btnStat.isClickable)
        assertEquals(android.view.View.GONE, statContainer.visibility)

        val pieComponents = activity.findViewById<com.example.ui.PieChartView>(R.id.pieStatComponents)
        val pieReasons = activity.findViewById<com.example.ui.PieChartView>(R.id.pieStatReasons)
        assertEquals(3, pieComponents.getSlices().size)
        assertEquals(3, pieReasons.getSlices().size)
        assertEquals(3, pieComponents.getSlices().map { it.color }.distinct().size)
        assertEquals(3, pieReasons.getSlices().map { it.color }.distinct().size)
        assertEquals("3", activity.findViewById<android.widget.TextView>(R.id.tvStatKpiDetainedValue).text.toString())
        assertEquals("3", activity.findViewById<android.widget.TextView>(R.id.tvStatKpiComponentsValue).text.toString())
        assertEquals("3", activity.findViewById<android.widget.TextView>(R.id.tvStatKpiReasonsValue).text.toString())
        assertEquals(3, activity.findViewById<android.widget.LinearLayout>(R.id.layoutStatComponentsList).childCount)
        assertEquals(3, activity.findViewById<android.widget.LinearLayout>(R.id.layoutStatReasonsList).childCount)

        pieComponents.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(400, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(400, android.view.View.MeasureSpec.EXACTLY),
        )
        pieComponents.layout(0, 0, 400, 400)
        val bitmap = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888)
        pieComponents.draw(android.graphics.Canvas(bitmap))
    }

    @Test
    fun `status change posts Android push notification when permission is granted`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val change = com.example.domain.StatusChangeEvent(
            prototypeCode = "PR26-011DC",
            componentName = "MANIFOLD",
            year = 2026,
            monthCode = "DC",
            previousStatusLabel = "VALIDADO",
            newStatusLabel = "DETENIDO",
            newStatus = com.example.domain.ValidationStatus.DETENIDO,
            detainReason = "Rebabas",
        )

        val posted = com.example.notifications.StatusNotificationHelper.showStatusChangesNotification(
            context,
            listOf(change),
        )
        assertTrue(posted)

        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        val notifications = shadowOf(nm).allNotifications
        assertEquals(1, notifications.size)
        val extras = notifications.first().extras
        assertEquals("Cambio de estatus: PR26-011DC", extras.getString(android.app.Notification.EXTRA_TITLE))
        assertTrue(extras.getString(android.app.Notification.EXTRA_TEXT).orEmpty().contains("MANIFOLD: VALIDADO → DETENIDO"))
    }
}
