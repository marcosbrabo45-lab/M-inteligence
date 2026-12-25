package com.mocriative.intelligence.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.ScreenId

class HomeScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_home, parent, false)) {

    private val logo = view.findViewById<LogoView>(R.id.home_logo)

    init {
        view.findViewById<Button>(R.id.home_start).setOnClickListener { host.perform(Action.Activate) }
        open(R.id.home_business, Action.OpenModule(Module.BUSINESS))
        open(R.id.home_memory, Action.OpenModule(Module.MEMORY))
        open(R.id.home_security, Action.OpenModule(Module.SECURITY))
        open(R.id.home_chat, Action.OpenScreen(ScreenId.CHAT))
    }

    private fun open(id: Int, action: Action) {
        view.findViewById<View>(id).setOnClickListener { host.perform(action) }
    }

    override fun onShow() {
        if (host.animated) logo.shine()
    }

    override fun onHide() = logo.stop()
}
