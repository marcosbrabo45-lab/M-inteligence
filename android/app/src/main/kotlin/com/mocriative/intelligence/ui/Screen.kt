package com.mocriative.intelligence.ui

import android.view.View
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.ProfileMode

/** O que as telas podem pedir à atividade principal. */
interface Host {
    val app: MoApp

    /** Animações permitidas agora: perfil Performance, sem economia de energia e com animações do sistema ligadas. */
    val animated: Boolean

    fun perform(action: Action)
    fun selectProfile(mode: ProfileMode)
    fun startSelfTest()
    fun shareReport(text: String)
    fun showStatus()
}

abstract class Screen(protected val host: Host, val view: View) {
    open fun onShow() = Unit
    open fun onHide() = Unit
}
