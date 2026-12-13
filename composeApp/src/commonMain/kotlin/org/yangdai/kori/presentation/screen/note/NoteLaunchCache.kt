package org.yangdai.kori.presentation.screen.note

import org.yangdai.kori.data.local.entity.NoteEntity

/**
 * Single-slot synchronous handoff cache so tapping an existing note card hydrates
 * NoteViewModel on Frame 0 before the first composition of NoteScreen.
 * This eliminates the async DB delay that made Rich Text vs Markdown entry animations
 * feel out-of-sync under MINIMAL_ORIGINAL and other presets.
 */
object NoteLaunchCache {
    private var cachedNote: NoteEntity? = null

    fun prime(note: NoteEntity?) {
        cachedNote = note
    }

    fun consume(noteId: String): NoteEntity? {
        val hit = cachedNote
        if (hit != null && hit.id == noteId) {
            cachedNote = null
            return hit
        }
        return null
    }
}
