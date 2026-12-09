package org.yangdai.kori.presentation.component.note.richtext

private val BLOCK_BREAK_REGEX = Regex(
    pattern = "</?(?:p|div|h[1-6]|li|tr|blockquote|pre|ul|ol|table|thead|tbody|hr|br)\\b[^>]*>",
    option = RegexOption.IGNORE_CASE
)
private val HTML_TAG_REGEX = Regex("<[^>]+>")
private val MULTI_NEWLINE_REGEX = Regex("\\n{3,}")
private val IMG_SRC_REGEX = Regex(
    pattern = "<img\\b[^>]*\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']",
    option = RegexOption.IGNORE_CASE
)
private val NON_TEXT_VISUAL_TAG_REGEX = Regex(
    pattern = "<(?:img|hr|table)\\b",
    option = RegexOption.IGNORE_CASE
)
private val HTML_LOOKALIKE_REGEX = Regex(
    pattern = "<(?:p|h[1-6]|ul|ol|li|div|blockquote|pre|table|img|hr|br|strong|em|u|s|mark|span|a)\\b[^>]*>",
    option = RegexOption.IGNORE_CASE
)

fun htmlToPlainText(html: String): String {
    if (html.isBlank()) return ""
    val withBreaks = BLOCK_BREAK_REGEX.replace(html, "\n")
    val stripped = HTML_TAG_REGEX.replace(withBreaks, "")
    val decoded = decodeHtmlEntities(stripped)
    return decoded
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(MULTI_NEWLINE_REGEX, "\n\n")
        .trim()
}

fun isRichTextEmpty(html: String): Boolean {
    if (html.isBlank()) return true
    if (NON_TEXT_VISUAL_TAG_REGEX.containsMatchIn(html)) return false
    return htmlToPlainText(html).isBlank()
}

fun looksLikeHtml(text: String): Boolean {
    if (text.isBlank()) return false
    return HTML_LOOKALIKE_REGEX.containsMatchIn(text)
}

fun plainTextToHtml(text: String): String {
    if (text.isBlank()) return ""
    return text
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .split("\n")
        .joinToString("") { line ->
            if (line.isEmpty()) "<p></p>"
            else "<p>${escapeHtmlText(line)}</p>"
        }
}

fun extractFirstImageUrl(html: String): String? {
    if (html.isBlank()) return null
    val match = IMG_SRC_REGEX.find(html) ?: return null
    return decodeHtmlEntities(match.groupValues[1]).takeIf { it.isNotBlank() }
}

fun wrapStandaloneHtmlDocument(title: String, bodyHtml: String): String {
    val safeTitle = escapeHtmlText(title.ifBlank { "Note" })
    return """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>$safeTitle</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans SC", system-ui, sans-serif; max-width: 780px; margin: 24px auto; padding: 0 16px; line-height: 1.72; color: #18181b; }
  img { max-width: 100%; height: auto; border-radius: 8px; }
  blockquote { border-left: 3px solid #eab308; margin: 12px 0; padding: 8px 14px; background: rgba(234, 179, 8, 0.08); }
  pre { background: #f3f4f6; padding: 12px 14px; border-radius: 8px; overflow-x: auto; }
  table { border-collapse: collapse; width: 100%; margin: 12px 0; }
  th, td { border: 1px solid #d4d4d8; padding: 6px 10px; text-align: left; }
  hr { border: none; border-top: 1px solid #d4d4d8; margin: 18px 0; }
</style>
</head>
<body>
$bodyHtml
</body>
</html>
""".trimIndent()
}

private fun escapeHtmlText(text: String): String = buildString(text.length) {
    for (ch in text) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(ch)
        }
    }
}

private fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    return input
        .replace("&nbsp;", " ")
        .replace("&#160;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
