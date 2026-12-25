package com.mocriative.intelligence.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.mocriative.intelligence.BuildConfig
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.ScreenId
import com.mocriative.intelligence.diag.SelfTest
import java.util.EnumMap

class MainActivity : Activity(), Host {
    override val app: MoApp get() = application as MoApp

    override val animated: Boolean
        get() = app.decision.profile == Profile.PERFORMANCE &&
            ValueAnimator.areAnimatorsEnabled() &&
            !app.diagnostics.isPowerSave()

    private lateinit var container: ViewGroup
    private lateinit var status: TextView
    private val screens = EnumMap<ScreenId, Screen>(ScreenId::class.java)
    private var current: ScreenId? = null
    private var dialog: AlertDialog? = null
    private var selfTest: SelfTest? = null
    private var backCallback: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        app.onActivityCreated()
        val performance = app.decision.profile == Profile.PERFORMANCE
        setTheme(if (performance) R.style.Theme_MO_Performance else R.style.Theme_MO_Lite)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        container = findViewById(R.id.screen_container)
        status = findViewById(R.id.status)
        applyInsets(findViewById(R.id.root))
        requestRefreshRate(performance)
        ScreenId.entries.forEach { id -> tab(id).setOnClickListener { show(id) } }
        findViewById<View>(R.id.selftest_cancel).setOnClickListener { stopSelfTest() }

        val saved = savedInstanceState?.getString(STATE_SCREEN)
        show(ScreenId.entries.firstOrNull { it.name == saved } ?: ScreenId.HOME, animate = false)
        showStatus()
        reportFirstFrame()
        if (app.safeModeNoticePending) {
            app.safeModeNoticePending = false
            message(getString(R.string.safe_mode_title), getString(R.string.safe_mode_text))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SCREEN, current?.name)
    }

    override fun onStop() {
        if (selfTest != null) stopSelfTest()
        super.onStop()
    }

    override fun onDestroy() {
        current?.let { screens[it]?.onHide() }
        dialog?.dismiss()
        super.onDestroy()
    }

    // Navegação

    private fun tab(id: ScreenId): View = findViewById(
        when (id) {
            ScreenId.HOME -> R.id.tab_home
            ScreenId.CHAT -> R.id.tab_chat
            ScreenId.MODULES -> R.id.tab_modules
            ScreenId.SYSTEM -> R.id.tab_system
        },
    )

    private fun show(id: ScreenId, animate: Boolean = true) {
        val previous = current
        if (previous == id) return
        if (previous != null) {
            screens[previous]?.onHide()
            hideKeyboard()
            // Em Lite só a tela visível fica na memória.
            if (!app.decision.profile.keepsScreens) screens.remove(previous)
        }
        container.removeAllViews()
        val screen = screens.getOrPut(id) { create(id) }
        container.addView(screen.view)
        current = id
        ScreenId.entries.forEach { tab(it).isSelected = it == id }
        updateBackCallback()

        screen.view.animate().cancel()
        screen.view.alpha = 1f
        if (animate && animated) {
            screen.view.alpha = 0f
            screen.view.animate().alpha(1f).setDuration(180).start()
        }
        screen.onShow()
    }

    private fun create(id: ScreenId): Screen = when (id) {
        ScreenId.HOME -> HomeScreen(this, layoutInflater, container)
        ScreenId.CHAT -> ChatScreen(this, layoutInflater, container)
        ScreenId.MODULES -> ModulesScreen(this, layoutInflater, container)
        ScreenId.SYSTEM -> SystemScreen(this, layoutInflater, container)
    }

    private fun hideKeyboard() {
        currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
        }
    }

    /** Fora da Central, "voltar" retorna à Central; nela, o sistema trata o gesto. */
    private fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val registered = backCallback as OnBackInvokedCallback?
        val needed = current != ScreenId.HOME
        if (needed && registered == null) {
            val callback = OnBackInvokedCallback { show(ScreenId.HOME) }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            backCallback = callback
        } else if (!needed && registered != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
            backCallback = null
        }
    }

    @Deprecated("Usado apenas antes do Android 13")
    @Suppress("DEPRECATION", "GestureBackNavigation")
    override fun onBackPressed() {
        if (current != ScreenId.HOME) show(ScreenId.HOME) else super.onBackPressed()
    }

    // Host

    override fun perform(action: Action) {
        when (action) {
            Action.Activate -> {
                app.systemActive = true
                app.chat.add(Author.SYSTEM, getString(R.string.activated))
                showStatus()
                show(ScreenId.CHAT)
            }
            Action.ClearChat -> {
                app.chat.clear()
                (screens[ScreenId.CHAT] as ChatScreen?)?.refresh()
            }
            is Action.OpenScreen -> show(action.screen)
            is Action.OpenModule -> openModule(action.module)
            is Action.SetProfile -> selectProfile(action.mode)
        }
    }

    private fun openModule(module: Module) {
        val target = when (module) {
            Module.ASSISTANT -> ScreenId.CHAT
            Module.DIAGNOSTICS -> ScreenId.SYSTEM
            else -> null
        }
        val text = "${module.status.label}\n\n${module.description}"
        message(module.title, text, target?.takeIf { it != current })
    }

    private fun message(title: String, text: String, open: ScreenId? = null) {
        dialog?.dismiss()
        val builder = AlertDialog.Builder(this).setTitle(title).setMessage(text)
            .setNegativeButton(R.string.close, null)
        if (open != null) {
            builder.setPositiveButton(getString(R.string.open_screen, open.title)) { _, _ -> show(open) }
        }
        dialog = builder.show()
    }

    override fun selectProfile(mode: ProfileMode) {
        if (mode == app.settings.mode && !app.settings.crashes.safeMode) return
        app.selectMode(mode)
        val risky = mode == ProfileMode.PERFORMANCE && app.diagnostics.capability().isLowRamDevice
        val text = if (risky) R.string.profile_risky else R.string.profile_applied
        Toast.makeText(applicationContext, getString(text, app.decision.profile.label), Toast.LENGTH_LONG).show()
        recreate()
    }

    override fun showStatus() {
        status.setText(if (app.systemActive) R.string.status_active else R.string.status_idle)
    }

    override fun shareReport(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, getString(R.string.share_title)))
    }

    // Autoteste

    override fun startSelfTest() {
        if (selfTest != null) return
        val overlay = findViewById<View>(R.id.selftest_overlay)
        val progress = findViewById<TextView>(R.id.selftest_progress)
        overlay.visibility = View.VISIBLE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        selfTest = SelfTest(
            app = app,
            version = BuildConfig.VERSION_NAME,
            showScreen = { show(it, animate = false) },
            onProgress = { progress.text = getString(R.string.selftest_running, it) },
            onFinish = ::endSelfTest,
        ).also { it.start() }
    }

    private fun stopSelfTest() {
        selfTest?.cancel()
        endSelfTest()
    }

    private fun endSelfTest() {
        selfTest = null
        findViewById<View>(R.id.selftest_overlay).visibility = View.GONE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (current == ScreenId.SYSTEM) screens[ScreenId.SYSTEM]?.onShow() else show(ScreenId.SYSTEM, animate = false)
    }

    // Janela

    @Suppress("DEPRECATION") // Ainda necessário do Android 11 ao 14; do 15 em diante já é o padrão.
    private fun applyInsets(root: View) {
        if (Build.VERSION.SDK_INT < 30) return // O tema já reserva as barras e o teclado.
        window.setDecorFitsSystemWindows(false)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
            val area = insets.getInsets(types)
            view.setPadding(area.left, area.top, area.right, area.bottom)
            WindowInsets.CONSUMED
        }
    }

    /** Performance pede a maior taxa da resolução atual (120 Hz no Redmi); Lite deixa a escolha ao sistema. */
    private fun requestRefreshRate(performance: Boolean) {
        if (Build.VERSION.SDK_INT < 30 || !performance || !animated) return
        val display = display ?: return
        val mode = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    private fun reportFirstFrame() {
        val decor = window.decorView
        decor.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                decor.viewTreeObserver.removeOnPreDrawListener(this)
                Handler(Looper.getMainLooper()).postAtFrontOfQueue {
                    app.onFirstFrame()
                    reportFullyDrawn()
                }
                return true
            }
        })
    }

    private companion object {
        const val STATE_SCREEN = "screen"
    }
}
