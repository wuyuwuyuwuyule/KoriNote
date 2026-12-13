package org.yangdai.kori.presentation.navigation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import kotlin.time.TimeSource

@Immutable
data class CardTransitionSnapshot(
    val title: String,
    val preview: String,
    val timeLabel: String,
    val isPinned: Boolean,
    val specialTypeLabel: String?,
    val containerColor: Color,
    val titleColor: Color,
    val previewColor: Color,
    val metaColor: Color,
    val maxPreviewLines: Int = 2,
    val showPreview: Boolean = true
)

@Immutable
data class CardTransitionOrigin(
    val noteId: String?,
    val boundsInRoot: Rect,
    val pivotX: Float,
    val pivotY: Float,
    val mark: TimeSource.Monotonic.ValueTimeMark,
    val cornerRadiusDp: Float = 16f,
    val snapshot: CardTransitionSnapshot? = null
)

class CardTransitionRegistry {
    var rootWidthPx: Float = 0f
        private set
    var rootHeightPx: Float = 0f
        private set

    private var latestOrigin: CardTransitionOrigin? = null
    private val originByNoteId = LinkedHashMap<String, CardTransitionOrigin>(24, 0.75f)
    private val liveBoundsByNoteId = LinkedHashMap<String, Rect>(48, 0.75f)

    fun updateRootSize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            rootWidthPx = widthPx.toFloat()
            rootHeightPx = heightPx.toFloat()
        }
    }

    fun updateLiveBounds(noteId: String, boundsInRoot: Rect) {
        if (noteId.isEmpty() || boundsInRoot.width <= 0f || boundsInRoot.height <= 0f) return
        liveBoundsByNoteId[noteId] = boundsInRoot
        if (liveBoundsByNoteId.size > 64) {
            val oldestKey = liveBoundsByNoteId.keys.firstOrNull()
            if (oldestKey != null) {
                liveBoundsByNoteId.remove(oldestKey)
            }
        }
    }

    fun recordOrigin(
        noteId: String?,
        boundsInRoot: Rect,
        cornerRadiusDp: Float = if (noteId.isNullOrEmpty()) 28f else 16f,
        snapshot: CardTransitionSnapshot? = null
    ) {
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
            mark = TimeSource.Monotonic.markNow(),
            cornerRadiusDp = cornerRadiusDp,
            snapshot = snapshot
        )
        latestOrigin = origin
        if (!noteId.isNullOrEmpty()) {
            liveBoundsByNoteId[noteId] = boundsInRoot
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
        val base = if (!noteId.isNullOrEmpty()) {
            originByNoteId[noteId] ?: latestOrigin?.takeIf { it.noteId == null || it.noteId == noteId }
        } else {
            latestOrigin
        } ?: return null

        val liveBounds = if (!noteId.isNullOrEmpty()) liveBoundsByNoteId[noteId] else null
        if (liveBounds != null && isReasonablyOnScreen(liveBounds)) {
            val w = rootWidthPx.takeIf { it > 1f } ?: (liveBounds.right.coerceAtLeast(1f))
            val h = rootHeightPx.takeIf { it > 1f } ?: (liveBounds.bottom.coerceAtLeast(1f))
            return base.copy(
                boundsInRoot = liveBounds,
                pivotX = (liveBounds.center.x / w).coerceIn(0.08f, 0.92f),
                pivotY = (liveBounds.center.y / h).coerceIn(0.08f, 0.92f)
            )
        }
        return base
    }

    private fun isReasonablyOnScreen(rect: Rect): Boolean {
        if (rootWidthPx <= 1f || rootHeightPx <= 1f) return true
        return rect.bottom > 0f && rect.top < rootHeightPx && rect.right > 0f && rect.left < rootWidthPx
    }
}

val LocalCardTransitionRegistry = staticCompositionLocalOf { CardTransitionRegistry() }
