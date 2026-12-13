package org.yangdai.kori.presentation.component

import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.domain.model.FolderTreeNode

/**
 * Vertical layout bounds `[top, bottom]` of a single list item or a grouped parent+children block
 * in LazyColumn content coordinates.
 */
data class BlockBounds(
    val top: Float,
    val bottom: Float
) {
    val height: Float
        get() = bottom - top

    val center: Float
        get() = (top + bottom) * 0.5f
}

enum class SwapDirection {
    NONE,
    DOWN,
    UP
}

/**
 * Evaluates whether a dragged item (or parent+children block) should swap with its adjacent neighbor.
 *
 * Uses leading-edge vs neighbor-center crossing:
 * - Swap DOWN when `draggedVisualBottom > nextNeighbor.center + hysteresisPx`
 * - Swap UP when `draggedVisualTop < prevNeighbor.center - hysteresisPx`
 *
 * Algebraically, for any positive dragged height H_D, neighbor height H_N, and gap G >= 0:
 * - DOWN triggers at `draggedVisualTop > y0 + G + H_N / 2 + hysteresisPx`
 * - UP (after swapping) triggers at `draggedVisualTop < y0 + H_N / 2 - hysteresisPx`
 * The gap between thresholds is `G + 2 * hysteresisPx`, which is strictly positive and makes
 * ping-pong oscillation mathematically impossible for any combination of item heights.
 */
fun evaluateSwapDirection(
    draggedVisualTop: Float,
    draggedHeight: Float,
    prevNeighbor: BlockBounds?,
    nextNeighbor: BlockBounds?,
    hysteresisPx: Float = 0f
): SwapDirection {
    val draggedVisualBottom = draggedVisualTop + draggedHeight
    if (nextNeighbor != null && draggedVisualBottom > nextNeighbor.center + hysteresisPx) {
        return SwapDirection.DOWN
    }
    if (prevNeighbor != null && draggedVisualTop < prevNeighbor.center - hysteresisPx) {
        return SwapDirection.UP
    }
    return SwapDirection.NONE
}

/**
 * Computes frame-rate-independent quadratic auto-scroll delta when the finger enters
 * the top or bottom edge zone of the list viewport.
 */
fun computeAutoScrollDeltaPx(
    pointerYInViewport: Float,
    viewportHeight: Float,
    edgeZonePx: Float,
    maxSpeedPxPerSec: Float,
    deltaTimeSec: Float,
    canScrollBackward: Boolean,
    canScrollForward: Boolean
): Float {
    if (viewportHeight <= 0f || edgeZonePx <= 0f || maxSpeedPxPerSec <= 0f || deltaTimeSec <= 0f) {
        return 0f
    }
    val clampedDt = deltaTimeSec.coerceAtMost(0.05f)
    return when {
        pointerYInViewport < edgeZonePx && canScrollBackward -> {
            val factor = ((edgeZonePx - pointerYInViewport) / edgeZonePx).coerceIn(0f, 1f)
            -(factor * factor * maxSpeedPxPerSec * clampedDt)
        }

        pointerYInViewport > viewportHeight - edgeZonePx && canScrollForward -> {
            val factor = ((pointerYInViewport - (viewportHeight - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
            +(factor * factor * maxSpeedPxPerSec * clampedDt)
        }

        else -> 0f
    }
}

/**
 * Reconciles an optimistic local reorder against incoming persisted list emissions to avoid
 * a 1-3 frame revert flash while Room finishes persisting the new sort order.
 *
 * Returns `(listToDisplay, shouldClearPending)`.
 */
fun <T> reconcilePendingOrder(
    persisted: List<T>,
    pendingOrderIds: List<String>?,
    idOf: (T) -> String
): Pair<List<T>, Boolean> {
    if (pendingOrderIds == null) return persisted to false
    val persistedIds = persisted.map(idOf)
    if (persistedIds == pendingOrderIds) {
        return persisted to true
    }
    if (persistedIds.size != pendingOrderIds.size || persistedIds.toSet() != pendingOrderIds.toSet()) {
        return persisted to true
    }
    val byId = persisted.associateBy(idOf)
    val reordered = pendingOrderIds.mapNotNull { byId[it] }
    return if (reordered.size == persisted.size) {
        reordered to false
    } else {
        persisted to true
    }
}

/**
 * Flattens a two-level folder hierarchy into its ordered list of folder IDs
 * (each parent immediately followed by its children).
 */
fun flattenFolderHierarchyIds(hierarchy: List<FolderTreeNode>): List<String> =
    buildList {
        for (node in hierarchy) {
            add(node.folder.id)
            for (child in node.children) {
                add(child.folder.id)
            }
        }
    }

/**
 * Reconciles an optimistic local two-level folder hierarchy against incoming persisted emissions.
 * Keeps the optimistic local order while waiting for Room + DataStore(MANUAL) to settle,
 * while immediately refreshing folder names/note counts and adopting external structural changes
 * (add/delete/pin/reparent).
 *
 * Returns `(hierarchyToDisplay, shouldClearPending)`.
 */
fun reconcilePendingFolderHierarchy(
    persistedHierarchy: List<FolderTreeNode>,
    localHierarchy: List<FolderTreeNode>,
    pendingOrderedIds: List<String>?
): Pair<List<FolderTreeNode>, Boolean> {
    if (pendingOrderedIds == null) return persistedHierarchy to false
    val persistedIds = flattenFolderHierarchyIds(persistedHierarchy)
    if (persistedIds == pendingOrderedIds) {
        return persistedHierarchy to true
    }

    val persistedById = HashMap<String, FolderWithNoteCount>()
    for (node in persistedHierarchy) {
        persistedById[node.folder.id] = node.parent
        for (child in node.children) {
            persistedById[child.folder.id] = child
        }
    }

    if (persistedById.size != pendingOrderedIds.size) {
        return persistedHierarchy to true
    }

    // Verify every folder still belongs to the same parent and pin group; otherwise accept persisted immediately
    val refreshedNodes = ArrayList<FolderTreeNode>(localHierarchy.size)
    for (localNode in localHierarchy) {
        val freshParent = persistedById[localNode.folder.id] ?: return persistedHierarchy to true
        if (freshParent.folder.parentId != localNode.folder.parentId ||
            freshParent.folder.isStarred != localNode.folder.isStarred
        ) {
            return persistedHierarchy to true
        }
        val freshChildren = ArrayList<FolderWithNoteCount>(localNode.children.size)
        for (localChild in localNode.children) {
            val freshChild = persistedById[localChild.folder.id] ?: return persistedHierarchy to true
            if (freshChild.folder.parentId != localChild.folder.parentId ||
                freshChild.folder.isStarred != localChild.folder.isStarred
            ) {
                return persistedHierarchy to true
            }
            freshChildren.add(freshChild)
        }
        refreshedNodes.add(FolderTreeNode(parent = freshParent, children = freshChildren))
    }

    return refreshedNodes to false
}
