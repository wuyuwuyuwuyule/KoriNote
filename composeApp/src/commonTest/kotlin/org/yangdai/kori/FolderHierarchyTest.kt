package org.yangdai.kori

import kotlinx.serialization.json.Json
import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.domain.model.buildFolderHierarchy
import org.yangdai.kori.domain.model.canAssignParentFolder
import org.yangdai.kori.domain.model.computeExcludedFolderIds
import org.yangdai.kori.domain.model.eligibleParentFoldersFor
import org.yangdai.kori.domain.model.flattenFolderHierarchy
import org.yangdai.kori.domain.model.formatFolderPath
import org.yangdai.kori.domain.model.sanitizeTwoLevelFolders
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode.Companion.toInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderHierarchyTest {

    private fun entry(
        id: String,
        name: String,
        parentId: String? = null,
        noteCount: Int = 0
    ) = FolderWithNoteCount(
        folder = FolderEntity(id = id, name = name, parentId = parentId),
        noteCount = noteCount
    )

    @Test
    fun buildHierarchyGroupsChildrenAndAggregatesCounts() {
        val list = listOf(
            entry("daily", "日常", noteCount = 5),
            entry("games", "游戏记录", noteCount = 2),
            entry("rpg", "RPG", parentId = "games", noteCount = 6),
            entry("indie", "独立游戏", parentId = "games", noteCount = 4),
            entry("work", "工作", noteCount = 3)
        )

        val tree = buildFolderHierarchy(list)
        assertEquals(listOf("daily", "games", "work"), tree.map { it.folder.id })

        val gamesNode = tree[1]
        assertTrue(gamesNode.hasChildren)
        assertEquals(2, gamesNode.directNoteCount)
        assertEquals(12, gamesNode.totalNoteCount)
        assertEquals(listOf("rpg", "indie"), gamesNode.children.map { it.folder.id })

        val flat = flattenFolderHierarchy(list)
        assertEquals(listOf("daily", "games", "rpg", "indie", "work"), flat.map { it.folder.id })
        assertFalse(flat[1].isSubFolder)
        assertEquals(2, flat[1].childCount)
        assertEquals(12, flat[1].totalNoteCount)
        assertTrue(flat[2].isSubFolder)
        assertEquals("游戏记录", flat[2].parentName)
    }

    @Test
    fun buildHierarchyPromotesOrphansAndThirdLevelSafely() {
        val list = listOf(
            entry("games", "游戏记录", noteCount = 1),
            entry("rpg", "RPG", parentId = "games", noteCount = 2),
            entry("jrpg", "JRPG", parentId = "rpg", noteCount = 3),
            entry("orphan", "孤儿", parentId = "missing_parent", noteCount = 4)
        )

        val tree = buildFolderHierarchy(list)
        assertEquals(listOf("games", "jrpg", "orphan"), tree.map { it.folder.id })
        assertEquals(listOf("rpg"), tree[0].children.map { it.folder.id })
    }

    @Test
    fun canAssignParentEnforcesStrictTwoLevelLimit() {
        val all = listOf(
            FolderEntity(id = "games", name = "游戏记录"),
            FolderEntity(id = "rpg", name = "RPG", parentId = "games"),
            FolderEntity(id = "work", name = "工作")
        )

        // Cannot be own parent
        assertFalse(canAssignParentFolder("work", "work", all))
        // Cannot nest under an existing subfolder (would become 3 levels)
        assertFalse(canAssignParentFolder("work", "rpg", all))
        // Cannot demote a folder that already has children
        assertFalse(canAssignParentFolder("games", "work", all))
        assertTrue(eligibleParentFoldersFor("games", all).isEmpty())

        // Valid: leaf top-level folder can move under another top-level folder
        assertTrue(canAssignParentFolder("work", "games", all))
        assertEquals(listOf("games"), eligibleParentFoldersFor("work", all).map { it.id })

        // Valid: promoting a subfolder back to top level
        assertTrue(canAssignParentFolder("rpg", null, all))
        assertEquals(listOf("games", "work"), eligibleParentFoldersFor("rpg", all).map { it.id })
    }

    @Test
    fun formatFolderPathHandlesAllLevels() {
        val all = listOf(
            FolderEntity(id = "games", name = "游戏记录"),
            FolderEntity(id = "rpg", name = "RPG", parentId = "games"),
            FolderEntity(id = "broken", name = "悬空", parentId = "deleted")
        )

        assertEquals("未分类", formatFolderPath(null, all, "未分类"))
        assertEquals("游戏记录", formatFolderPath("games", all, "未分类"))
        assertEquals("游戏记录 / RPG", formatFolderPath("rpg", all, "未分类"))
        assertEquals("悬空", formatFolderPath("broken", all, "未分类"))
        assertEquals("未分类", formatFolderPath("unknown", all, "未分类"))
    }

    @Test
    fun sanitizeTwoLevelFoldersFixesInvalidChains() {
        val raw = listOf(
            FolderEntity(id = "a", name = "A"),
            FolderEntity(id = "b", name = "B", parentId = "a"),
            FolderEntity(id = "c", name = "C", parentId = "b"),
            FolderEntity(id = "self", name = "Self", parentId = "self"),
            FolderEntity(id = "blank", name = "Blank", parentId = "  ")
        )

        val fixed = sanitizeTwoLevelFolders(raw).associateBy { it.id }
        assertNull(fixed["a"]!!.parentId)
        assertEquals("a", fixed["b"]!!.parentId)
        assertNull(fixed["c"]!!.parentId)
        assertNull(fixed["self"]!!.parentId)
        assertNull(fixed["blank"]!!.parentId)
    }

    @Test
    fun subFolderAnimationModeDefaultsAndRoundTrips() {
        assertEquals(SubFolderBarAnimationMode.FOLLOW_PAGE, SubFolderBarAnimationMode.fromInt(0))
        assertEquals(SubFolderBarAnimationMode.EXPAND_UNDER_BAR, SubFolderBarAnimationMode.fromInt(1))
        assertEquals(SubFolderBarAnimationMode.FOLLOW_PAGE, SubFolderBarAnimationMode.fromInt(99))
        assertEquals(0, SubFolderBarAnimationMode.FOLLOW_PAGE.toInt())
        assertEquals(1, SubFolderBarAnimationMode.EXPAND_UNDER_BAR.toInt())
    }

    @Test
    fun folderEntityJsonRemainsBackwardCompatible() {
        val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyJson = """
            {"id":"f1","name":"Legacy","createdAt":"2026-01-01T00:00:00Z","colorValue":16,"isStarred":false,"sortOrder":0}
        """.trimIndent()
        val decodedLegacy = codec.decodeFromString<FolderEntity>(legacyJson)
        assertNull(decodedLegacy.parentId)
        assertFalse(decodedLegacy.isSubFolder)
        assertFalse(decodedLegacy.excludeFromAll)

        val subFolder = FolderEntity(id = "f2", name = "RPG", parentId = "f1", excludeFromAll = true)
        val encoded = codec.encodeToString(subFolder)
        val decodedSub = codec.decodeFromString<FolderEntity>(encoded)
        assertEquals("f1", decodedSub.parentId)
        assertTrue(decodedSub.isSubFolder)
        assertTrue(decodedSub.excludeFromAll)
    }

    @Test
    fun computeExcludedFolderIdsInheritsFromParentAndSupportsChildOverride() {
        val folders = listOf(
            FolderEntity(id = "ai", name = "AI 资料", excludeFromAll = true),
            FolderEntity(id = "ai-sub", name = "AI 摘要", parentId = "ai", excludeFromAll = false),
            FolderEntity(id = "work", name = "工作", excludeFromAll = false),
            FolderEntity(id = "work-draft", name = "AI 草稿", parentId = "work", excludeFromAll = true),
            FolderEntity(id = "work-pub", name = "正式文档", parentId = "work", excludeFromAll = false),
            FolderEntity(id = "daily", name = "日常", excludeFromAll = false)
        )

        val excluded = computeExcludedFolderIds(folders)
        assertEquals(setOf("ai", "ai-sub", "work-draft"), excluded)

        val flat = flattenFolderHierarchy(folders.map { FolderWithNoteCount(it, 1) })
            .associateBy { it.folder.id }
        assertTrue(flat["ai"]!!.isEffectivelyExcludedFromAll)
        assertTrue(flat["ai-sub"]!!.isParentExcludedFromAll)
        assertTrue(flat["ai-sub"]!!.isEffectivelyExcludedFromAll)
        assertFalse(flat["work"]!!.isEffectivelyExcludedFromAll)
        assertFalse(flat["work-draft"]!!.isParentExcludedFromAll)
        assertTrue(flat["work-draft"]!!.isEffectivelyExcludedFromAll)
        assertFalse(flat["work-pub"]!!.isEffectivelyExcludedFromAll)
    }
}
