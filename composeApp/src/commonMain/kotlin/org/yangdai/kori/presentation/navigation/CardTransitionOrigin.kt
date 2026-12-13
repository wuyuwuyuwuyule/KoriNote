package org.yangdai.kori.presentation.navigation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import kotlin.time.TimeSource

@Immutable
data class CardTransitionOrigin(
    val noteId: String?,
    val boundsInRoot: Rect,
    val pivotX: Float,
    val pivotY: Float,
    val mark: TimeSource.Monotonic.ValueTimeMark
)

class CardTransitionRegistry {
    private var rootWidthPx: Float = 0f
    private var rootHeightPx: Float = 0f

    private var latestOrigin: CardTransitionOrigin? = null
    private val originByNoteId = LinkedHashMap<String, CardTransitionOrigin>(24, 0.75f)

    fun updateRootSize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            rootWidthPx = widthPx.toFloat()
            rootHeightPx = heightPx.toFloat()
        }
    }

    fun recordOrigin(noteId: String?, boundsInRoot: Rect) {
        if (boundsInRoot.width <= 0f || boundsInRoot.height <= 0f) return
        val w = rootWidthPx.takeIf { it > 1f } ?: (boundsInRoot.right.coerceAtLeast(1f))
        val h = rootHeightPx.takeIf { it > 1f } ?: (boundsInRoot.bottom.coerceAtLeast(1f))
        val pivotX = (boundsInRoot.center.x / w).coerceIn(0.08f, 0.92f)
        val pivotY = (boundsInRoot.center.y / h).coerceIn(0.08f, 0.92f)
        val origin = CardTransitionOrigin(
            noteId = noteId,
            boundsInRoot = boundsInRoot,
            pivotX = pivotX,
            pivotY = pivotY,
            mark = TimeSource.Monotonic.markNow()
        )
        latestOrigin = origin
        if (!noteId.isNullOrEmpty()) {
            originByNoteId[noteId] = origin
            if (originByNoteId.size > 32) {
                val oldestKey = originByNoteId.keys.firstOrNull()
                if (oldestKey != null) {
                    originByNoteId.remove(oldestKey)
                }
            }
        }
    }

    fun resolveForNoteEnter(noteId: String?): CardTransitionOrigin? {
        if (!noteId.isNullOrEmpty()) {
            originByNoteId[noteId]?.let { candidate ->
                if (candidate.mark.elapsedNow().inWholeMilliseconds <= 2500L) {
                    return candidate
                }
            }
        }
        val recent = latestOrigin ?: return null
        return recent.takeIf {
            it.mark.elapsedNow().inWholeMilliseconds <= 1800L &&
                (noteId.isNullOrEmpty() || it.noteId == null || it.noteId == noteId)
        }
    }

    fun resolveForNoteExit(noteId: String?): CardTransitionOrigin? {
        if (!noteId.isNullOrEmpty()) {
            originByNoteId[noteId]?.let { return it }
        }
        return latestOrigin
    }
}

val LocalCardTransitionRegistry = staticCompositionLocalOf { CardTransitionRegistry() }
