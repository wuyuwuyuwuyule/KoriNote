package org.yangdai.kori.presentation.component.setting.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kolor.BrightnessSlider
import kolor.ColorEnvelope
import kolor.HsvColorPicker
import kolor.rememberColorPickerController
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.accent_follow_primary
import kori.composeapp.generated.resources.accent_follow_tertiary
import kori.composeapp.generated.resources.all_pill
import kori.composeapp.generated.resources.amoled_pure_black
import kori.composeapp.generated.resources.amoled_pure_black_desc
import kori.composeapp.generated.resources.color_amber
import kori.composeapp.generated.resources.color_blue
import kori.composeapp.generated.resources.color_brown
import kori.composeapp.generated.resources.color_custom
import kori.composeapp.generated.resources.color_cyan
import kori.composeapp.generated.resources.color_green
import kori.composeapp.generated.resources.color_grey
import kori.composeapp.generated.resources.color_indigo
import kori.composeapp.generated.resources.color_orange
import kori.composeapp.generated.resources.color_pink
import kori.composeapp.generated.resources.color_purple
import kori.composeapp.generated.resources.color_red
import kori.composeapp.generated.resources.custom_seed_color_hint
import kori.composeapp.generated.resources.custom_seed_color_title
import kori.composeapp.generated.resources.dark
import kori.composeapp.generated.resources.dynamic_color
import kori.composeapp.generated.resources.dynamic_color_desc
import kori.composeapp.generated.resources.light
import kori.composeapp.generated.resources.markdown
import kori.composeapp.generated.resources.palette_preview_note1_body
import kori.composeapp.generated.resources.palette_preview_note1_title
import kori.composeapp.generated.resources.palette_preview_note2_body
import kori.composeapp.generated.resources.palette_preview_note2_title
import kori.composeapp.generated.resources.palette_preview_pinned
import kori.composeapp.generated.resources.palette_preview_sub_meeting
import kori.composeapp.generated.resources.palette_preview_tab_all
import kori.composeapp.generated.resources.palette_preview_tab_ideas
import kori.composeapp.generated.resources.palette_preview_tab_work
import kori.composeapp.generated.resources.palette_preview_time
import kori.composeapp.generated.resources.palette_preview_title
import kori.composeapp.generated.resources.palette_preview_yesterday
import kori.composeapp.generated.resources.palette_style
import kori.composeapp.generated.resources.pin_color_fixed_gold
import kori.composeapp.generated.resources.pin_color_title
import kori.composeapp.generated.resources.search
import kori.composeapp.generated.resources.subfolder_pill_color_fixed
import kori.composeapp.generated.resources.subfolder_pill_color_title
import kori.composeapp.generated.resources.subfolder_pill_fixed_color_hint
import kori.composeapp.generated.resources.subfolder_pill_fixed_color_title
import kori.composeapp.generated.resources.system_default
import kori.composeapp.generated.resources.theme_mode
import kori.composeapp.generated.resources.theme_mode_current
import kori.composeapp.generated.resources.uncategorized
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppColor.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.AppTheme
import org.yangdai.kori.presentation.screen.settings.AppTheme.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.PIN_FIXED_GOLD_ARGB
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.PinColorMode.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode.Companion.toInt
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.generateColorScheme
import org.yangdai.kori.presentation.theme.rememberDynamicSeedArgb
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.yangdai.kori.presentation.theme.rememberSubFolderPillPalette
import org.yangdai.kori.presentation.theme.resolveSeedArgb
import org.yangdai.kori.presentation.theme.resolveSubFolderPillPalette
import org.yangdai.kori.presentation.util.Constants
import org.yangdai.kori.presentation.util.toHexColor

@Composable
fun appColorDisplayName(color: AppColor): String = when (color) {
    AppColor.DYNAMIC -> stringResource(Res.string.dynamic_color)
    AppColor.CUSTOM -> stringResource(Res.string.color_custom)
    AppColor.AMBER -> stringResource(Res.string.color_amber)
    AppColor.RED -> stringResource(Res.string.color_red)
    AppColor.PINK -> stringResource(Res.string.color_pink)
    AppColor.ORANGE -> stringResource(Res.string.color_orange)
    AppColor.GREEN -> stringResource(Res.string.color_green)
    AppColor.CYAN -> stringResource(Res.string.color_cyan)
    AppColor.BLUE -> stringResource(Res.string.color_blue)
    AppColor.INDIGO -> stringResource(Res.string.color_indigo)
    AppColor.PURPLE -> stringResource(Res.string.color_purple)
    AppColor.BROWN -> stringResource(Res.string.color_brown)
    AppColor.BLACK -> stringResource(Res.string.color_grey)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePalettePane(mainViewModel: MainViewModel) {
    val stylePaneState by mainViewModel.stylePaneState.collectAsStateWithLifecycle()
    val appConfig = LocalAppConfig.current
    val hapticFeedback = LocalHapticFeedback.current
    val dynamicSeedArgb = rememberDynamicSeedArgb()
    val supportsDynamicColor = dynamicSeedArgb != null

    var showThemeModeMenu by rememberSaveable { mutableStateOf(false) }
    var showPaletteStyleMenu by rememberSaveable { mutableStateOf(false) }
    var showCustomColorSheet by rememberSaveable { mutableStateOf(false) }
    var showSubFolderFixedColorSheet by rememberSaveable { mutableStateOf(false) }

    val currentThemeLabel = when (stylePaneState.theme) {
        AppTheme.SYSTEM -> stringResource(Res.string.system_default)
        AppTheme.LIGHT -> stringResource(Res.string.light)
        AppTheme.DARK -> stringResource(Res.string.dark)
    }

    val presetSchemes = remember(
        stylePaneState.paletteStyle,
        appConfig.darkMode,
        stylePaneState.customSeedColor
    ) {
        AppColor.gridPresets.map { preset ->
            val seed = resolveSeedArgb(
                color = preset,
                customSeedColor = stylePaneState.customSeedColor
            )
            preset to generateColorScheme(
                seedArgb = seed,
                style = stylePaneState.paletteStyle,
                isDark = appConfig.darkMode
            )
        }
    }

    val dynamicPreviewScheme = remember(
        dynamicSeedArgb,
        stylePaneState.paletteStyle,
        appConfig.darkMode
    ) {
        dynamicSeedArgb?.let { seed ->
            generateColorScheme(
                seedArgb = seed,
                style = stylePaneState.paletteStyle,
                isDark = appConfig.darkMode
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Control card: Theme mode + AMOLED + Palette style + Dynamic color
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // 1. Theme mode selector
            Box(modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    modifier = Modifier.clickable { showThemeModeMenu = true },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            imageVector = when (stylePaneState.theme) {
                                AppTheme.LIGHT -> Icons.Default.LightMode
                                AppTheme.DARK -> Icons.Default.DarkMode
                                AppTheme.SYSTEM -> Icons.Default.BrightnessAuto
                            },
                            contentDescription = null
                        )
                    },
                    headlineContent = { Text(stringResource(Res.string.theme_mode)) },
                    supportingContent = {
                        Text(stringResource(Res.string.theme_mode_current, currentThemeLabel))
                    }
                )

                DropdownMenu(
                    expanded = showThemeModeMenu,
                    onDismissRequest = { showThemeModeMenu = false },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    val options = listOf(
                        AppTheme.SYSTEM to stringResource(Res.string.system_default),
                        AppTheme.LIGHT to stringResource(Res.string.light),
                        AppTheme.DARK to stringResource(Res.string.dark)
                    )
                    options.forEach { (themeOption, label) ->
                        val selected = stylePaneState.theme == themeOption
                        DropdownMenuItem(
                            modifier = if (selected) {
                                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            } else {
                                Modifier
                            },
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                showThemeModeMenu = false
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                mainViewModel.putPreferenceValue(
                                    Constants.Preferences.APP_THEME,
                                    themeOption.toInt()
                                )
                            }
                        )
                    }
                }
            }

            // AMOLED toggle (shown when dark mode is active)
            AnimatedVisibility(visible = appConfig.darkMode) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Outlined.Contrast,
                                contentDescription = null
                            )
                        },
                        headlineContent = { Text(stringResource(Res.string.amoled_pure_black)) },
                        supportingContent = { Text(stringResource(Res.string.amoled_pure_black_desc)) },
                        trailingContent = {
                            Switch(
                                checked = stylePaneState.isAppInAmoledMode,
                                onCheckedChange = { checked ->
                                    hapticFeedback.performHapticFeedback(
                                        if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                    )
                                    mainViewModel.putPreferenceValue(
                                        Constants.Preferences.IS_APP_IN_AMOLED_MODE,
                                        checked
                                    )
                                }
                            )
                        }
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            // 2. Palette style dropdown (all 20 styles)
            Box(modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    modifier = Modifier.clickable { showPaletteStyleMenu = true },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null
                        )
                    },
                    headlineContent = { Text(stringResource(Res.string.palette_style)) },
                    supportingContent = {
                        Text(
                            text = stylePaneState.paletteStyle.displayName,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )

                DropdownMenu(
                    expanded = showPaletteStyleMenu,
                    onDismissRequest = { showPaletteStyleMenu = false },
                    modifier = Modifier
                        .width(236.dp)
                        .heightIn(max = 420.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    AppPaletteStyle.entries.forEach { style ->
                        val selected = stylePaneState.paletteStyle == style
                        DropdownMenuItem(
                            modifier = if (selected) {
                                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            } else {
                                Modifier
                            },
                            text = {
                                Text(
                                    text = style.displayName,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                showPaletteStyleMenu = false
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                mainViewModel.putPreferenceValue(
                                    Constants.Preferences.APP_PALETTE_STYLE,
                                    style.toInt()
                                )
                            }
                        )
                    }
                }
            }

            // 3. Dynamic color row (Android 12+, supports stacking palette styles)
            if (supportsDynamicColor) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                val isDynamicSelected = stylePaneState.color == AppColor.DYNAMIC
                ListItem(
                    modifier = Modifier.clickable {
                        val nextChecked = !isDynamicSelected
                        hapticFeedback.performHapticFeedback(
                            if (nextChecked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                        )
                        mainViewModel.putPreferenceValue(
                            Constants.Preferences.APP_COLOR,
                            if (nextChecked) AppColor.DYNAMIC.toInt() else AppColor.AMBER.toInt()
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Checkbox(
                            checked = isDynamicSelected,
                            onCheckedChange = null
                        )
                    },
                    headlineContent = { Text(stringResource(Res.string.dynamic_color)) },
                    supportingContent = { Text(stringResource(Res.string.dynamic_color_desc)) },
                    trailingContent = dynamicPreviewScheme?.let { previewScheme ->
                        {
                            TriColorSwatchCircle(
                                colorScheme = previewScheme,
                                size = 30.dp,
                                selected = false
                            )
                        }
                    }
                )
            }
        }

        // 4. Compact 12-swatch 4x3 palette grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            presetSchemes.chunked(4).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (preset, scheme) ->
                        val effectiveSelectedColor =
                            if (stylePaneState.color == AppColor.DYNAMIC && !supportsDynamicColor) {
                                AppColor.PURPLE
                            } else {
                                stylePaneState.color
                            }
                        val isSelected = effectiveSelectedColor == preset
                        PaletteSwatchTile(
                            modifier = Modifier.weight(1f),
                            label = appColorDisplayName(preset),
                            colorScheme = scheme,
                            selected = isSelected,
                            isCustom = preset == AppColor.CUSTOM,
                            onClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                if (preset == AppColor.CUSTOM) {
                                    showCustomColorSheet = true
                                } else {
                                    mainViewModel.putPreferenceValue(
                                        Constants.Preferences.APP_COLOR,
                                        preset.toInt()
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        // 5. Element accents: Pin color & Subfolder pill color
        ElementAccentOptionsCard(
            pinColorMode = stylePaneState.pinColorMode,
            subFolderPillColorMode = stylePaneState.subFolderPillColorMode,
            subFolderPillFixedColor = stylePaneState.subFolderPillFixedColor,
            onSelectPinColorMode = { mode ->
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                mainViewModel.putPreferenceValue(Constants.Preferences.PIN_COLOR_MODE, mode.toInt())
            },
            onSelectSubFolderPillColorMode = { mode ->
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                mainViewModel.putPreferenceValue(
                    Constants.Preferences.SUB_FOLDER_PILL_COLOR_MODE,
                    mode.toInt()
                )
            },
            onSelectSubFolderFixedColor = { argb ->
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                mainViewModel.putPreferenceValue(
                    Constants.Preferences.SUB_FOLDER_PILL_FIXED_COLOR,
                    argb or (0xFF shl 24)
                )
            },
            onOpenCustomSubFolderColorPicker = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                showSubFolderFixedColorSheet = true
            }
        )

        // 6. Live miniature KoriNote home preview card (1:1 faithful mobile layout)
        KoriMiniHomePreviewCard()

        Spacer(Modifier.height(16.dp))
    }

    if (showCustomColorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        CustomSeedColorBottomSheet(
            initialColor = Color(stylePaneState.customSeedColor or (0xFF shl 24)),
            paletteStyle = stylePaneState.paletteStyle,
            isDark = appConfig.darkMode,
            sheetState = sheetState,
            onDismissRequest = { showCustomColorSheet = false },
            onConfirm = { pickedArgb ->
                val opaque = pickedArgb or (0xFF shl 24)
                mainViewModel.putPreferenceValue(Constants.Preferences.CUSTOM_SEED_COLOR, opaque)
                mainViewModel.putPreferenceValue(Constants.Preferences.APP_COLOR, AppColor.CUSTOM.toInt())
                showCustomColorSheet = false
            }
        )
    }

    if (showSubFolderFixedColorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        SubFolderFixedColorBottomSheet(
            initialColor = Color(stylePaneState.subFolderPillFixedColor or (0xFF shl 24)),
            isDark = appConfig.darkMode,
            sheetState = sheetState,
            onDismissRequest = { showSubFolderFixedColorSheet = false },
            onConfirm = { pickedArgb ->
                val opaque = pickedArgb or (0xFF shl 24)
                mainViewModel.putPreferenceValue(
                    Constants.Preferences.SUB_FOLDER_PILL_FIXED_COLOR,
                    opaque
                )
                mainViewModel.putPreferenceValue(
                    Constants.Preferences.SUB_FOLDER_PILL_COLOR_MODE,
                    SubFolderPillColorMode.FIXED.toInt()
                )
                showSubFolderFixedColorSheet = false
            }
        )
    }
}

@Composable
private fun PaletteSwatchTile(
    modifier: Modifier = Modifier,
    label: String,
    colorScheme: ColorScheme,
    selected: Boolean,
    isCustom: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorScheme.surfaceContainerLow)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 2.dp,
                            color = colorScheme.primary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    } else {
                        Modifier.border(
                            width = 0.5.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            TriColorSwatchCircle(
                colorScheme = colorScheme,
                size = 44.dp,
                selected = selected
            )
            if (isCustom && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Colorize,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Tri-color circular palette preview:
 * - Top half: primary
 * - Bottom-left quarter: tertiary
 * - Bottom-right quarter: primaryContainer
 */
@Composable
fun TriColorSwatchCircle(
    colorScheme: ColorScheme,
    size: Dp,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val halfW = w / 2f
            val halfH = h / 2f
            drawRect(
                color = colorScheme.primary,
                topLeft = Offset.Zero,
                size = Size(w, halfH)
            )
            drawRect(
                color = colorScheme.tertiary,
                topLeft = Offset(0f, halfH),
                size = Size(halfW, halfH)
            )
            drawRect(
                color = colorScheme.primaryContainer,
                topLeft = Offset(halfW, halfH),
                size = Size(halfW, halfH)
            )
        }
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn() + expandIn(expandFrom = Alignment.Center),
            exit = shrinkOut(shrinkTowards = Alignment.Center) + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(size * 0.5f)
                    .clip(CircleShape)
                    .background(colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(size * 0.3f)
                )
            }
        }
    }
}

private val SubFolderFixedColorPresets: List<Int> = listOf(
    0xFFF5A623.toInt(), // Default gold
    0xFFD32F2F.toInt(), // Red
    0xFFD81B60.toInt(), // Pink
    0xFFFB8C00.toInt(), // Orange
    0xFF2E7D32.toInt(), // Green
    0xFF00897B.toInt(), // Cyan / Teal
    0xFF1976D2.toInt(), // Blue
    0xFF3949AB.toInt(), // Indigo
    0xFF7B1FA2.toInt(), // Purple
    0xFF616161.toInt()  // Neutral grey
)

@Composable
private fun ElementAccentOptionsCard(
    pinColorMode: PinColorMode,
    subFolderPillColorMode: SubFolderPillColorMode,
    subFolderPillFixedColor: Int,
    onSelectPinColorMode: (PinColorMode) -> Unit,
    onSelectSubFolderPillColorMode: (SubFolderPillColorMode) -> Unit,
    onSelectSubFolderFixedColor: (Int) -> Unit,
    onOpenCustomSubFolderColorPicker: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val activePinColor = rememberPinAccentColor()
    val activeSubPillPalette = rememberSubFolderPillPalette()
    val resolvedFixedArgb = subFolderPillFixedColor or (0xFF shl 24)
    val resolvedFixedColor = Color(resolvedFixedArgb)
    val isCustomFixedColor = resolvedFixedArgb !in SubFolderFixedColorPresets

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(scheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Pinned indicator color (Fixed gold is locked to #F5A623)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = activePinColor,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(42f)
                    )
                    Text(
                        text = stringResource(Res.string.pin_color_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = activePinColor,
                        modifier = Modifier
                            .size(12.dp)
                            .rotate(42f)
                    )
                    Text(
                        text = stringResource(Res.string.palette_preview_pinned),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = activePinColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.pin_color_fixed_gold),
                    dotColor = Color(PIN_FIXED_GOLD_ARGB),
                    selected = pinColorMode == PinColorMode.FIXED_GOLD,
                    onClick = { onSelectPinColorMode(PinColorMode.FIXED_GOLD) }
                )
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.accent_follow_primary),
                    dotColor = scheme.primary,
                    selected = pinColorMode == PinColorMode.PRIMARY,
                    onClick = { onSelectPinColorMode(PinColorMode.PRIMARY) }
                )
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.accent_follow_tertiary),
                    dotColor = scheme.tertiary,
                    selected = pinColorMode == PinColorMode.TERTIARY,
                    onClick = { onSelectPinColorMode(PinColorMode.TERTIARY) }
                )
            }
        }

        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))

        // 2. Subfolder secondary pill color (Fixed mode lets user choose any fixed color)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.subfolder_pill_color_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = activeSubPillPalette.selectedContainer,
                    border = BorderStroke(1.dp, activeSubPillPalette.selectedBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.palette_preview_tab_all),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = activeSubPillPalette.selectedText
                        )
                        Text(
                            text = "12",
                            style = MaterialTheme.typography.labelSmall,
                            color = activeSubPillPalette.selectedText.copy(alpha = 0.72f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.subfolder_pill_color_fixed),
                    dotColor = resolvedFixedColor,
                    selected = subFolderPillColorMode == SubFolderPillColorMode.FIXED,
                    onClick = { onSelectSubFolderPillColorMode(SubFolderPillColorMode.FIXED) }
                )
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.accent_follow_primary),
                    dotColor = scheme.primary,
                    selected = subFolderPillColorMode == SubFolderPillColorMode.PRIMARY,
                    onClick = { onSelectSubFolderPillColorMode(SubFolderPillColorMode.PRIMARY) }
                )
                AccentModeOptionChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.accent_follow_tertiary),
                    dotColor = scheme.tertiary,
                    selected = subFolderPillColorMode == SubFolderPillColorMode.TERTIARY,
                    onClick = { onSelectSubFolderPillColorMode(SubFolderPillColorMode.TERTIARY) }
                )
            }

            AnimatedVisibility(visible = subFolderPillColorMode == SubFolderPillColorMode.FIXED) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "custom_subfolder_fixed_color") {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCustomFixedColor) resolvedFixedColor else scheme.surfaceContainerHigh
                                )
                                .border(
                                    width = if (isCustomFixedColor) 2.dp else 1.dp,
                                    color = if (isCustomFixedColor) scheme.primary else scheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable(onClick = onOpenCustomSubFolderColorPicker),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Colorize,
                                contentDescription = stringResource(Res.string.color_custom),
                                tint = if (isCustomFixedColor) {
                                    scheme.surface
                                } else {
                                    scheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    items(SubFolderFixedColorPresets, key = { it }) { presetArgb ->
                        val isSelected = resolvedFixedArgb == presetArgb
                        val presetColor = Color(presetArgb)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(presetColor)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.dp, scheme.onSurface, CircleShape)
                                    } else {
                                        Modifier.border(
                                            0.5.dp,
                                            scheme.outlineVariant.copy(alpha = 0.6f),
                                            CircleShape
                                        )
                                    }
                                )
                                .clickable { onSelectSubFolderFixedColor(presetArgb) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(scheme.surface.copy(alpha = 0.9f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = presetColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentModeOptionChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = if (selected) {
        scheme.primaryContainer
    } else {
        scheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        scheme.onPrimaryContainer
    } else {
        scheme.onSurfaceVariant
    }
    val border = if (selected) {
        BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f))
    } else {
        BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(0.5.dp, scheme.outline.copy(alpha = 0.3f), CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 1:1 miniature reproduction of KoriNote's real mobile home screen:
 * - Outer Scaffold top bar background: surfaceContainer
 * - Real TopSearchBar capsule (surfaceBright) with Menu + Search + DateRange & Sort inside
 * - Lower rounded content canvas: surfaceContainerLow (light) / surface (dark)
 * - Real FolderFilterBar (folder manage button + All + selected pinned parent folder + Uncategorized)
 * - Real SubFolderFilterBar (selected sub-pill reflecting live SubFolderPillPalette + unselected pills)
 * - Single-column NoteCards (surfaceContainerLowest light / surfaceContainerLow dark) with real pin meta row
 * - Circular SmartCreateFab (primary / onPrimary)
 */
@Composable
private fun KoriMiniHomePreviewCard() {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalAppConfig.current.darkMode
    val pinColor = rememberPinAccentColor()
    val subPillPalette = rememberSubFolderPillPalette()

    val canvasColor = if (isDark) scheme.surface else scheme.surfaceContainerLow
    val unselectedPillBg = if (isDark) scheme.surfaceContainerLow else scheme.surfaceContainerLowest
    val cardBg = if (isDark) scheme.surfaceContainerLow else scheme.surfaceContainerLowest
    val cardBorder = if (isDark) BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.25f)) else null
    val metaColor = scheme.onSurfaceVariant.copy(alpha = 0.72f)
    val dotColor = scheme.onSurfaceVariant.copy(alpha = 0.48f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.palette_preview_title),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Real TopSearchBar on surfaceContainer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        shape = CircleShape,
                        color = scheme.surfaceBright
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(Res.string.search),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Outlined.DateRange,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.SortByAlpha,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // 2. Lower rounded content canvas (matches MainScreenContent canvasShape + canvasColor)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(canvasColor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row A: Real FolderFilterBar (Manage button + All + Selected pinned folder + Uncategorized)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = unselectedPillBg,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Folder,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = unselectedPillBg,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(Res.string.all_pill),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.primaryContainer,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = pinColor,
                                        modifier = Modifier
                                            .size(10.dp)
                                            .rotate(42f)
                                    )
                                    Text(
                                        text = stringResource(Res.string.palette_preview_tab_work),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = unselectedPillBg,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(Res.string.uncategorized),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Row B: Real SubFolderFilterBar (live SubFolderPillPalette)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = subPillPalette.selectedContainer,
                                border = BorderStroke(1.dp, subPillPalette.selectedBorder),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.palette_preview_tab_all),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = subPillPalette.selectedText
                                    )
                                    Text(
                                        text = "12",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = subPillPalette.selectedText.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = unselectedPillBg,
                                border = BorderStroke(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.palette_preview_sub_meeting),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "5",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = unselectedPillBg,
                                border = BorderStroke(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.palette_preview_tab_ideas),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "7",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }

                        // Row C: Single-column NoteCards (matches real NoteItem.kt layout)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = cardBorder
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.palette_preview_note1_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(Res.string.palette_preview_note1_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.padding(top = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = pinColor,
                                        modifier = Modifier
                                            .size(11.dp)
                                            .rotate(42f)
                                    )
                                    Text(
                                        text = stringResource(Res.string.palette_preview_pinned),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = pinColor
                                    )
                                    Text(
                                        text = "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = dotColor
                                    )
                                    Text(
                                        text = stringResource(Res.string.palette_preview_time),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = metaColor
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = cardBorder
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.palette_preview_note2_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(Res.string.palette_preview_note2_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.padding(top = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.palette_preview_yesterday),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = metaColor
                                    )
                                    Text(
                                        text = "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = dotColor
                                    )
                                    Text(
                                        text = stringResource(Res.string.markdown),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = metaColor
                                    )
                                }
                            }
                        }
                    }

                    // 3. Real Circular SmartCreateFab
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 14.dp)
                            .size(40.dp),
                        shape = CircleShape,
                        color = scheme.primary,
                        contentColor = scheme.onPrimary,
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SubFolderFixedColorBottomSheet(
    initialColor: Color,
    isDark: Boolean,
    sheetState: androidx.compose.material3.SheetState,
    onDismissRequest: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var pickedColor by remember { mutableStateOf(initialColor) }
    val controller = rememberColorPickerController().apply {
        wheelColor = scheme.outlineVariant
    }
    val previewPalette = remember(pickedColor, isDark, scheme) {
        resolveSubFolderPillPalette(
            mode = SubFolderPillColorMode.FIXED,
            fixedColorArgb = pickedColor.toArgb(),
            colorScheme = scheme,
            isDark = isDark
        )
    }

    ModalBottomSheet(
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = previewPalette.selectedContainer,
                        border = BorderStroke(1.dp, previewPalette.selectedBorder)
                    ) {
                        Text(
                            text = stringResource(Res.string.palette_preview_tab_all),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = previewPalette.selectedText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Column {
                        Text(
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            text = stringResource(Res.string.subfolder_pill_fixed_color_title)
                        )
                        Text(
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary,
                            text = pickedColor.toArgb().toHexColor().uppercase()
                        )
                    }
                }
                val haptic = LocalHapticFeedback.current
                FilledIconButton(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .minimumInteractiveComponentSize()
                        .size(
                            IconButtonDefaults.extraSmallContainerSize(
                                IconButtonDefaults.IconButtonWidthOption.Uniform
                            )
                        ),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirm(pickedColor.toArgb())
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Done,
                        contentDescription = null,
                        modifier = Modifier.size(IconButtonDefaults.extraSmallIconSize)
                    )
                }
            }
        },
        onDismissRequest = onDismissRequest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(Res.string.subfolder_pill_fixed_color_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            HsvColorPicker(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(280.dp),
                controller = controller,
                onColorChanged = { envelope: ColorEnvelope ->
                    pickedColor = envelope.color.copy(alpha = 1f)
                },
                initialColor = initialColor
            )

            BrightnessSlider(
                modifier = Modifier
                    .padding(bottom = 20.dp)
                    .fillMaxWidth(0.8f)
                    .height(32.dp),
                borderRadius = 16.dp,
                borderSize = 0.dp,
                borderColor = Color.Transparent,
                wheelColor = scheme.outlineVariant,
                controller = controller,
                initialColor = initialColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomSeedColorBottomSheet(
    initialColor: Color,
    paletteStyle: AppPaletteStyle,
    isDark: Boolean,
    sheetState: androidx.compose.material3.SheetState,
    onDismissRequest: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var pickedColor by remember { mutableStateOf(initialColor) }
    val controller = rememberColorPickerController().apply {
        wheelColor = MaterialTheme.colorScheme.outlineVariant
    }
    val previewScheme = remember(pickedColor, paletteStyle, isDark) {
        generateColorScheme(
            seedArgb = pickedColor.toArgb(),
            style = paletteStyle,
            isDark = isDark
        )
    }

    ModalBottomSheet(
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TriColorSwatchCircle(
                        colorScheme = previewScheme,
                        size = 28.dp,
                        selected = false
                    )
                    Column {
                        Text(
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            text = stringResource(Res.string.custom_seed_color_title)
                        )
                        Text(
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            text = "${pickedColor.toArgb().toHexColor().uppercase()} · ${paletteStyle.displayName}"
                        )
                    }
                }
                val haptic = LocalHapticFeedback.current
                FilledIconButton(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .minimumInteractiveComponentSize()
                        .size(
                            IconButtonDefaults.extraSmallContainerSize(
                                IconButtonDefaults.IconButtonWidthOption.Uniform
                            )
                        ),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirm(pickedColor.toArgb())
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Done,
                        contentDescription = null,
                        modifier = Modifier.size(IconButtonDefaults.extraSmallIconSize)
                    )
                }
            }
        },
        onDismissRequest = onDismissRequest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(Res.string.custom_seed_color_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            HsvColorPicker(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(280.dp),
                controller = controller,
                onColorChanged = { envelope: ColorEnvelope ->
                    pickedColor = envelope.color.copy(alpha = 1f)
                },
                initialColor = initialColor
            )

            BrightnessSlider(
                modifier = Modifier
                    .padding(bottom = 20.dp)
                    .fillMaxWidth(0.8f)
                    .height(32.dp),
                borderRadius = 16.dp,
                borderSize = 0.dp,
                borderColor = Color.Transparent,
                wheelColor = MaterialTheme.colorScheme.outlineVariant,
                controller = controller,
                initialColor = initialColor
            )
        }
    }
}
