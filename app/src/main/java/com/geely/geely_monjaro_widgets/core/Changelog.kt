package com.geely.geely_monjaro_widgets.core

import android.content.Context

/** История версий из CHANGELOG.md: файл вшит в APK, поэтому доступна и без интернета. */
object Changelog {

    data class Version(val name: String, val changes: String)

    fun load(context: Context): List<Version> =
        parse(context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() })

    /** Разделы «## X.Y.Z»; вступление до первого раздела пропускается. */
    internal fun parse(markdown: String): List<Version> =
        markdown.split(Regex("(?m)^## ")).drop(1).map {
            Version(it.substringBefore('\n').trim(), plainText(it.substringAfter('\n', "")))
        }

    /** Markdown → текст для экрана: склеивает строки, перенесённые внутри абзаца, и убирает разметку. */
    internal fun plainText(markdown: String): String = markdown
        .replace("\r", "")
        .replace(Regex("""(?<=\S)\n[ \t]*(?=\S)(?!#|[-*] |\d+\. )"""), " ")
        .replace(Regex("(?m)^#+ |\\*\\*|`"), "")
        .replace(Regex("(?m)^[-*] "), "• ")
        .trim()
}
