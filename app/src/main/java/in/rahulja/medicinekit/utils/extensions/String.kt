package `in`.rahulja.medicinekit.utils.extensions

import androidx.core.text.HtmlCompat

fun String.asHtml() = HtmlCompat.fromHtml(this, HtmlCompat.FROM_HTML_SEPARATOR_LINE_BREAK_PARAGRAPH).toString()

fun String.escapeFts(): String {
    val escaped = this.replace("\"", "\"\"")
    return if (escaped.isBlank()) "\"\"" else "\"$escaped\""
}