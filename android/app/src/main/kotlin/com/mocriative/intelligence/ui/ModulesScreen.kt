package com.mocriative.intelligence.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.ModuleStatus

class ModulesScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_modules, parent, false)) {

    private val cards = ArrayList<View>(Module.entries.size)

    init {
        val grid = view.findViewById<LinearLayout>(R.id.modules_grid)
        val columns = view.resources.getInteger(R.integer.module_columns)
        Module.entries.chunked(columns).forEach { modules ->
            val row = LinearLayout(grid.context)
            modules.forEach { row.addView(card(inflater, row, it)) }
            grid.addView(row)
        }
    }

    private fun card(inflater: LayoutInflater, row: ViewGroup, module: Module): View {
        val card = inflater.inflate(R.layout.item_module, row, false)
        card.tag = module.name
        card.findViewById<ImageView>(R.id.module_icon).setImageResource(module.icon)
        card.findViewById<TextView>(R.id.module_title).text = module.title
        val status = card.findViewById<TextView>(R.id.module_status)
        status.text = module.status.label
        val color = if (module.status == ModuleStatus.PLANNED) R.color.mo_silver_dim else R.color.mo_gold
        status.setTextColor(card.context.getColor(color))
        card.setOnClickListener { host.perform(Action.OpenModule(module)) }
        cards += card
        return card
    }

    override fun onShow() {
        if (!host.animated) return
        val offset = view.resources.displayMetrics.density * 16
        cards.forEachIndexed { index, card ->
            card.alpha = 0f
            card.translationY = offset
            card.animate().alpha(1f).translationY(0f).setStartDelay(index * 25L).setDuration(220).start()
        }
    }

    override fun onHide() = cards.forEach {
        it.animate().cancel()
        it.alpha = 1f
        it.translationY = 0f
    }
}

val Module.icon: Int
    get() = when (this) {
        Module.ASSISTANT -> R.drawable.ic_assistant
        Module.PLANNING -> R.drawable.ic_planning
        Module.BUSINESS -> R.drawable.ic_business
        Module.FINANCE -> R.drawable.ic_finance
        Module.RESEARCH -> R.drawable.ic_research
        Module.MEMORY -> R.drawable.ic_memory
        Module.ROUTINES -> R.drawable.ic_routines
        Module.SECURITY -> R.drawable.ic_security
        Module.CREATIVITY -> R.drawable.ic_creativity
        Module.PROJECTS -> R.drawable.ic_projects
        Module.NOTES -> R.drawable.ic_notes
        Module.DIAGNOSTICS -> R.drawable.ic_diagnostics
    }
