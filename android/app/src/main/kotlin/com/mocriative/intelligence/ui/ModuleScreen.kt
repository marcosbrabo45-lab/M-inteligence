package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import java.time.ZoneId

/** Base dos módulos: título, cabeçalho próprio e uma lista reciclada, leve mesmo com muitos registros. */
abstract class ModuleScreen(host: Host, protected val module: Module, private val inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_module, parent, false)) {

    /** Uma linha da lista. [button] vazio esconde o botão à direita. */
    class Row(
        val title: String,
        val detail: String,
        val button: String = "",
        val onButton: () -> Unit = {},
        val onClick: () -> Unit = {},
    )

    protected val app = host.app
    protected val zone: ZoneId = ZoneId.systemDefault()
    protected val header = Form(host.activity)
    private var rows: List<Row> = emptyList()
    private val adapter = RowAdapter()
    private val list = view.findViewById<ListView>(R.id.list_items)
    private var request = 0

    init {
        view.findViewById<TextView>(R.id.list_title).text = module.title
        view.findViewById<View>(R.id.list_back).setOnClickListener { host.closeModule() }
        header.root.setPadding(0, 0, 0, header.dp(12))
        header.text(module.description).setTextColor(host.activity.getColor(R.color.mo_silver_dim))
        list.addHeaderView(header.root, null, false)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> rows.getOrNull(position - list.headerViewsCount)?.onClick?.invoke() }
    }

    override fun onShow() = reload()

    abstract fun reload()

    /** Consulta o banco fora da thread principal; só o pedido mais recente é exibido. */
    protected fun <T> load(query: () -> T, show: (T) -> Unit) {
        val ticket = ++request
        app.io(query) { if (ticket == request) show(it) }
    }

    protected fun show(items: List<Row>) {
        rows = items
        adapter.notifyDataSetChanged()
    }

    protected fun edit(record: Record) = RecordEditor(host, record, ::reload).show()

    protected fun row(record: Record, detail: String) = Row(
        title = record.title,
        detail = detail,
        button = if (record.type == RecordType.TRANSACTION) "" else record.status,
        onButton = { chooseStatus(record) },
        onClick = { edit(record) },
    )

    private fun chooseStatus(record: Record) {
        val statuses = record.type.statuses
        AlertDialog.Builder(host.activity).setTitle(record.title)
            .setSingleChoiceItems(statuses.toTypedArray(), statuses.indexOf(record.status)) { dialog, index ->
                dialog.dismiss()
                if (record.canBe(statuses[index])) {
                    app.conversation.save(record.copy(status = statuses[index])) { reload() }
                } else {
                    host.toast("Conclua as três avaliações antes de aprovar ou entregar.")
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount() = maxOf(rows.size, 1)
        override fun getItem(position: Int): Any? = rows.getOrNull(position)
        override fun getItemId(position: Int) = position.toLong()
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = rows.isNotEmpty()

        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val view = recycled ?: inflater.inflate(R.layout.item_record, parent, false)
            val row = rows.getOrNull(position)
            view.findViewById<TextView>(R.id.record_title).text = row?.title ?: view.context.getString(R.string.empty_list)
            view.findViewById<TextView>(R.id.record_detail).apply {
                text = row?.detail
                visibility = if (row?.detail.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<Button>(R.id.record_status).apply {
                text = row?.button
                visibility = if (row?.button.isNullOrEmpty()) View.GONE else View.VISIBLE
                setOnClickListener { row?.onButton?.invoke() }
            }
            return view
        }
    }
}
