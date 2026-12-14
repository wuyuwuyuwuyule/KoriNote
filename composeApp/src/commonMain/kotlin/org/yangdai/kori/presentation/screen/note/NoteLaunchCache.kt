package org.yangdai.kori.presentation.screen.note

import kotlinx.coroutines.Deferred
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSummary

sealed interface PrimedNoteLaunch {
    val noteId: String

    data class Full(val note: NoteEntity) : PrimedNoteLaunch {
        override val noteId: String get() = note.id
    }

    data class Summary(
        val summary: NoteSummary,
        val pendingLoad: Deferred<NoteEntity?>? = null
    ) : PrimedNoteLaunch {
        override val noteId: String get() = summary.id
    }
}

/**
 * Two-tier synchronous handoff cache so tapping an existing note card hydrates
 * NoteViewModel on Frame 0 before the first composition of NoteScreen:
 * - [primeFull]: full [NoteEntity] from LRU cache (zero-delay Frame-0 editor bootstrap).
 * - [primeSummary]: lightweight [NoteSummary] + in-flight [Deferred] prefetch so title and
 *   metadata render on Frame 0 while full content arrives from the already-started IO load.
 */
object NoteLaunchCache {
    private var primed: PrimedNoteLaunch? = null

    fun primeFull(note: NoteEntity) {
        primed = PrimedNoteLaunch.Full(note)
    }

    fun primeSummary(summary: NoteSummary, pendingLoad: Deferred<NoteEntity?>? = null) {
        primed = PrimedNoteLaunch.Summary(summary = summary, pendingLoad = pendingLoad)
    }

    fun consume(noteId: String): PrimedNoteLaunch? {
        val hit = primed
        if (hit != null && hit.noteId == noteId) {
            primed = null
            return hit
        }
        return null
    }
}
