package com.fanix.connect.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Journal d'événements : aide à comprendre ce qui a coincé. */
object Journal {
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()
    private var file: File? = null
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())

    fun init(ctx: Context) {
        try {
            val f = File(ctx.filesDir, "journal.txt")
            file = f
            if (f.exists()) _lines.value = f.readLines().takeLast(200)
        } catch (_: Exception) {}
    }

    @Synchronized
    fun add(text: String) {
        val line = fmt.format(Date()) + "  " + text
        val n = (_lines.value + line).takeLast(200)
        _lines.value = n
        try {
            file?.let {
                if (it.length() > 150_000) it.writeText(n.joinToString("\n") + "\n")
                else it.appendText(line + "\n")
            }
        } catch (_: Exception) {}
    }

    fun text(): String = _lines.value.joinToString("\n")

    @Synchronized
    fun clear() {
        _lines.value = emptyList()
        try { file?.writeText("") } catch (_: Exception) {}
    }
}
