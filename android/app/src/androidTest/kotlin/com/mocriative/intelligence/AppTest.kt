package com.mocriative.intelligence

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.ui.MainActivity
import com.mocriative.intelligence.ui.RecordEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppTest {
    private val app: MoApp get() = ApplicationProvider.getApplicationContext()

    @Before
    fun reset() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.selectMode(ProfileMode.AUTO)
            app.conversation.clear()
            app.lastSelfTest = null
        }
    }

    private fun launch(block: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use(block)

    private fun ActivityScenario<MainActivity>.click(id: Int) =
        onActivity { it.findViewById<View>(id).performClick() }

    private fun ActivityScenario<MainActivity>.send(text: String) = onActivity {
        it.findViewById<EditText>(R.id.chat_input).setText(text)
        it.findViewById<View>(R.id.chat_send).performClick()
    }

    /** Espera a fila do banco e as atualizações de tela que ela agenda. */
    private fun settle() {
        app.background.submit {}.get()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    @Test
    fun pedeSoAsPermissoesDocumentadas() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        assertEquals(
            setOf("INTERNET", "RECORD_AUDIO", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "SCHEDULE_EXACT_ALARM"),
            info.requestedPermissions.orEmpty().filter { it.startsWith("android.permission.") }
                .map { it.removePrefix("android.permission.") }.filter { it != "REORDER_TASKS" }.toSet(),
        )
    }

    @Test
    fun registraDespesaPelaConversaEGuardaNoBanco() = launch { scenario ->
        val before = app.database.records(RecordType.TRANSACTION).map { it.id }.toSet()
        scenario.click(R.id.tab_chat)
        scenario.send("gastei 12,50 no mercado")
        settle()
        val saved = app.database.records(RecordType.TRANSACTION).single { it.id !in before }
        assertEquals(1_250L, saved.amountCents)
        settle()
        assertTrue(app.chat[app.chat.size - 1].text, app.chat[app.chat.size - 1].text.contains("12,50"))
        app.database.deleteRecord(saved.id)
    }

    @Test
    fun semIaExplicaComoConfigurar() = launch { scenario ->
        scenario.click(R.id.tab_chat)
        scenario.send("me dê uma ideia de campanha")
        assertTrue(app.chat[app.chat.size - 1].text.contains("configure a IA"))
    }

    @Test
    fun abreFormularioDeCadaTipo() = launch { scenario ->
        RecordType.entries.forEach { type ->
            scenario.onActivity { RecordEditor(it, Record(type = type, title = "")) {}.show() }
            settle()
        }
    }

    @Test
    fun mostraOsDozeModulosNosDoisPerfis() = launch { scenario ->
        for (mode in listOf(ProfileMode.LITE, ProfileMode.PERFORMANCE)) {
            scenario.onActivity { it.selectProfile(mode) }
            scenario.click(R.id.tab_modules)
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(R.id.screen_container)
                Module.entries.forEach { assertNotNull(it.title, root.findViewWithTag<View>(it.name)) }
            }
        }
    }

    @Test
    fun abreTodosOsModulos() = launch { scenario ->
        scenario.click(R.id.tab_modules)
        Module.entries.forEach { module ->
            scenario.onActivity {
                it.findViewById<View>(R.id.root).findViewWithTag<View>(module.name).performClick()
            }
            settle()
            scenario.click(R.id.tab_modules)
        }
    }

    @Test
    fun respondeEPreservaConversaAoGirar() = launch { scenario ->
        scenario.click(R.id.tab_chat)
        scenario.send("relatório de situação")
        assertEquals(2, app.chat.size)
        assertTrue(app.chat[1].text.contains(BuildConfig.VERSION_NAME))
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        scenario.onActivity { assertNotNull(it.findViewById(R.id.chat_input)) }
        assertEquals(2, app.chat.size)
    }

    @Test
    fun comandoTrocaPerfilEEscolhaPersiste() = launch { scenario ->
        scenario.click(R.id.tab_chat)
        scenario.send("perfil performance")
        scenario.onActivity { assertEquals(Profile.PERFORMANCE, app.decision.profile) }
        assertEquals(ProfileMode.PERFORMANCE, app.settings.mode)
        scenario.onActivity { it.selectProfile(ProfileMode.LITE) }
        scenario.onActivity { assertEquals(Profile.LITE, app.decision.profile) }
    }

    @Test
    fun autotesteTerminaAprovado() = launch { scenario ->
        scenario.click(R.id.tab_system)
        scenario.click(R.id.system_selftest_button)
        val deadline = SystemClock.uptimeMillis() + 600_000
        while (app.lastSelfTest == null && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(250)
        assertTrue(app.lastSelfTest.toString(), app.lastSelfTest.orEmpty().startsWith("APROVADO"))
    }
}
