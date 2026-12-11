package org.yangdai.kori.presentation.screen.settings

import kotlinx.serialization.Serializable
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.TodoEntity

@Serializable
data class BackupData(
    val notes: List<NoteEntity>,
    val folders: List<FolderEntity>,
    val todos: List<TodoEntity> = emptyList()
)

data class BackupPackagePayload(
    val json: String,
    val mediaRelativePaths: List<String>
)

private val APP_ASSETS_FILE_REGEX = Regex(
    pattern = """https?://appassets\.androidplatform\.net/files/([^"'\s<>)\]#?]+)""",
    option = RegexOption.IGNORE_CASE
)

private val HTML_LOCAL_FILES_ATTR_REGEX = Regex(
    pattern = """\b(?:src|data-src|href)\s*=\s*["']/files/([^"'#?]+)["']""",
    option = RegexOption.IGNORE_CASE
)

private val MARKDOWN_LOCAL_FILES_REGEX = Regex(
    pattern = """\]\(/files/([^)\s#?]+)"""
)

private fun percentDecodeUtf8(input: String): String {
    if (!input.contains('%')) return input
    val out = ArrayList<Byte>(input.length * 2)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '%' && i + 2 < input.length) {
            val hi = input[i + 1].digitToIntOrNull(16)
            val lo = input[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                out.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        val bytes = ch.toString().encodeToByteArray()
        for (b in bytes) out.add(b)
        i++
    }
    return ByteArray(out.size) { idx -> out[idx] }.decodeToString()
}

private fun sanitizeBackupRelativePath(raw: String): String? {
    val cleaned = percentDecodeUtf8(raw.replace("&amp;", "&").trim())
        .replace('\\', '/')
        .trimStart('/')
    if (cleaned.isEmpty()) return null
    val segments = cleaned.split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
    return segments.joinToString("/")
}

/**
 * Extracts all internal-storage relative media paths (images, attachments, drawings)
 * currently referenced by [notes] so backup ZIPs include media without orphaned garbage.
 */
fun extractBackupMediaRelativePaths(notes: List<NoteEntity>): List<String> {
    val paths = LinkedHashSet<String>()
    for (note in notes) {
        if (note.noteType == NoteType.Drawing && note.id.isNotBlank()) {
            sanitizeBackupRelativePath("${note.id}/ink.png")?.let { paths.add(it) }
        }
        val content = note.content
        if (content.isBlank()) continue

        APP_ASSETS_FILE_REGEX.findAll(content).forEach { match ->
            sanitizeBackupRelativePath(match.groupValues[1])?.let { paths.add(it) }
        }
        HTML_LOCAL_FILES_ATTR_REGEX.findAll(content).forEach { match ->
            sanitizeBackupRelativePath(match.groupValues[1])?.let { paths.add(it) }
        }
        MARKDOWN_LOCAL_FILES_REGEX.findAll(content).forEach { match ->
            sanitizeBackupRelativePath(match.groupValues[1])?.let { paths.add(it) }
        }
    }
    return paths.toList()
}

private const val KEY = "OpenNoteBackupKey@COPYRIGHT-YANGSCODEHUB"

/**
 * Attempts to de-obfuscate the data if it's obfuscated, otherwise returns it as-is
 * @param data The potentially obfuscated data
 * @return Original JSON string
 */
fun decryptBackupDataWithCompatibility(data: String): String {
    // Check if data is obfuscated by looking for the marker
    if (!data.startsWith("ENC:")) {
        return data // Not obfuscated, return as-is for backward compatibility
    }

    // Remove marker
    val obfuscatedText = data.substring(4)

    // De-obfuscate using XOR with the same key
    return obfuscateWithXOR(obfuscatedText)
}

/**
 * XOR-based obfuscation/de-obfuscation function
 * Same function works for both encryption and decryption due to XOR properties
 */
private fun obfuscateWithXOR(input: String): String {
    val result = StringBuilder()
    val inputChars = input.toCharArray()
    val keyChars = KEY.toCharArray()

    for (i in inputChars.indices) {
        val keyChar = keyChars[i % keyChars.size]
        val obfuscatedChar = inputChars[i].code xor keyChar.code
        result.append(obfuscatedChar.toChar())
    }

    return result.toString()
}

@Serializable
data class ONoteEntity(
    val id: Long? = null,
    val title: String = "",
    val content: String = "",
    val folderId: Long? = null,
    val isMarkdown: Boolean = true,
    val isDeleted: Boolean = false,
    val timestamp: Long
)

@Serializable
data class OFolderEntity(
    val id: Long? = null,
    val name: String = "",
    val color: Int? = null
)

@Serializable
data class OpenNoteBackupData(
    val notes: List<ONoteEntity>,
    val folders: List<OFolderEntity>
)