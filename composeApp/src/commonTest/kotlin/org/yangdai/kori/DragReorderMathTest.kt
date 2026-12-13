package org.yangdai.kori

import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.presentation.component.BlockBounds
import org.yangdai.kori.presentation.component.SwapDirection
import org.yangdai.kori.presentation.component.computeAutoScrollDeltaPx
import org.yangdai.kori.presentation.component.evaluateSwapDirection
import org.yangdai.kori.presentation.component.flattenFolderHierarchyIds
import org.yangdai.kori.presentation.component.reconcilePendingFolderHierarchy
import org.yangdai.kori.presentation.component.reconcilePendingOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DragReorderMathTest {

    private fun folder(
        id: String,
        name: String = id,
        parentId: String? = null,
        isStarred: Boolean = false,
        noteCount: Int = 0
    ) = FolderWithNoteCount(
        folder = FolderEntity(id = id, name = name, parentId = parentId, isStarred = isStarred),
        noteCount = noteCount
    )

    @Test
    fun variableHeightShortPastTallHasNoPingPongHysteresis() {
        // Short item (60px) above Tall item (200px), gap = 8px
        val shortHeight = 60f
        val tallHeight = 200f
        val gap = 8f
        val hysteresis = 2f

        // Before swap: Short [0..60], Tall [68..268] (center = 168)
        val tallBefore = BlockBounds(top = shortHeight + gap, bottom = shortHeight + gap + tallHeight)

        // Just before threshold: Short bottom = 169 <= 170 -> no swap
        assertEquals(
            SwapDirection.NONE,
            evaluateSwapDirection(
                draggedVisualTop = 109f,
                draggedHeight = shortHeight,
                prevNeighbor = null,
                nextNeighbor = tallBefore,
                hysteresisPx = hysteresis
            )
        )

        // Crosses threshold: Short top = 111 -> bottom = 171 > 170 -> swap DOWN
        val swapTop = 111f
        assertEquals(
            SwapDirection.DOWN,
            evaluateSwapDirection(
                draggedVisualTop = swapTop,
                draggedHeight = shortHeight,
                prevNeighbor = null,
                nextNeighbor = tallBefore,
                hysteresisPx = hysteresis
            )
        )

        // Immediately after swap at the EXACT same visual position:
        // Tall is now [0..200] (center = 100), Short is at [208..268]
        val tallAfter = BlockBounds(top = 0f, bottom = tallHeight)
        assertEquals(
            SwapDirection.NONE,
            evaluateSwapDirection(
                draggedVisualTop = swapTop,
                draggedHeight = shortHeight,
                prevNeighbor = tallAfter,
                nextNeighbor = null,
                hysteresisPx = hysteresis
            )
        )

        // Must drag back UP past Tall's new center - hysteresis (98) to swap UP
        assertEquals(
            SwapDirection.UP,
            evaluateSwapDirection(
                draggedVisualTop = 97f,
                draggedHeight = shortHeight,
                prevNeighbor = tallAfter,
                nextNeighbor = null,
                hysteresisPx = hysteresis
            )
        )
    }

    @Test
    fun variableHeightTallPastShortAndParentBlockPastSingleFolderHaveNoPingPong() {
        // Parent+2-subfolders block (220px) above single folder (68px), gap = 8px
        val parentBlockHeight = 220f
        val singleHeight = 68f
        val gap = 8f
        val hysteresis = 2f

        // Before swap: Block [0..220], Single [228..296] (center = 262)
        val singleBefore = BlockBounds(top = parentBlockHeight + gap, bottom = parentBlockHeight + gap + singleHeight)

        // Dragging down by 45px: visualTop = 45, visualBottom = 265 > 264 -> swap DOWN
        val swapTop = 45f
        assertEquals(
            SwapDirection.DOWN,
            evaluateSwapDirection(
                draggedVisualTop = swapTop,
                draggedHeight = parentBlockHeight,
                prevNeighbor = null,
                nextNeighbor = singleBefore,
                hysteresisPx = hysteresis
            )
        )

        // Immediately after swap at the SAME visualTop = 45:
        // Single is now [0..68] (center = 34), Block is [76..296]
        val singleAfter = BlockBounds(top = 0f, bottom = singleHeight)
        assertEquals(
            SwapDirection.NONE,
            evaluateSwapDirection(
                draggedVisualTop = swapTop,
                draggedHeight = parentBlockHeight,
                prevNeighbor = singleAfter,
                nextNeighbor = null,
                hysteresisPx = hysteresis
            )
        )

        // Dragging UP past 34 - 2 = 32 swaps back UP
        assertEquals(
            SwapDirection.UP,
            evaluateSwapDirection(
                draggedVisualTop = 31f,
                draggedHeight = parentBlockHeight,
                prevNeighbor = singleAfter,
                nextNeighbor = null,
                hysteresisPx = hysteresis
            )
        )
    }

    @Test
    fun autoScrollComputesQuadraticEdgeDeltasAndRespectsScrollBounds() {
        // Middle of viewport -> 0
        assertEquals(
            0f,
            computeAutoScrollDeltaPx(
                pointerYInViewport = 500f,
                viewportHeight = 1000f,
                edgeZonePx = 100f,
                maxSpeedPxPerSec = 800f,
                deltaTimeSec = 0.016f,
                canScrollBackward = true,
                canScrollForward = true
            )
        )

        // Near top edge (halfway into 100px zone -> factor 0.5 -> factor^2 = 0.25)
        val topDelta = computeAutoScrollDeltaPx(
            pointerYInViewport = 50f,
            viewportHeight = 1000f,
            edgeZonePx = 100f,
            maxSpeedPxPerSec = 800f,
            deltaTimeSec = 0.016f,
            canScrollBackward = true,
            canScrollForward = true
        )
        assertTrue(topDelta < 0f)
        assertEquals(-0.25f * 800f * 0.016f, topDelta, 0.001f)

        // At top edge but cannot scroll backward -> 0
        assertEquals(
            0f,
            computeAutoScrollDeltaPx(
                pointerYInViewport = 10f,
                viewportHeight = 1000f,
                edgeZonePx = 100f,
                maxSpeedPxPerSec = 800f,
                deltaTimeSec = 0.016f,
                canScrollBackward = false,
                canScrollForward = true
            )
        )

        // Near bottom edge -> positive scroll down
        val bottomDelta = computeAutoScrollDeltaPx(
            pointerYInViewport = 950f,
            viewportHeight = 1000f,
            edgeZonePx = 100f,
            maxSpeedPxPerSec = 800f,
            deltaTimeSec = 0.016f,
            canScrollBackward = true,
            canScrollForward = true
        )
        assertTrue(bottomDelta > 0f)
        assertEquals(0.25f * 800f * 0.016f, bottomDelta, 0.001f)
    }

    @Test
    fun reconcilePendingOrderPreventsStaleRevertAndAdoptsExternalChanges() {
        data class Item(val id: String, val label: String)

        val stalePersisted = listOf(Item("a", "A-v2"), Item("b", "B-v2"), Item("c", "C-v2"))
        val pending = listOf("c", "a", "b")

        // Stale emission keeps pending order while refreshing item labels
        val (kept, clear1) = reconcilePendingOrder(stalePersisted, pending) { it.id }
        assertFalse(clear1)
        assertEquals(listOf("c", "a", "b"), kept.map { it.id })
        assertEquals(listOf("C-v2", "A-v2", "B-v2"), kept.map { it.label })

        // Matching emission clears pending
        val matchedPersisted = listOf(Item("c", "C-v2"), Item("a", "A-v2"), Item("b", "B-v2"))
        val (matched, clear2) = reconcilePendingOrder(matchedPersisted, pending) { it.id }
        assertTrue(clear2)
        assertEquals(listOf("c", "a", "b"), matched.map { it.id })

        // External deletion/addition immediately adopts persisted and clears pending
        val externalPersisted = listOf(Item("a", "A-v2"), Item("b", "B-v2"))
        val (external, clear3) = reconcilePendingOrder(externalPersisted, pending) { it.id }
        assertTrue(clear3)
        assertEquals(listOf("a", "b"), external.map { it.id })
    }

    @Test
    fun reconcilePendingFolderHierarchyPreservesOptimisticOrderAndDetectsStructuralChange() {
        val acg = FolderTreeNode(
            parent = folder("acg", "ACG", noteCount = 2),
            children = listOf(
                folder("game", "游戏", parentId = "acg", noteCount = 5),
                folder("anime", "动画", parentId = "acg", noteCount = 3)
            )
        )
        val study = FolderTreeNode(parent = folder("study", "学习", noteCount = 4))

        // Optimistic local hierarchy moved study above acg
        val local = listOf(study, acg)
        val pending = flattenFolderHierarchyIds(local)
        assertEquals(listOf("study", "acg", "game", "anime"), pending)

        // Stale DB emission still has acg before study (with updated noteCount on study)
        val stalePersisted = listOf(
            acg,
            FolderTreeNode(parent = folder("study", "学习", noteCount = 9))
        )
        val (kept, clear1) = reconcilePendingFolderHierarchy(stalePersisted, local, pending)
        assertFalse(clear1)
        assertEquals(listOf("study", "acg", "game", "anime"), flattenFolderHierarchyIds(kept))
        assertEquals(9, kept.first().directNoteCount)

        // Matching DB emission clears pending
        val matchedPersisted = listOf(
            FolderTreeNode(parent = folder("study", "学习", noteCount = 9)),
            acg
        )
        val (matched, clear2) = reconcilePendingFolderHierarchy(matchedPersisted, local, pending)
        assertTrue(clear2)
        assertEquals(pending, flattenFolderHierarchyIds(matched))

        // Pin toggle changes isStarred -> immediately adopts persisted & clears pending
        val pinChangedPersisted = listOf(
            FolderTreeNode(parent = folder("study", "学习", isStarred = true, noteCount = 9)),
            acg
        )
        val (pinChanged, clear3) = reconcilePendingFolderHierarchy(pinChangedPersisted, local, pending)
        assertTrue(clear3)
        assertTrue(pinChanged.first().folder.isStarred)
    }
}
