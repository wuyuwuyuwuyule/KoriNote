package org.yangdai.kori.data.local.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import org.yangdai.kori.presentation.theme.Blue
import org.yangdai.kori.presentation.theme.Cyan
import org.yangdai.kori.presentation.theme.Green
import org.yangdai.kori.presentation.theme.Orange
import org.yangdai.kori.presentation.theme.Purple
import org.yangdai.kori.presentation.theme.Red
import org.yangdai.kori.presentation.theme.Yellow
import kotlin.time.Clock

@Immutable
@Serializable
@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["name"]), // 为 name 添加索引
        Index(value = ["created_at"]), // 为 created_at 添加索引
        Index(value = ["parent_id"], name = "idx_folders_parent_id") // 为 parent_id 添加索引
    ]
)
data class FolderEntity(
    @PrimaryKey
    val id: String = "", // 使用 UUID 字符串表示
    @ColumnInfo(name = "name")
    val name: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: String = Clock.System.now().toString(),
    @ColumnInfo(name = "color_value")
    val colorValue: Long = defaultFolderColor, // 存储颜色的 Long 值, 默认为 Color.Unspecified.packedValue
    @ColumnInfo(name = "is_starred")
    val isStarred: Boolean = false, // 是否被置顶/星标，默认为 false
    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0, // 自定义排序顺序
    @ColumnInfo(name = "parent_id")
    val parentId: String? = null, // 可选父文件夹 ID（最多支持两级目录，null 表示顶层文件夹）
    @ColumnInfo(name = "exclude_from_all", defaultValue = "0")
    val excludeFromAll: Boolean = false // 是否不在「全部」列表与小组件中显示（父文件夹开启时子文件夹自动继承）
) {
    val isSubFolder: Boolean
        get() = !parentId.isNullOrBlank()
}

val defaultFolderColor = (0x10UL).toLong() // 默认颜色值
val folderColorOptions = listOf(
    Red,
    Orange,
    Yellow,
    Green,
    Cyan,
    Blue,
    Purple
)