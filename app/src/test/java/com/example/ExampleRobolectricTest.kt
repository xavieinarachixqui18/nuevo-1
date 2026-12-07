package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DataStoreFilterPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Status Prototipos", appName)
    }

    @Test
    fun `datastore persists and loads last dropdown selection`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = DataStoreFilterPreferences(context)
        prefs.saveSelection(
            year = 2026,
            monthCode = "DC",
            prototypeCode = "PR26-003DC",
            cliente = "WHIRLPOOL",
        )

        val loaded = prefs.loadSelection()
        assertEquals(2026, loaded.year)
        assertEquals("DC", loaded.monthCode)
        assertEquals("PR26-003DC", loaded.prototypeCode)
        assertEquals("WHIRLPOOL", loaded.cliente)
    }
}
