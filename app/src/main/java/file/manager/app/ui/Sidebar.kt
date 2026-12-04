package file.manager.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import file.manager.app.AppSettings
import file.manager.app.AppViewModel
import file.manager.app.Place
import file.manager.app.PlaceKind
import file.manager.app.R
import file.manager.app.Screen

@Composable
fun placeName(p: Place): String = when (p.kind) {
    PlaceKind.INTERNAL -> stringResource(R.string.internal_storage)
    PlaceKind.SYSTEM -> stringResource(R.string.system_root)
    PlaceKind.REMOVABLE -> stringResource(R.string.removable_storage, p.title)
    PlaceKind.REMOTE, PlaceKind.ARCHIVE -> p.title
}

fun placeIcon(p: Place): ImageVector = when (p.kind) {
    PlaceKind.INTERNAL -> Icons.Filled.Storage
    PlaceKind.REMOVABLE -> Icons.Filled.SdCard
    PlaceKind.SYSTEM -> Icons.Filled.Lock
    PlaceKind.REMOTE -> Icons.Filled.Cloud
    PlaceKind.ARCHIVE -> Icons.Filled.FolderZip
}

/**
 * One button of the navigation panel. [scale] changes the size of text, icon and button,
 * [compact] (0..1) squeezes the vertical spacing.
 */
@Composable
fun NavEntry(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    scale: Float,
    compact: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    val minHeight = ((56f - 22f * compact) * scale).dp
    val gap = (1f + 3f * (1f - compact)).dp
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = gap)
            .tvFocus(shape)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .heightIn(min = minHeight)
            .padding(horizontal = (16f * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size((24f * scale).dp))
        Spacer(Modifier.width((12f * scale).dp))
        Text(
            label,
            fontSize = (16f * scale).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionLabel(res: Int, scale: Float, compact: Float) {
    Text(
        stringResource(res),
        fontSize = (14f * scale).sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            start = 28.dp,
            end = 16.dp,
            top = (14f - 8f * compact).dp,
            bottom = (4f - 3f * compact).dp,
        ),
    )
}

/** Small live sample of the panel shown in settings. */
@Composable
fun NavPreview(scale: Float, compact: Float, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(vertical = 6.dp),
    ) {
        SectionLabel(R.string.section_storage, scale, compact)
        NavEntry(Icons.Filled.Storage, stringResource(R.string.internal_storage), true, scale, compact, {})
        NavEntry(Icons.Filled.Download, stringResource(R.string.quick_download), false, scale, compact, {})
        SectionLabel(R.string.section_network, scale, compact)
        NavEntry(Icons.Filled.Wifi, stringResource(R.string.local_network), false, scale, compact, {})
    }
}

private fun shortcutIcon(name: String): ImageVector = when (name) {
    "Download" -> Icons.Filled.Download
    "DCIM" -> Icons.Filled.CameraAlt
    "Pictures" -> Icons.Filled.Image
    "Music" -> Icons.Filled.MusicNote
    "Movies" -> Icons.Filled.Movie
    else -> Icons.Filled.Description
}

private fun shortcutLabel(name: String): Int = when (name) {
    "Download" -> R.string.quick_download
    "DCIM" -> R.string.quick_dcim
    "Pictures" -> R.string.quick_pictures
    "Music" -> R.string.quick_music
    "Movies" -> R.string.quick_movies
    else -> R.string.quick_documents
}

@Composable
fun Sidebar(vm: AppViewModel, settings: AppSettings, onNavigated: () -> Unit, modifier: Modifier = Modifier) {
    val sc = settings.navScale
    val cp = settings.navCompact
    val onBrowser = vm.screen == Screen.BROWSER
    val currentKey = if (onBrowser) vm.place?.key else null
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            Text(
                stringResource(R.string.app_name),
                fontSize = (22f * sc).sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
        item { SectionLabel(R.string.section_storage, sc, cp) }
        items(vm.places.filter { it.kind == PlaceKind.INTERNAL || it.kind == PlaceKind.REMOVABLE }, key = { it.key }) { p ->
            NavEntry(placeIcon(p), placeName(p), currentKey == p.key && vm.path == p.root, sc, cp, {
                vm.openPlace(p)
                onNavigated()
            })
        }
        if (vm.shortcuts.isNotEmpty()) {
            item { SectionLabel(R.string.section_quick, sc, cp) }
            items(vm.shortcuts, key = { "q:$it" }) { name ->
                val target = vm.places.firstOrNull { it.kind == PlaceKind.INTERNAL }?.root?.let { "$it/$name" }
                NavEntry(shortcutIcon(name), stringResource(shortcutLabel(name)), currentKey == "internal" && vm.path == target, sc, cp, {
                    vm.openShortcut(name)
                    onNavigated()
                })
            }
        }
        val system = vm.places.filter { it.kind == PlaceKind.SYSTEM }
        if (system.isNotEmpty()) {
            item { SectionLabel(R.string.section_system, sc, cp) }
            items(system, key = { it.key }) { p ->
                NavEntry(placeIcon(p), placeName(p), currentKey == p.key, sc, cp, {
                    vm.openPlace(p)
                    onNavigated()
                })
            }
        }
        item { SectionLabel(R.string.section_network, sc, cp) }
        item {
            NavEntry(Icons.Filled.Wifi, stringResource(R.string.local_network), vm.screen == Screen.NETWORK, sc, cp, {
                vm.screen = Screen.NETWORK
                onNavigated()
            })
        }
        item {
            NavEntry(Icons.Filled.Cloud, stringResource(R.string.ftp_sftp), vm.screen == Screen.SERVERS, sc, cp, {
                vm.screen = Screen.SERVERS
                onNavigated()
            })
        }
        val active = vm.place
        if (onBrowser && active != null && (active.kind == PlaceKind.REMOTE || active.kind == PlaceKind.ARCHIVE)) {
            item {
                NavEntry(placeIcon(active), active.title, true, sc, cp, { onNavigated() })
            }
        }
        item {
            NavEntry(Icons.Filled.Settings, stringResource(R.string.settings), vm.screen == Screen.SETTINGS, sc, cp, {
                vm.screen = Screen.SETTINGS
                onNavigated()
            })
        }
    }
}
