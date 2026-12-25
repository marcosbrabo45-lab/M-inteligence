package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.text.InputType
import android.view.WindowManager
import android.widget.ScrollView
import com.mocriative.intelligence.R
import com.mocriative.intelligence.cloud.CloudClient

/** Endereço e código de acesso do servidor do usuário. O código salvo nunca é exibido de volta. */
object ServerDialog {
    fun show(host: Host, onChange: () -> Unit) {
        val app = host.app
        val form = Form(host.activity)
        form.root.setPadding(form.dp(24), 0, form.dp(24), 0)
        form.text("Use o servidor da pasta backend/ do projeto. O passo a passo está em docs/IA.md.")
        val uri = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        val secret = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val url = form.input("Endereço (https)", app.settings.serverUrl, uri)
        val saved = app.vault.get().isNotEmpty()
        val token = form.input(if (saved) "Código de acesso (vazio mantém o atual)" else "Código de acesso", "", secret)
        val dialog = AlertDialog.Builder(host.activity).setTitle(R.string.ai_title)
            .setView(ScrollView(host.activity).apply { addView(form.root) })
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton("Remover") { _, _ ->
                app.settings.serverUrl = ""
                app.vault.put("")
                onChange()
            }
            .setPositiveButton(R.string.save, null)
            .show()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val clean = CloudClient.cleanUrl(url.text.toString())
            val typed = token.text.toString().trim()
            // Um código salvo para um servidor não pode ser enviado a outro.
            val moved = clean != app.settings.serverUrl
            when {
                clean.isNullOrEmpty() -> url.error = "Use o endereço https do servidor, sem caminho"
                typed.isEmpty() && (!saved || moved) -> token.error = "Informe o código de acesso"
                else -> {
                    app.settings.serverUrl = clean
                    if (typed.isNotEmpty()) app.vault.put(typed)
                    onChange()
                    dialog.dismiss()
                }
            }
        }
    }
}
