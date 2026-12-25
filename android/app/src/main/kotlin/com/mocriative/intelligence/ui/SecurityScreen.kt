package com.mocriative.intelligence.ui

import android.app.KeyguardManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.ViewGroup
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Summaries
import com.mocriative.intelligence.data.Transfers

/** Módulo Segurança: bloqueio, permissões, cópia de segurança, histórico e exclusão. */
class SecurityScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    ModuleScreen(host, Module.SECURITY, inflater, parent) {

    private val permissions = header.text("")

    init {
        header.button("Liberar notificações") { host.requestNotifications() }
        header.button("Liberar alarmes no horário exato") {
            if (app.reminders.isExact) host.toast("Já estão liberados.") else host.openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        }
        val lock = header.check("Pedir a senha do celular ao abrir", app.settings.lockEnabled) {}
        lock.setOnCheckedChangeListener { _, checked ->
            if (checked && !host.activity.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                lock.isChecked = false
                host.toast("Defina antes uma senha, PIN ou digital nas configurações do celular.")
            } else {
                app.settings.lockEnabled = checked
                host.applyPrivacy()
            }
        }
        header.text("A cópia de segurança contém seus registros e memórias sem criptografia. Guarde-a em local seguro. O código da IA não é incluído.")
        header.buttons(
            "Salvar cópia" to { host.transfer(Transfers.Kind.BACKUP) },
            "Restaurar cópia" to { host.transfer(Transfers.Kind.RESTORE) },
        )
        header.button("Apagar todos os dados") {
            confirm(
                host.activity, "Apagar todos os dados?",
                "Registros, memórias, conversa e conexão com a IA serão apagados deste aparelho. Não há como desfazer sem uma cópia de segurança.",
                "Apagar tudo",
            ) {
                app.conversation.clear()
                app.settings.serverUrl = ""
                app.vault.put("")
                app.io({
                    app.database.wipe()
                    app.reminders.schedule()
                }) {
                    host.toast("Dados apagados.")
                    reload()
                }
            }
        }
        header.text("Histórico de ações")
    }

    override fun reload() {
        permissions.text = "Notificações: ${if (app.reminders.canNotify) "liberadas" else "desativadas"}. " +
            "Alarmes exatos: ${if (app.reminders.isExact) "liberados" else "não liberados"}."
        load({ app.database.logs() }) { logs ->
            show(logs.map { (at, text) -> Row(text, Summaries.moment(at, zone)) })
        }
    }
}
