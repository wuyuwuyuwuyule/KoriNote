package org.yangdai.kori.presentation.component.setting.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.clear_custom_font
import kori.composeapp.generated.resources.dark
import kori.composeapp.generated.resources.dark_mode
import kori.composeapp.generated.resources.font
import kori.composeapp.generated.resources.font_custom
import kori.composeapp.generated.resources.font_family
import kori.composeapp.generated.resources.font_monospace
import kori.composeapp.generated.resources.font_preview_sample
import kori.composeapp.generated.resources.font_serif
import kori.composeapp.generated.resources.font_size
import kori.composeapp.generated.resources.font_size_description
import kori.composeapp.generated.resources.font_system
import kori.composeapp.generated.resources.import_local_font
import kori.composeapp.generated.resources.interaction
import kori.composeapp.generated.resources.light
import kori.composeapp.generated.resources.motion_speed
import kori.composeapp.generated.resources.motion_speed_desc
import kori.composeapp.generated.resources.motion_speed_fast
import kori.composeapp.generated.resources.motion_speed_normal
import kori.composeapp.generated.resources.motion_speed_slow
import kori.composeapp.generated.resources.motion_style
import kori.composeapp.generated.resources.motion_style_card_expand
import kori.composeapp.generated.resources.motion_style_card_expand_desc
import kori.composeapp.generated.resources.motion_style_classic_slide
import kori.composeapp.generated.resources.motion_style_classic_slide_desc
import kori.composeapp.generated.resources.motion_style_desc
import kori.composeapp.generated.resources.motion_style_minimal
import kori.composeapp.generated.resources.motion_style_minimal_desc
import kori.composeapp.generated.resources.motion_style_silky_depth
import kori.composeapp.generated.resources.motion_style_silky_depth_desc
import kori.composeapp.generated.resources.predictive_back
import kori.composeapp.generated.resources.predictive_back_desc
import kori.composeapp.generated.resources.scrollbar_haptic
import kori.composeapp.generated.resources.scrollbar_haptic_desc
import kori.composeapp.generated.resources.subfolder_anim_expand_under_bar
import kori.composeapp.generated.resources.subfolder_anim_expand_under_bar_desc
import kori.composeapp.generated.resources.subfolder_anim_follow_page
import kori.composeapp.generated.resources.subfolder_anim_follow_page_desc
import kori.composeapp.generated.resources.subfolder_bar_animation
import kori.composeapp.generated.resources.subfolder_bar_animation_desc
import kori.composeapp.generated.resources.system_default
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.component.setting.DetailPaneItem
import org.yangdai.kori.presentation.component.setting.SettingsHeader
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppColor.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import org.yangdai.kori.presentation.screen.settings.AppFontFamily.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.AppTheme
import org.yangdai.kori.presentation.screen.settings.AppTheme.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.StylePaneState
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode.Companion.toInt
import org.yangdai.kori.presentation.theme.DarkBlackColors
import org.yangdai.kori.presentation.theme.DarkBlueColors
import org.yangdai.kori.presentation.theme.DarkCyanColors
import org.yangdai.kori.presentation.theme.DarkGreenColors
import org.yangdai.kori.presentation.theme.DarkOrangeColors
import org.yangdai.kori.presentation.theme.DarkRedColors
import org.yangdai.kori.presentation.theme.LightBlackColors
import org.yangdai.kori.presentation.theme.LightBlueColors
import org.yangdai.kori.presentation.theme.LightCyanColors
import org.yangdai.kori.presentation.theme.LightGreenColors
import org.yangdai.kori.presentation.theme.LightOrangeColors
import org.yangdai.kori.presentation.theme.LightRedColors
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.MAX_MOTION_SPEED
import org.yangdai.kori.presentation.theme.MIN_MOTION_SPEED
import org.yangdai.kori.presentation.theme.rememberLocalFontActions
import org.yangdai.kori.presentation.util.Constants
import kotlin.math.roundToInt

@Composable
expect fun StylePane(mainViewModel: MainViewModel)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ColumnScope.CommonStylePane(
    stylePaneState: StylePaneState,
    mainViewModel: MainViewModel
) {
    val hapticFeedback = LocalHapticFeedback.current
    val localFontActions = rememberLocalFontActions(
        onFontImported = { relativePath, displayName ->
            mainViewModel.putPreferenceValue(Constants.Preferences.CUSTOM_FONT_PATH, relativePath)
            mainViewModel.putPreferenceValue(Constants.Preferences.CUSTOM_FONT_NAME, displayName)
            mainViewModel.putPreferenceValue(
                Constants.Preferences.FONT_FAMILY,
                AppFontFamily.CUSTOM.toInt()
            )
        },
        onFontCleared = {
            mainViewModel.putPreferenceValue(Constants.Preferences.CUSTOM_FONT_PATH, "")
            mainViewModel.putPreferenceValue(Constants.Preferences.CUSTOM_FONT_NAME, "")
            if (stylePaneState.fontFamily == AppFontFamily.CUSTOM) {
                mainViewModel.putPreferenceValue(
                    Constants.Preferences.FONT_FAMILY,
                    AppFontFamily.SYSTEM.toInt()
                )
            }
        }
    )

    SettingsHeader(stringResource(Res.string.font))
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val currentPercent = (stylePaneState.fontSize * 100f).roundToInt()
        ListItem(
            headlineContent = { Text(stringResource(Res.string.font_size)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.FormatSize,
                    contentDescription = null
                )
            },
            supportingContent = { Text(stringResource(Res.string.font_size_description)) },
            trailingContent = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$currentPercent%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )

        val sliderState =
            rememberSliderState(
                value = stylePaneState.fontSize.coerceIn(0.85f, 1.50f),
                valueRange = 0.85f..1.50f,
                steps = 12
            )
        LaunchedEffect(stylePaneState.fontSize) {
            val target = stylePaneState.fontSize.coerceIn(0.85f, 1.50f)
            if (!sliderState.isDragging && sliderState.value != target) {
                sliderState.value = target
            }
        }
        sliderState.onValueChange = { rawValue ->
            val snapped = ((rawValue * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.50f)
            if (snapped != sliderState.value) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                sliderState.value = snapped
                mainViewModel.putPreferenceValue(Constants.Preferences.FONT_SIZE, snapped)
            }
        }
        val interactionSource = remember { MutableInteractionSource() }
        Slider(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            state = sliderState,
            interactionSource = interactionSource,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interactionSource,
                    sliderState = sliderState
                )
            },
            track = { SliderDefaults.CenteredTrack(sliderState = sliderState) }
        )

        // Live preview card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Text(
                text = stringResource(Res.string.font_preview_sample),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )

        ListItem(
            headlineContent = { Text(stringResource(Res.string.font_family)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.FontDownload,
                    contentDescription = null
                )
            }
        )

        val builtInFonts = listOf(
            AppFontFamily.SYSTEM to stringResource(Res.string.font_system),
            AppFontFamily.SERIF to stringResource(Res.string.font_serif),
            AppFontFamily.MONOSPACE to stringResource(Res.string.font_monospace)
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            builtInFonts.forEach { (family, label) ->
                FilterChip(
                    selected = stylePaneState.fontFamily == family,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        mainViewModel.putPreferenceValue(
                            Constants.Preferences.FONT_FAMILY,
                            family.toInt()
                        )
                    },
                    label = { Text(label) }
                )
            }
            if (stylePaneState.customFontPath.isNotBlank()) {
                val customLabel = stylePaneState.customFontName
                    .substringBeforeLast('.')
                    .ifBlank { stringResource(Res.string.font_custom) }
                FilterChip(
                    selected = stylePaneState.fontFamily == AppFontFamily.CUSTOM,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        mainViewModel.putPreferenceValue(
                            Constants.Preferences.FONT_FAMILY,
                            AppFontFamily.CUSTOM.toInt()
                        )
                    },
                    label = {
                        Text(
                            text = customLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(Res.string.clear_custom_font),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    localFontActions.clearFont(stylePaneState.customFontPath)
                                }
                        )
                    }
                )
            }
        }

        if (localFontActions.supported) {
            OutlinedButton(
                onClick = { localFontActions.pickFont() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.import_local_font))
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }

    val modeOptions = listOf(
        stringResource(Res.string.system_default),
        stringResource(Res.string.light),
        stringResource(Res.string.dark)
    )
    var showAmoledControl by rememberSaveable { mutableStateOf(false) }
    SettingsHeader(stringResource(Res.string.dark_mode))
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .selectableGroup()
    ) {
        modeOptions.forEachIndexed { index, text ->
            ListItem(
                modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).selectable(
                    selected = (index == stylePaneState.theme.toInt()),
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        if (stylePaneState.theme.toInt() != index) {
                            when (index) {
                                0 -> {
                                    mainViewModel.putPreferenceValue(
                                        Constants.Preferences.APP_THEME,
                                        AppTheme.SYSTEM.toInt()
                                    )
                                }

                                1 -> {
                                    mainViewModel.putPreferenceValue(
                                        Constants.Preferences.APP_THEME,
                                        AppTheme.LIGHT.toInt()
                                    )
                                }

                                2 -> {
                                    mainViewModel.putPreferenceValue(
                                        Constants.Preferences.APP_THEME,
                                        AppTheme.DARK.toInt()
                                    )
                                }
                            }
                        }
                    },
                    role = Role.RadioButton
                ),
                headlineContent = { Text(text) },
                leadingContent = {
                    Icon(
                        imageVector = when (index) {
                            AppTheme.LIGHT.toInt() -> Icons.Default.LightMode
                            AppTheme.DARK.toInt() -> Icons.Default.DarkMode
                            else -> Icons.Default.BrightnessAuto
                        },
                        contentDescription = null
                    )
                },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (index == modeOptions.size - 1) {
                            val iconRotationAngle by animateFloatAsState(
                                targetValue = if (showAmoledControl) 90f else 0f,
                                label = "rotationAnimation"
                            )
                            IconButton(onClick = { showAmoledControl = !showAmoledControl }) {
                                Icon(
                                    modifier = Modifier.rotate(iconRotationAngle),
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null
                                )
                            }
                            VerticalDivider(
                                Modifier.height(40.dp).padding(start = 2.dp, end = 16.dp)
                            )
                        }
                        RadioButton(
                            selected = (index == stylePaneState.theme.toInt()),
                            onClick = null
                        )
                    }
                }
            )

            if (index < modeOptions.size - 1) {
                Spacer(Modifier.height(4.dp))
            }
        }
    }
    AnimatedVisibility(showAmoledControl) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                modifier = Modifier.padding(start = 20.dp),
                checked = stylePaneState.isAppInAmoledMode,
                onCheckedChange = {
                    if (it)
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    else
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    mainViewModel.putPreferenceValue(
                        Constants.Preferences.IS_APP_IN_AMOLED_MODE,
                        it
                    )
                }
            )
            Text(
                text = "AMOLED",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }

    SettingsHeader(stringResource(Res.string.interaction))
    DetailPaneItem(
        modifier = Modifier.padding(horizontal = 16.dp),
        title = stringResource(Res.string.scrollbar_haptic),
        description = stringResource(Res.string.scrollbar_haptic_desc),
        icon = Icons.Outlined.Vibration,
        trailingContent = {
            Switch(
                checked = stylePaneState.scrollbarHapticEnabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    } else {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    }
                    mainViewModel.putPreferenceValue(
                        Constants.Preferences.SCROLLBAR_HAPTIC_ENABLED,
                        checked
                    )
                }
            )
        }
    )

    Spacer(Modifier.height(10.dp))

    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .selectableGroup()
    ) {
        ListItem(
            headlineContent = { Text(stringResource(Res.string.motion_style)) },
            supportingContent = { Text(stringResource(Res.string.motion_style_desc)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.Animation,
                    contentDescription = null
                )
            }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
        val motionStyleOptions = listOf(
            Triple(
                AppMotionStyle.MINIMAL_ORIGINAL,
                stringResource(Res.string.motion_style_minimal),
                stringResource(Res.string.motion_style_minimal_desc)
            ),
            Triple(
                AppMotionStyle.SILKY_DEPTH,
                stringResource(Res.string.motion_style_silky_depth),
                stringResource(Res.string.motion_style_silky_depth_desc)
            ),
            Triple(
                AppMotionStyle.CARD_EXPAND,
                stringResource(Res.string.motion_style_card_expand),
                stringResource(Res.string.motion_style_card_expand_desc)
            ),
            Triple(
                AppMotionStyle.CLASSIC_SLIDE,
                stringResource(Res.string.motion_style_classic_slide),
                stringResource(Res.string.motion_style_classic_slide_desc)
            )
        )
        motionStyleOptions.forEachIndexed { index, (style, title, desc) ->
            val selected = stylePaneState.motionStyle == style
            ListItem(
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        if (!selected) {
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.APP_MOTION_STYLE,
                                style.toInt()
                            )
                        }
                    }
                ),
                headlineContent = {
                    Text(
                        text = title,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                },
                supportingContent = { Text(desc) },
                trailingContent = {
                    RadioButton(
                        selected = selected,
                        onClick = null
                    )
                }
            )
            if (index < motionStyleOptions.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )

        val currentSpeed = stylePaneState.motionSpeed.coerceIn(MIN_MOTION_SPEED, MAX_MOTION_SPEED)
        val speedHundredths = (currentSpeed * 100f).roundToInt()
        val speedLabel = if (speedHundredths % 10 == 0) {
            "${speedHundredths / 100}.${(speedHundredths % 100) / 10}x"
        } else {
            "${speedHundredths / 100}.${(speedHundredths % 100).toString().padStart(2, '0')}x"
        }
        ListItem(
            headlineContent = { Text(stringResource(Res.string.motion_speed)) },
            supportingContent = { Text(stringResource(Res.string.motion_speed_desc)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null
                )
            },
            trailingContent = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )

        val speedSliderState = rememberSliderState(
            value = currentSpeed,
            valueRange = MIN_MOTION_SPEED..MAX_MOTION_SPEED,
            steps = 19
        )
        LaunchedEffect(currentSpeed) {
            if (!speedSliderState.isDragging && speedSliderState.value != currentSpeed) {
                speedSliderState.value = currentSpeed
            }
        }
        speedSliderState.onValueChange = { rawValue ->
            val snapped = ((rawValue * 20f).roundToInt() / 20f).coerceIn(MIN_MOTION_SPEED, MAX_MOTION_SPEED)
            if (snapped != speedSliderState.value) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                speedSliderState.value = snapped
                mainViewModel.putPreferenceValue(Constants.Preferences.APP_MOTION_SPEED, snapped)
            }
        }
        val speedInteractionSource = remember { MutableInteractionSource() }
        Slider(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            state = speedSliderState,
            interactionSource = speedInteractionSource,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = speedInteractionSource,
                    sliderState = speedSliderState
                )
            },
            track = { SliderDefaults.CenteredTrack(sliderState = speedSliderState) }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(Res.string.motion_speed_slow),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(Res.string.motion_speed_normal),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(Res.string.motion_speed_fast),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    DetailPaneItem(
        modifier = Modifier.padding(horizontal = 16.dp),
        title = stringResource(Res.string.predictive_back),
        description = stringResource(Res.string.predictive_back_desc),
        icon = Icons.Outlined.Gesture,
        trailingContent = {
            Switch(
                checked = stylePaneState.predictiveBackEnabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    } else {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    }
                    mainViewModel.putPreferenceValue(
                        Constants.Preferences.PREDICTIVE_BACK_ENABLED,
                        checked
                    )
                }
            )
        }
    )

    Spacer(Modifier.height(10.dp))

    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .selectableGroup()
    ) {
        ListItem(
            headlineContent = { Text(stringResource(Res.string.subfolder_bar_animation)) },
            supportingContent = { Text(stringResource(Res.string.subfolder_bar_animation_desc)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.Animation,
                    contentDescription = null
                )
            }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
        val subFolderAnimOptions = listOf(
            Triple(
                SubFolderBarAnimationMode.FOLLOW_PAGE,
                stringResource(Res.string.subfolder_anim_follow_page),
                stringResource(Res.string.subfolder_anim_follow_page_desc)
            ),
            Triple(
                SubFolderBarAnimationMode.EXPAND_UNDER_BAR,
                stringResource(Res.string.subfolder_anim_expand_under_bar),
                stringResource(Res.string.subfolder_anim_expand_under_bar_desc)
            )
        )
        subFolderAnimOptions.forEachIndexed { index, (mode, title, desc) ->
            val selected = stylePaneState.subFolderBarAnimationMode == mode
            ListItem(
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        if (!selected) {
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.SUB_FOLDER_BAR_ANIMATION_MODE,
                                mode.toInt()
                            )
                        }
                    }
                ),
                headlineContent = {
                    Text(
                        text = title,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                },
                supportingContent = { Text(desc) },
                trailingContent = {
                    RadioButton(
                        selected = selected,
                        onClick = null
                    )
                }
            )
            if (index < subFolderAnimOptions.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))
}

@Composable
fun StyledPaletteImage() = Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.Center
) {
    Box(
        modifier = Modifier
            .sizeIn(maxWidth = 480.dp)
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        PaletteImage()
    }
}

private val darkColorOptions = listOf(
    Pair(AppColor.PURPLE, darkColorScheme()),
    Pair(AppColor.BLUE, DarkBlueColors),
    Pair(AppColor.GREEN, DarkGreenColors),
    Pair(AppColor.ORANGE, DarkOrangeColors),
    Pair(AppColor.RED, DarkRedColors),
    Pair(AppColor.CYAN, DarkCyanColors),
    Pair(AppColor.BLACK, DarkBlackColors),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val lightColorOptions = listOf(
    Pair(AppColor.PURPLE, expressiveLightColorScheme()),
    Pair(AppColor.BLUE, LightBlueColors),
    Pair(AppColor.GREEN, LightGreenColors),
    Pair(AppColor.ORANGE, LightOrangeColors),
    Pair(AppColor.RED, LightRedColors),
    Pair(AppColor.CYAN, LightCyanColors),
    Pair(AppColor.BLACK, LightBlackColors),
)

@Composable
fun ColorPlatteRow(
    stylePaneState: StylePaneState,
    mainViewModel: MainViewModel
) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    val hapticFeedback = LocalHapticFeedback.current
    Spacer(modifier = Modifier.width(8.dp))
    val appConfig = LocalAppConfig.current
    val colorOptions =
        remember(appConfig.darkMode) { if (appConfig.darkMode) darkColorOptions else lightColorOptions }
    colorOptions.forEach { colorSchemePair ->
        SelectableColorPlatte(
            selected = stylePaneState.color == colorSchemePair.first,
            colorScheme = colorSchemePair.second
        ) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
            mainViewModel.putPreferenceValue(
                Constants.Preferences.APP_COLOR,
                colorSchemePair.first.toInt()
            )
        }
    }
    Spacer(modifier = Modifier.width(16.dp))
}

@Composable
private fun SelectableColorPlatte(
    modifier: Modifier = Modifier,
    selected: Boolean,
    colorScheme: ColorScheme,
    onClick: () -> Unit
) = Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.large
) {
    Surface(
        modifier = Modifier
            .clickable { onClick() }
            .padding(12.dp)
            .size(48.dp),
        shape = CircleShape,
        color = colorScheme.primary,
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .offset((-24).dp, 24.dp),
                color = colorScheme.tertiary,
            ) {}
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .offset(24.dp, 24.dp),
                color = colorScheme.secondaryContainer,
            ) {}
            AnimatedVisibility(
                visible = selected,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(colorScheme.tertiaryContainer),
                enter = fadeIn() + expandIn(expandFrom = Alignment.Center),
                exit = shrinkOut(shrinkTowards = Alignment.Center) + fadeOut()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(16.dp),
                    tint = MaterialTheme.colorScheme.surface
                )
            }
        }
    }
}