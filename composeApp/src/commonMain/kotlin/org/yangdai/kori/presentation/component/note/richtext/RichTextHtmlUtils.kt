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
    pattern = "<(?:img|hr|table)\\b|data-file-attachment",
    option = RegexOption.IGNORE_CASE
)
private val ATTACHMENT_BLOCK_REGEX = Regex(
    pattern = "<div\\b[^>]*data-file-attachment[^>]*>.*?</div>\\s*</div>\\s*</div>|<div\\b[^>]*data-file-attachment[^>]*>.*?</div>",
    options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val DATA_NAME_ATTR_REGEX = Regex(
    pattern = "data-name\\s*=\\s*[\"']([^\"']+)[\"']",
    option = RegexOption.IGNORE_CASE
)
private val HTML_LOOKALIKE_REGEX = Regex(
    pattern = "<(?:p|h[1-6]|ul|ol|li|div|blockquote|pre|table|img|hr|br|strong|em|u|s|mark|span|a)\\b[^>]*>",
    option = RegexOption.IGNORE_CASE
)

fun htmlToPlainText(html: String): String {
    if (html.isBlank()) return ""
    val withAttachmentLabels = ATTACHMENT_BLOCK_REGEX.replace(html) { match ->
        val fileName = DATA_NAME_ATTR_REGEX.find(match.value)?.groupValues?.getOrNull(1)
            ?.let { decodeHtmlEntities(it) }
            ?.takeIf { it.isNotBlank() }
        if (fileName != null) "\n[附件] $fileName\n" else "\n[附件]\n"
    }
    val withBreaks = BLOCK_BREAK_REGEX.replace(withAttachmentLabels, "\n")
    val stripped = HTML_TAG_REGEX.replace(withBreaks, "")
    val decoded = decodeHtmlEntities(stripped)
    return decoded
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(MULTI_NEWLINE_REGEX, "\n\n")
        .trim()
}

/**
 * Fast bounded HTML-to-plain-text extraction for home-list card previews.
 * Caps scanning of very large HTML documents at a safe tag boundary while preserving
 * exact output for normal notes.
 */
fun htmlToCardPreviewText(html: String, maxScanChars: Int = 6000): String {
    if (html.isBlank()) return ""
    val slice = if (html.length <= maxScanChars) {
        html
    } else {
        val nextTagClose = html.indexOf('>', startIndex = maxScanChars)
        val endIndex = if (nextTagClose != -1 && nextTagClose - maxScanChars <= 256) {
            nextTagClose + 1
        } else {
            maxScanChars
        }
        html.substring(0, endIndex)
    }
    return htmlToPlainText(slice)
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
    val trimmedTitle = title.trim()
    val safeTitle = escapeHtmlText(trimmedTitle.ifBlank { "Note" })
    val titleHeaderHtml = if (trimmedTitle.isNotEmpty()) {
        """<h1 class="note-doc-title">$safeTitle</h1>"""
    } else {
        ""
    }
    return """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>$safeTitle</title>
<style>
  * { box-sizing: border-box; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans SC", "HarmonyOS Sans SC", "Microsoft YaHei", system-ui, sans-serif;
    max-width: 780px;
    margin: 28px auto;
    padding: 0 20px 48px;
    font-size: 17px;
    line-height: 1.78;
    color: #18181b;
    background: #ffffff;
    word-wrap: break-word;
  }
  .note-doc-title {
    font-size: 1.75em;
    font-weight: 700;
    line-height: 1.3;
    margin: 0 0 18px;
    padding-bottom: 12px;
    border-bottom: 1px solid rgba(0, 0, 0, 0.08);
  }
  h1 { font-size: 1.55em; font-weight: 700; line-height: 1.35; margin: 0.9em 0 0.45em; }
  h2 { font-size: 1.32em; font-weight: 700; line-height: 1.4; margin: 0.8em 0 0.35em; }
  h3 { font-size: 1.14em; font-weight: 600; line-height: 1.45; margin: 0.7em 0 0.3em; }
  p { margin: 0.48em 0; }
  mark { border-radius: 4px; padding: 0.05em 0.2em; color: inherit; }
  a { color: #2563eb; text-decoration: underline; text-underline-offset: 3px; }
  img { display: block; width: 80%; max-width: 100%; height: auto; border-radius: 12px; border: 1px solid rgba(0,0,0,0.08); margin: 0.75em 0; }
  img[data-scale="50"] { width: 40%; }
  img[data-scale="75"] { width: 60%; }
  img[data-scale="100"] { width: 80%; }
  img[data-scale="125"] { width: 100%; }
  blockquote { border-left: 3.5px solid #eab308; margin: 0.8em 0; padding: 0.55em 0.95em; background: rgba(234, 179, 8, 0.08); border-radius: 0 10px 10px 0; }
  blockquote p { margin: 0.2em 0; }
  code { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 0.88em; background: #f3f4f6; padding: 0.12em 0.38em; border-radius: 5px; }
  pre { background: #f3f4f6; border: 1px solid rgba(0,0,0,0.08); padding: 12px 14px; border-radius: 12px; overflow-x: auto; font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 0.87em; line-height: 1.55; }
  pre code { background: none; padding: 0; border-radius: 0; font-size: inherit; }
  table { border-collapse: collapse; width: 100%; margin: 0.85em 0; }
  th, td { border: 1px solid #d4d4d8; padding: 8px 10px; text-align: left; vertical-align: top; }
  th { background: #f5f5f7; font-weight: 600; }
  hr { border: none; border-top: 1.5px solid #e4e4e7; margin: 1.1em 0; }
  ul, ol { padding-left: 1.45em; margin: 0.45em 0; }
  ul[data-type="taskList"] { list-style: none; padding-left: 0; margin: 0.55em 0; }
  ul[data-type="taskList"] li { display: flex; align-items: flex-start; gap: 10px; margin: 0.38em 0; }
  ul[data-type="taskList"] li > label { flex: 0 0 auto; margin-top: 3px; }
  ul[data-type="taskList"] li[data-checked="true"] > div { color: #71717a; text-decoration: line-through; }
  .file-attachment-card { display: flex; align-items: center; gap: 12px; padding: 12px 14px; margin: 0.7em 0; border-radius: 14px; background: #f5f5f7; border: 1px solid rgba(0,0,0,0.08); }
  .file-attachment-badge { width: 44px; height: 44px; border-radius: 11px; flex-shrink: 0; display: flex; align-items: center; justify-content: center; font-size: 11px; font-weight: 800; }
  .file-attachment-meta { flex: 1 1 auto; min-width: 0; }
  .file-attachment-name { font-size: 0.92em; font-weight: 600; color: #18181b; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .file-attachment-size { font-size: 0.78em; color: #71717a; margin-top: 2px; }
</style>
</head>
<body>
$titleHeaderHtml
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
