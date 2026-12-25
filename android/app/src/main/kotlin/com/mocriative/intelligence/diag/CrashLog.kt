package com.mocriative.intelligence.diag

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/** Guarda somente a última falha, no armazenamento privado do aplicativo. */
class CrashLog(context: Context) {
    private val file = File(context.filesDir, "ultima_falha.txt")

    fun write(error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        file.writeText("${Instant.now()}\n${trace.take(MAX_CHARS)}")
    }

    fun read(): String? = if (file.exists()) file.readText() else null

    fun clear() {
        file.delete()
    }

    private companion object {
        const val MAX_CHARS = 6_000
    }
}
