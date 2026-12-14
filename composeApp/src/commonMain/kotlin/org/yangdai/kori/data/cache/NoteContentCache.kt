package org.yangdai.kori.data.cache

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.yangdai.kori.data.local.entity.NoteEntity

/**
 * Thread-safe bounded LRU cache for full [NoteEntity] payloads (including `content`).
 *
 * Keeps only recently viewed / warmed / prefetched notes in memory (~24 entries and ~2M chars cap)
 * while deduplicating concurrent DB loads via shared in-flight [Deferred] handles.
 */
class NoteContentCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxTotalChars: Int = DEFAULT_MAX_TOTAL_CHARS
) {
    private val lock = SyncLock()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // LinkedHashMap preserves insertion order: head = LRU, tail = MRU.
    private val entries = LinkedHashMap<String, CacheEntry>()
    private val inFlight = HashMap<String, Deferred<NoteEntity?>>()
    private var totalChars: Int = 0

    private data class CacheEntry(
        val note: NoteEntity,
        val charCount: Int
    )

    private fun estimateChars(note: NoteEntity): Int =
        note.title.length + note.content.length

    /**
     * Synchronous O(1) lookup for Frame-0 note opening.
     */
    fun getIfPresent(noteId: String): NoteEntity? {
        if (noteId.isEmpty()) return null
        return lock.withLock {
            val existing = entries.remove(noteId) ?: return@withLock null
            entries[noteId] = existing // promote to MRU
            existing.note
        }
    }

    /**
     * Returns an existing in-flight load for [noteId], if any.
     */
    fun getInFlight(noteId: String): Deferred<NoteEntity?>? {
        if (noteId.isEmpty()) return null
        return lock.withLock {
            inFlight[noteId]
        }
    }

    /**
     * Inserts or updates [note] in the cache, respecting entry-count and character budgets.
     * Detaches any in-flight read for [note.id] so stale DB results can never overwrite it.
     */
    fun put(note: NoteEntity) {
        if (note.id.isEmpty()) return
        val charCount = estimateChars(note)
        lock.withLock {
            inFlight.remove(note.id)
            putLocked(note, charCount)
        }
    }

    private fun putLocked(note: NoteEntity, charCount: Int) {
        entries.remove(note.id)?.let { old ->
            totalChars = (totalChars - old.charCount).coerceAtLeast(0)
        }
        // Do not cache an oversized single note that exceeds the total character budget.
        if (charCount > maxTotalChars) {
            return
        }
        entries[note.id] = CacheEntry(note = note, charCount = charCount)
        totalChars += charCount
        trimToBudgetLocked(protectedId = note.id)
    }

    private fun trimToBudgetLocked(protectedId: String?) {
        while (entries.size > maxEntries || (totalChars > maxTotalChars && entries.size > 1)) {
            val iterator = entries.entries.iterator()
            if (!iterator.hasNext()) break
            var candidate = iterator.next()
            if (candidate.key == protectedId && iterator.hasNext()) {
                candidate = iterator.next()
            }
            if (candidate.key == protectedId) break
            totalChars = (totalChars - candidate.value.charCount).coerceAtLeast(0)
            entries.remove(candidate.key)
        }
    }

    /**
     * Deduplicated prefetch that returns either a completed [Deferred] on cache hit,
     * an existing in-flight [Deferred] if a read is already underway, or starts a new
     * background IO read via [loader].
     */
    fun prefetch(
        noteId: String,
        loader: suspend (String) -> NoteEntity?
    ): Deferred<NoteEntity?> {
        if (noteId.isEmpty()) return CompletableDeferred(null)

        var deferredToStart: Deferred<NoteEntity?>? = null
        val resultDeferred = lock.withLock {
            entries.remove(noteId)?.let { hit ->
                entries[noteId] = hit
                return@withLock CompletableDeferred(hit.note)
            }
            val existing = inFlight[noteId]
            if (existing != null && !existing.isCompleted) {
                return@withLock existing
            }

            lateinit var created: Deferred<NoteEntity?>
            created = ioScope.async(start = CoroutineStart.LAZY) {
                try {
                    val loaded = loader(noteId)
                    lock.withLock {
                        // Only commit to LRU if this in-flight handle was not detached by a
                        // concurrent put()/invalidate()/invalidateAll() on the same noteId.
                        if (inFlight[noteId] === created) {
                            inFlight.remove(noteId)
                            if (loaded != null) {
                                putLocked(loaded, estimateChars(loaded))
                            }
                        }
                    }
                    loaded
                } catch (t: Throwable) {
                    lock.withLock {
                        if (inFlight[noteId] === created) {
                            inFlight.remove(noteId)
                        }
                    }
                    throw t
                }
            }
            inFlight[noteId] = created
            deferredToStart = created
            created
        }

        deferredToStart?.start()
        return resultDeferred
    }

    /**
     * Fast path for repository reads: returns cached copy if present, otherwise awaits
     * any shared in-flight prefetch or starts one.
     */
    suspend fun getOrLoad(
        noteId: String,
        loader: suspend (String) -> NoteEntity?
    ): NoteEntity? {
        getIfPresent(noteId)?.let { return it }
        return prefetch(noteId, loader).await()
    }

    fun invalidate(noteId: String) {
        if (noteId.isEmpty()) return
        lock.withLock {
            inFlight.remove(noteId)
            entries.remove(noteId)?.let { old ->
                totalChars = (totalChars - old.charCount).coerceAtLeast(0)
            }
        }
    }

    fun invalidate(noteIds: Collection<String>) {
        if (noteIds.isEmpty()) return
        lock.withLock {
            for (id in noteIds) {
                inFlight.remove(id)
                entries.remove(id)?.let { old ->
                    totalChars = (totalChars - old.charCount).coerceAtLeast(0)
                }
            }
        }
    }

    fun invalidateAll() {
        lock.withLock {
            inFlight.clear()
            entries.clear()
            totalChars = 0
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 24
        const val DEFAULT_MAX_TOTAL_CHARS = 2_000_000
    }
}
