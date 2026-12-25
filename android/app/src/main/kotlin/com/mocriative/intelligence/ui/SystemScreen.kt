package com.mocriative.intelligence.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioGroup
import android.widget.TextView
import com.mocriative.intelligence.BuildConfig
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.BatteryMath
import com.mocriative.intelligence.core.BatteryResult
import com.mocriative.intelligence.core.Format
import com.mocriative.intelligence.core.ProfileMode
import java.util.concurrent.Future

class SystemScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_system, parent, false)) {

    private val app = host.app
    private val report = view.findViewById<TextView>(R.id.system_report)
    private val share = view.findViewById<Button>(R.id.system_share)
    private val battery = view.findViewById<TextView>(R.id.system_battery)
    private val batteryButton = view.findViewById<Button>(R.id.system_battery_button)
    private val crash = view.findViewById<TextView>(R.id.system_crash)
    private val crashClear = view.findViewById<Button>(R.id.system_crash_clear)
    private val selfTest = view.findViewById<TextView>(R.id.system_selftest)
    private var visible = false
    private var measurement: Future<*>? = null

    init {
        view.findViewById<TextView>(R.id.system_profile_reason).text =
            view.context.getString(R.string.profile_reason, app.decision.profile.label, app.decision.reason)
        val group = view.findViewById<RadioGroup>(R.id.system_profile_group)
        group.check(idOf(app.settings.mode))
        group.setOnCheckedChangeListener { _, id -> host.selectProfile(modeOf(id)) }

        view.findViewById<View>(R.id.system_refresh).setOnClickListener { load() }
        view.findViewById<View>(R.id.system_selftest_button).setOnClickListener { host.startSelfTest() }
        share.setOnClickListener { host.shareReport(fullReport()) }
        batteryButton.setOnClickListener { toggleBattery() }
        crashClear.setOnClickListener {
            app.crashLog.clear()
            showCrash()
        }
    }

    override fun onShow() {
        visible = true
        showBattery()
        showCrash()
        selfTest.text = app.lastSelfTest ?: view.context.getString(R.string.selftest_never)
        load()
    }

    override fun onHide() {
        visible = false
        measurement?.cancel(false)
    }

    private fun load() {
        report.setText(R.string.measuring)
        share.isEnabled = false
        val refreshRate = view.display?.refreshRate ?: 0f
        val decision = app.decision
        val mode = app.settings.mode
        measurement?.cancel(false)
        measurement = app.background.submit {
            val text = app.diagnostics.report(BuildConfig.VERSION_NAME, mode, decision, app.settings.starts, refreshRate)
            view.post {
                if (visible) {
                    report.text = text
                    share.isEnabled = true
                }
            }
        }
    }

    private fun fullReport() = buildString {
        appendLine("M.O. INTELLIGENCE 5.0 • RELATÓRIO DO APARELHO")
        appendLine()
        appendLine(report.text)
        appendLine()
        appendLine("AUTOTESTE")
        appendLine(selfTest.text)
        appendLine()
        appendLine("BATERIA")
        appendLine(battery.text)
        app.crashLog.read()?.let {
            appendLine()
            appendLine("ÚLTIMA FALHA")
            append(it)
        }
    }

    private fun toggleBattery() {
        val now = app.diagnostics.battery()
        val start = app.settings.batteryStart
        val context = view.context
        when {
            now == null -> battery.setText(R.string.battery_unavailable)
            start == null && app.diagnostics.isCharging() -> battery.setText(R.string.battery_unplug)
            start == null -> {
                app.settings.batteryStart = now
                showBattery()
            }
            else -> {
                app.settings.batteryStart = null
                showBattery()
                battery.text = if (app.diagnostics.isCharging()) {
                    context.getString(R.string.battery_invalid, context.getString(R.string.battery_charging))
                } else {
                    when (val result = BatteryMath.compare(start, now)) {
                        is BatteryResult.Invalid -> context.getString(R.string.battery_invalid, result.reason)
                        is BatteryResult.Drain -> context.getString(
                            R.string.battery_result,
                            result.percent, result.minutes, Format.decimal(result.percentPerHour),
                        )
                    }
                }
            }
        }
    }

    private fun showBattery() {
        val start = app.settings.batteryStart
        if (start == null) {
            battery.setText(R.string.battery_hint)
            batteryButton.setText(R.string.battery_start)
        } else {
            battery.text = view.context.getString(R.string.battery_running, start.percent)
            batteryButton.setText(R.string.battery_stop)
        }
    }

    private fun showCrash() {
        val text = app.crashLog.read()
        crash.text = text ?: view.context.getString(R.string.crash_none)
        crashClear.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun idOf(mode: ProfileMode) = when (mode) {
        ProfileMode.AUTO -> R.id.profile_auto
        ProfileMode.LITE -> R.id.profile_lite
        ProfileMode.PERFORMANCE -> R.id.profile_performance
    }

    private fun modeOf(id: Int) = when (id) {
        R.id.profile_lite -> ProfileMode.LITE
        R.id.profile_performance -> ProfileMode.PERFORMANCE
        else -> ProfileMode.AUTO
    }
}
