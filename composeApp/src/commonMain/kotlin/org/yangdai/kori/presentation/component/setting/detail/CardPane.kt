package org.yangdai.kori.presentation.component.setting.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.card_size
import kori.composeapp.generated.resources.clip
import kori.composeapp.generated.resources.compact
import kori.composeapp.generated.resources.default_size
import kori.composeapp.generated.resources.ellipsis
import kori.composeapp.generated.resources.text_overflow
import kori.composeapp.generated.resources.title_only
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.component.SegmentText
import org.yangdai.kori.presentation.component.SegmentedControl
import org.yangdai.kori.presentation.component.main.card.NoteCard
import org.yangdai.kori.presentation.component.main.card.NoteItemProperties
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.settings.CardSize
import org.yangdai.kori.presentation.screen.settings.CardSize.Companion.toInt
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.util.Constants
import org.yangdai.kori.presentation.util.SampleMarkdownNote
import org.yangdai.kori.presentation.util.SampleTodoNote
import kotlin.uuid.Uuid

@Composable
fun CardPane(mainViewModel: MainViewModel) {

    val cardPaneState by mainViewModel.cardPaneState.collectAsStateWithLifecycle()
    val hapticFeedback = LocalHapticFeedback.current
    val isDark = LocalAppConfig.current.darkMode
    val listBg = if (isDark) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Box(Modifier.fillMaxSize().background(listBg)) {

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(sampleNotes, key = { it.id }) { note ->
                NoteCard(
                    modifier = Modifier.animateItem(),
                    note = note,
                    noteItemProperties = NoteItemProperties(
                        cardSize = cardPaneState.cardSize,
                        clipOverflow = cardPaneState.clipOverflow
                    )
                )
            }
        }

        Card(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth()
                .padding(horizontal = 8.dp),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceDim.copy(alpha = 0.4f)
            )
        ) {
            Column(
                Modifier.fillMaxWidth().padding(8.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        shape = MaterialTheme.shapes.medium
                    )
            ) {
                Text(
                    modifier = Modifier.padding(top = 8.dp, start = 12.dp),
                    text = stringResource(Res.string.text_overflow),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    segments = listOf(
                        stringResource(Res.string.ellipsis),
                        stringResource(Res.string.clip)
                    ),
                    selectedSegmentIndex = if (cardPaneState.clipOverflow) 1 else 0,
                    onSegmentSelected = { index ->
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        mainViewModel.putPreferenceValue(
                            Constants.Preferences.CLIP_OVERFLOW_TEXT,
                            index == 1
                        )
                    },
                    content = { SegmentText(it) }
                )
            }

            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        shape = MaterialTheme.shapes.medium
                    )
            ) {
                Text(
                    modifier = Modifier.padding(top = 8.dp, start = 12.dp),
                    text = stringResource(Res.string.card_size),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    segments = listOf(
                        stringResource(Res.string.default_size),
                        stringResource(Res.string.title_only),
                        stringResource(Res.string.compact)
                    ),
                    selectedSegmentIndex = cardPaneState.cardSize.toInt(),
                    onSegmentSelected = { index ->
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        mainViewModel.putPreferenceValue(
                            Constants.Preferences.CARD_SIZE,
                            index
                        )
                    },
                    content = { SegmentText(it) }
                )
            }
        }
    }
}

val sampleNotes = listOf(
    NoteEntity(
        id = Uuid.random().toString(),
        title = "欢迎使用澄记",
        content = "<p>所见即所得的离线富文本笔记，支持<strong>粗体</strong>、高亮、清单、表格与本地图片，告别复杂语法符号。</p><p>首页卡片会自动提取纯文本摘要，清爽直观。</p>",
        isPinned = true,
        noteType = NoteType.RICH_TEXT
    ),
    NoteEntity(
        id = Uuid.random().toString(),
        title = "Sample Note - Markdown",
        content = SampleMarkdownNote,
        isPinned = false,
        noteType = NoteType.MARKDOWN
    ),
    NoteEntity(
        id = Uuid.random().toString(),
        title = "Sample Note - Todo.txt",
        content = SampleTodoNote,
        isPinned = false,
        noteType = NoteType.TODO
    )
)
