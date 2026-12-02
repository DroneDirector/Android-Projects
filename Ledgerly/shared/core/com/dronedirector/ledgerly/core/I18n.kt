package com.dronedirector.ledgerly.core

import java.util.Locale

/**
 * App language (English, Danish, Faroese). Texts are written in English in the code and looked
 * up here; anything without a translation simply stays English. Plain Kotlin — the PC version
 * uses the same tables. Source tables: Ledgerly/i18n/tr*.txt (English | Danish | Faroese).
 */
object I18n {
    val languages = listOf("" to "Automatic (phone language)", "en" to "English", "da" to "Dansk", "fo" to "Føroyskt")

    @Volatile var lang: String = "en"
        private set
    @Volatile private var table: Map<String, String> = emptyMap()

    /** [choice] "" = follow the phone's language. */
    fun setLanguage(choice: String) {
        val l = choice.ifBlank {
            when (Locale.getDefault().language) { "da" -> "da"; "fo" -> "fo"; else -> "en" }
        }
        lang = l
        table = when (l) { "da" -> I18nData.da(); "fo" -> I18nData.fo(); else -> emptyMap() }
    }

    fun tr(s: String): String = table[s] ?: s

    fun trf(s: String, vararg args: Any?): String {
        var out = tr(s)
        args.forEachIndexed { i, a -> out = out.replace("{$i}", a?.toString() ?: "") }
        return out
    }
}

fun tr(s: String): String = I18n.tr(s)
fun trf(s: String, vararg args: Any?): String = I18n.trf(s, *args)
