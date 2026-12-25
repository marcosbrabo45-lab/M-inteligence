package com.mocriative.intelligence.ui

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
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
import com.mocriative.intelligence.Conversation
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.ScreenId
import com.mocriative.intelligence.data.Transfers
import com.mocriative.intelligence.diag.SelfTest
import java.util.EnumMap

class MainActivity : Activity(), Host, Conversation.Listener {
    override val activity: Activity get() = this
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
    private var module: ModuleScreen? = null
    private var afterMicrophone: (() -> Unit)? = null
    private var stoppedAt = 0L
    private var unlocking = false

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

        app.conversation.listener = this
        applyPrivacy()
        val saved = savedInstanceState?.getString(STATE_SCREEN)
        show(ScreenId.entries.firstOrNull { it.name == saved } ?: ScreenId.HOME, animate = false)
        if (savedInstanceState == null) openFrom(intent)
        showStatus()
        // Cobre alarmes perdidos, por exemplo depois de "Forçar parada".
        app.io({ app.reminders.runDue() })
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    private fun openFrom(intent: Intent) {
        val name = intent.getStringExtra(EXTRA_MODULE) ?: return
        Module.entries.firstOrNull { it.name == name }?.let { openModule(it) }
    }

    override fun onResume() {
        super.onResume()
        if (locked()) unlock() else module?.reload()
    }

    override fun onStop() {
        if (selfTest != null) stopSelfTest()
        (screens[ScreenId.CHAT] as ChatScreen?)?.onHide()
        app.voice.release()
        if (!unlocking && !isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
        super.onStop()
    }

    override fun onDestroy() {
        current?.let { screens[it]?.onHide() }
        dialog?.dismiss()
        if (app.conversation.listener === this) app.conversation.listener = null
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
        if (previous == id && module == null) return
        module = null
        if (previous != null) {
            screens[previous]?.onHide()
            hideKeyboard()
            // Em Lite só a tela visível fica na memória.
            if (!app.decision.profile.keepsScreens || previous == id) screens.remove(previous)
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

    /** "Voltar" vai do módulo à lista, dela à Central e, na Central, o sistema trata o gesto. */
    private fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val registered = backCallback as OnBackInvokedCallback?
        val needed = current != ScreenId.HOME || module != null
        if (needed && registered == null) {
            val callback = OnBackInvokedCallback { goBack() }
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
        if (current != ScreenId.HOME || module != null) goBack() else super.onBackPressed()
    }

    private fun goBack() = if (module != null) closeModule() else show(ScreenId.HOME)

    // Host

    override fun perform(action: Action) {
        when (action) {
            Action.Activate -> {
                app.systemActive = true
                showStatus()
                if (current != ScreenId.CHAT) {
                    show(ScreenId.CHAT)
                    app.conversation.send("Iniciar sistema")
                }
            }
            Action.ClearChat -> app.conversation.clear()
            Action.NeedsNotifications -> if (!app.reminders.canNotify) requestNotifications()
            is Action.OpenScreen -> show(action.screen)
            is Action.OpenModule -> openModule(action.module)
            is Action.SetProfile -> selectProfile(action.mode)
            is Action.Search -> openModule(Module.RESEARCH, action.query)
            is Action.Save, is Action.Remember, is Action.Summarize -> Unit // Tratadas pela conversa.
        }
    }

    override fun onConversationChanged() {
        if (current == ScreenId.CHAT && module == null) (screens[ScreenId.CHAT] as ChatScreen?)?.refresh()
    }

    override fun onConversationAction(action: Action) = perform(action)

    override fun openModule(module: Module, query: String) {
        when (module) {
            Module.ASSISTANT -> return show(ScreenId.CHAT)
            Module.DIAGNOSTICS -> return show(ScreenId.SYSTEM)
            else -> Unit
        }
        show(ScreenId.MODULES, animate = false)
        val screen = when (module) {
            Module.MEMORY -> MemoryScreen(this, layoutInflater, container)
            Module.RESEARCH -> ResearchScreen(this, layoutInflater, container)
            Module.SECURITY -> SecurityScreen(this, layoutInflater, container)
            else -> RecordsScreen(this, module, layoutInflater, container)
        }
        screens[ScreenId.MODULES]?.onHide()
        container.removeAllViews()
        container.addView(screen.view)
        this.module = screen
        updateBackCallback()
        if (screen is ResearchScreen && query.isNotEmpty()) screen.search(query) else screen.onShow()
    }

    override fun closeModule() = show(ScreenId.MODULES)

    private fun message(title: String, text: String) {
        dialog?.dismiss()
        dialog = AlertDialog.Builder(this).setTitle(title).setMessage(text).setNegativeButton(R.string.close, null).show()
    }

    override fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    // Permissões e arquivos

    override fun withMicrophone(action: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return action()
        afterMicrophone = action
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
    }

    override fun requestNotifications() {
        when {
            app.reminders.canNotify -> toast("As notificações já estão liberadas.")
            Build.VERSION.SDK_INT >= 33 && (!app.settings.askedNotifications ||
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) -> {
                app.settings.askedNotifications = true
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            }
            // Recusada antes ou desligada nas configurações: o Android só permite mudar por lá.
            else -> start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        if (requestCode == REQUEST_MICROPHONE) {
            if (granted) afterMicrophone?.invoke() else toast("Sem o microfone, use a conversa por texto.")
            afterMicrophone = null
        } else if (requestCode == REQUEST_NOTIFICATIONS && !granted) {
            toast("Os lembretes ficarão salvos, mas sem aviso na tela.")
        }
    }

    override fun openSettings(action: String) = start(Intent(action, Uri.fromParts("package", packageName, null)))

    override fun transfer(kind: Transfers.Kind) =
        start(Transfers(app).intent(kind), REQUEST_TRANSFER + kind.ordinal)

    private fun start(intent: Intent, request: Int = -1) = try {
        startActivityForResult(intent, request)
    } catch (_: ActivityNotFoundException) {
        toast("Este aparelho não oferece essa opção.")
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_UNLOCK) {
            unlocking = false
            if (resultCode == RESULT_OK) {
                app.unlocked = true
                reveal(true)
            } else {
                moveTaskToBack(true)
            }
            return
        }
        val kind = Transfers.Kind.entries.getOrNull(requestCode - REQUEST_TRANSFER) ?: return
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        message("Processando", "Mantenha o aplicativo aberto até a conclusão.")
        val progress = dialog
        Transfers(app).run(kind, uri, onProgress = { progress?.setMessage(it) }) { result ->
            if (isDestroyed) return@run
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            message("Concluído", result)
            module?.reload()
        }
    }

    // Bloqueio

    override fun applyPrivacy() {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (app.settings.lockEnabled) window.addFlags(flag) else window.clearFlags(flag)
        // Quem acabou de ligar o bloqueio já está com o aplicativo aberto.
        if (current != null) app.unlocked = true
    }

    /** Volta a pedir a senha depois de um minuto fora do aplicativo. */
    private fun locked(): Boolean {
        if (!app.settings.lockEnabled) return false
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > LOCK_AFTER_MILLIS) app.unlocked = false
        stoppedAt = 0L
        return !app.unlocked
    }

    @Suppress("DEPRECATION") // Única forma, sem bibliotecas, que também aceita o PIN no Android 8.1.
    private fun unlock() {
        if (unlocking) return
        val intent = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent(getString(R.string.app_name), "Confirme para abrir.")
        if (intent == null) {
            // O celular deixou de ter senha: não há o que confirmar.
            app.settings.lockEnabled = false
            applyPrivacy()
            return
        }
        reveal(false)
        unlocking = true
        startActivityForResult(intent, REQUEST_UNLOCK)
    }

    private fun reveal(visible: Boolean) {
        findViewById<View>(R.id.root).visibility = if (visible) View.VISIBLE else View.INVISIBLE
        if (!visible) dialog?.dismiss()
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

    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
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
            .maxByOrNull { it.refreshRate }
        if (best == null || best.refreshRate <= mode.refreshRate) return // Já está na maior taxa.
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

    companion object {
        const val EXTRA_MODULE = "module"
        private const val STATE_SCREEN = "screen"
        private const val REQUEST_MICROPHONE = 1
        private const val REQUEST_NOTIFICATIONS = 2
        private const val REQUEST_UNLOCK = 3
        private const val REQUEST_TRANSFER = 10
        private const val LOCK_AFTER_MILLIS = 60_000L
    }
}
