package com.mocriative.intelligence.ui

import android.app.Activity
import android.view.View
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.data.Transfers

/** O que as telas podem pedir à atividade principal. */
interface Host {
    val app: MoApp
    val activity: Activity

    /** Animações permitidas agora: perfil Performance, sem economia de energia e com animações do sistema ligadas. */
    val animated: Boolean

    fun perform(action: Action)
    fun selectProfile(mode: ProfileMode)
    fun startSelfTest()
    fun share(text: String)
    fun showStatus()
    fun toast(text: String)

    /** Abre o módulo já com uma busca ou, em Finanças e Empresarial, com a lista escolhida. */
    fun openModule(module: Module, query: String = "")
    fun closeModule()

    /** Executa [action] se o microfone estiver liberado; senão, pede a permissão. */
    fun withMicrophone(action: () -> Unit)
    fun requestNotifications()
    fun transfer(kind: Transfers.Kind)
    fun openSettings(action: String)
    fun applyPrivacy()
}

abstract class Screen(protected val host: Host, val view: View) {
    open fun onShow() = Unit
    open fun onHide() = Unit
}
