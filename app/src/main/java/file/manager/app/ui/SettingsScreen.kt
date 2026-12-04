package file.manager.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import file.manager.app.AppSettings
import file.manager.app.AppViewModel
import file.manager.app.BgMode
import file.manager.app.BuildConfig
import file.manager.app.IconManager
import file.manager.app.R
import file.manager.app.RootMode
import file.manager.app.Screen
import file.manager.app.ThemeMode

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        content()
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(title, modifier = Modifier.padding(start = 12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(
        Modifier.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
                modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun Pad(content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { content() }
}

private fun iconName(key: String): Int = when (key) {
    "blue" -> R.string.icon_blue
    "green" -> R.string.icon_green
    "orange" -> R.string.icon_orange
    "red" -> R.string.icon_red
    "purple" -> R.string.icon_purple
    "teal" -> R.string.icon_teal
    "pink" -> R.string.icon_pink
    else -> R.string.icon_graphite
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, settings: AppSettings, onLanguageChanged: () -> Unit) {
    BackHandler { vm.screen = Screen.BROWSER }
    val context: Context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importBackground(uri)
    }
    fun update(block: (AppSettings) -> AppSettings) = vm.settingsRepo.update(block)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                IconButton(onClick = { vm.screen = Screen.BROWSER }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = panelColor(), scrolledContainerColor = panelColor()),
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                // ----- appearance -----
                Section(stringResource(R.string.set_appearance)) {
                    ChipRow(
                        listOf(
                            ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                            ThemeMode.LIGHT to stringResource(R.string.theme_light),
                            ThemeMode.DARK to stringResource(R.string.theme_dark),
                            ThemeMode.AMOLED to stringResource(R.string.theme_amoled),
                        ),
                        settings.themeMode,
                    ) { m -> update { it.copy(themeMode = m) } }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SwitchRow(
                            stringResource(R.string.dynamic_color),
                            stringResource(R.string.dynamic_color_desc),
                            settings.dynamicColor,
                        ) { v -> update { it.copy(dynamicColor = v) } }
                    }
                    if (!settings.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        Text(
                            stringResource(R.string.accent_color),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                        Pad { ColorPalette(settings.accent, { c -> update { it.copy(accent = c) } }) }
                    }
                    Text(
                        stringResource(R.string.folder_color),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    Pad {
                        ColorPalette(
                            settings.folderColor,
                            { c -> update { it.copy(folderColor = c) } },
                            leading = {
                                FilterChip(
                                    selected = settings.folderColor == 0,
                                    onClick = { update { it.copy(folderColor = 0) } },
                                    label = { Text(stringResource(R.string.folder_color_auto)) },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                )
                            },
                        )
                    }
                }

                Section(stringResource(R.string.set_delete_color)) {
                    Pad {
                        ColorPalette(
                            settings.deleteColor,
                            { c -> update { it.copy(deleteColor = c) } },
                            colors = listOf(0xFFE53935, 0xFFD32F2F, 0xFFC62828, 0xFFFF5252, 0xFFFF6E40, 0xFFF4511E, 0xFFAD1457, 0xFF6D4C41)
                                .map { it.toInt() },
                        )
                    }
                }

                // ----- navigation panel -----
                Section(stringResource(R.string.set_nav_panel)) {
                    Pad { NavPreview(settings.navScale, settings.navCompact) }
                    Text(
                        stringResource(R.string.nav_size) + ": " + String.format("%.0f%%", settings.navScale * 100f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    Slider(
                        value = settings.navScale,
                        onValueChange = { v -> update { it.copy(navScale = Math.round(v * 20f) / 20f) } },
                        valueRange = 0.8f..1.5f,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Text(
                        stringResource(R.string.nav_compact) + ": " + String.format("%.0f%%", settings.navCompact * 100f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    Slider(
                        value = settings.navCompact,
                        onValueChange = { v -> update { it.copy(navCompact = Math.round(v * 20f) / 20f) } },
                        valueRange = 0f..1f,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                // ----- background -----
                Section(stringResource(R.string.set_background)) {
                    ChipRow(
                        listOf(
                            BgMode.NONE to stringResource(R.string.bg_none),
                            BgMode.COLOR to stringResource(R.string.bg_color),
                            BgMode.GRADIENT to stringResource(R.string.bg_gradient),
                            BgMode.IMAGE to stringResource(R.string.bg_image),
                        ),
                        settings.bgMode,
                    ) { m -> update { it.copy(bgMode = m) } }
                    when (settings.bgMode) {
                        BgMode.NONE -> {}
                        BgMode.COLOR -> {
                            Text(
                                stringResource(R.string.bg_color),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                            Pad { ColorPalette(settings.bgColor1, { c -> update { it.copy(bgColor1 = c) } }) }
                        }
                        BgMode.GRADIENT -> {
                            Text(
                                stringResource(R.string.bg_gradient_top),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                            Pad { ColorPalette(settings.bgColor1, { c -> update { it.copy(bgColor1 = c) } }) }
                            Text(
                                stringResource(R.string.bg_gradient_bottom),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                            Pad { ColorPalette(settings.bgColor2, { c -> update { it.copy(bgColor2 = c) } }) }
                        }
                        BgMode.IMAGE -> {
                            Pad {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(onClick = {
                                        try {
                                            picker.launch("image/*")
                                        } catch (e: ActivityNotFoundException) {
                                            vm.say(R.string.no_picker)
                                        }
                                    }) { Text(stringResource(R.string.bg_choose)) }
                                    if (vm.hasBackgroundImage()) {
                                        OutlinedButton(onClick = { vm.removeBackgroundImage() }) {
                                            Text(stringResource(R.string.bg_remove))
                                        }
                                    }
                                }
                            }
                            Text(
                                stringResource(R.string.bg_dim),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                            Slider(
                                value = settings.bgDim,
                                onValueChange = { v -> update { it.copy(bgDim = v) } },
                                valueRange = 0f..0.9f,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }
                }

                // ----- animations -----
                Section(stringResource(R.string.set_animations)) {
                    SwitchRow(
                        stringResource(R.string.animations_enable),
                        stringResource(R.string.animations_desc),
                        settings.animations,
                    ) { v -> update { it.copy(animations = v) } }
                    if (settings.animations) {
                        Text(
                            stringResource(R.string.animations_speed) + ": " + String.format("%.1fx", settings.animSpeed),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                        Slider(
                            value = settings.animSpeed,
                            onValueChange = { v -> update { it.copy(animSpeed = (Math.round(v * 10f) / 10f)) } },
                            valueRange = 0.5f..2f,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }

                // ----- files -----
                Section(stringResource(R.string.set_files)) {
                    SwitchRow(stringResource(R.string.show_hidden), null, settings.showHidden) { v ->
                        update { it.copy(showHidden = v) }
                    }
                    SwitchRow(stringResource(R.string.folders_first), null, settings.foldersFirst) { v ->
                        update { it.copy(foldersFirst = v) }
                    }
                    SwitchRow(stringResource(R.string.view_grid), null, settings.gridView) { v ->
                        update { it.copy(gridView = v) }
                    }
                    if (settings.gridView) {
                        Text(
                            stringResource(R.string.grid_size),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                        Slider(
                            value = settings.gridSize.toFloat(),
                            onValueChange = { v -> update { it.copy(gridSize = v.toInt()) } },
                            valueRange = 80f..200f,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    SwitchRow(
                        stringResource(R.string.thumbnails),
                        stringResource(R.string.thumbnails_desc),
                        settings.thumbnails,
                    ) { v -> update { it.copy(thumbnails = v) } }
                    SwitchRow(
                        stringResource(R.string.folder_icons),
                        stringResource(R.string.folder_icons_desc),
                        settings.folderIcons,
                    ) { v -> update { it.copy(folderIcons = v) } }
                    SwitchRow(
                        stringResource(R.string.auto_refresh),
                        stringResource(R.string.auto_refresh_desc),
                        settings.autoRefresh,
                    ) { v -> update { it.copy(autoRefresh = v) } }
                    SwitchRow(
                        stringResource(R.string.show_fab),
                        stringResource(R.string.show_fab_desc),
                        settings.showFab,
                    ) { v -> update { it.copy(showFab = v) } }
                    SwitchRow(stringResource(R.string.confirm_delete), null, settings.confirmDelete) { v ->
                        update { it.copy(confirmDelete = v) }
                    }
                    SwitchRow(
                        stringResource(R.string.builtin_media),
                        stringResource(R.string.builtin_media_desc),
                        settings.builtinMedia,
                    ) { v -> update { it.copy(builtinMedia = v) } }
                    SwitchRow(
                        stringResource(R.string.menu_on_select),
                        stringResource(R.string.menu_on_select_desc),
                        settings.menuOnSelect,
                    ) { v -> update { it.copy(menuOnSelect = v) } }
                }

                // ----- open with -----
                Section(stringResource(R.string.set_open_with)) {
                    AssociationsSection(vm)
                }

                // ----- language -----
                Section(stringResource(R.string.set_language)) {
                    RadioRow(stringResource(R.string.lang_auto), settings.language == "auto") {
                        update { it.copy(language = "auto") }
                        onLanguageChanged()
                    }
                    RadioRow(stringResource(R.string.lang_ru), settings.language == "ru") {
                        update { it.copy(language = "ru") }
                        onLanguageChanged()
                    }
                    RadioRow(stringResource(R.string.lang_en), settings.language == "en") {
                        update { it.copy(language = "en") }
                        onLanguageChanged()
                    }
                }

                // ----- app icon -----
                Section(stringResource(R.string.set_icon)) {
                    Pad {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IconManager.options.forEach { (key, color) ->
                                Swatch(Color(color), settings.iconColor == key) {
                                    update { it.copy(iconColor = key) }
                                    IconManager.apply(context, key)
                                    vm.say(R.string.icon_changed)
                                }
                            }
                        }
                    }
                    Text(
                        stringResource(iconName(settings.iconColor)) + " — " + stringResource(R.string.icon_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                // ----- root -----
                Section(stringResource(R.string.set_root)) {
                    Text(
                        stringResource(R.string.root_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    listOf(
                        RootMode.DISABLED to R.string.root_disabled,
                        RootMode.NORMAL to R.string.root_normal,
                        RootMode.SUPERUSER to R.string.root_superuser,
                        RootMode.SUPERUSER_RW to R.string.root_superuser_rw,
                    ).forEach { (mode, res) ->
                        RadioRow(stringResource(res), settings.rootMode == mode) { vm.setRootMode(mode) }
                    }
                    if (settings.rootEnabled) {
                        Pad {
                            OutlinedButton(onClick = { vm.remountRw() }) { Text(stringResource(R.string.remount_rw)) }
                        }
                    }
                }

                // ----- about -----
                Section(stringResource(R.string.about)) {
                    Text(
                        stringResource(R.string.app_name) + "  " + stringResource(R.string.version_fmt, BuildConfig.VERSION_NAME),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Text(
                        context.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
