package file.manager.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import file.manager.app.AppSettings
import file.manager.app.AppViewModel
import file.manager.app.Archives
import file.manager.app.BgMode
import file.manager.app.OpenMode
import file.manager.app.R
import file.manager.app.Screen
import file.manager.app.UiEvent
import java.io.File

private fun buildThumbLoader(ctx: Context): ImageLoader = ImageLoader.Builder(ctx)
    .components {
        add(VideoFrameDecoder.Factory())
        if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        add(SvgDecoder.Factory())
    }
    .build()

private fun openExternally(ctx: Context, e: UiEvent.OpenFile): Boolean = try {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", e.file)
    val intent = if (e.mode == OpenMode.SHARE) {
        Intent(Intent.ACTION_SEND).apply {
            type = e.mime
            putExtra(Intent.EXTRA_STREAM, uri)
        }
    } else {
        Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, e.mime) }
    }
    intent.clipData = ClipData.newRawUri("", uri)
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (e.mode == OpenMode.VIEW && e.pkg != null) intent.setPackage(e.pkg)
    ctx.startActivity(if (e.mode == OpenMode.VIEW) intent else Intent.createChooser(intent, null))
    true
} catch (ex: Exception) {
    // the chosen app may be uninstalled: fall back to the normal behaviour
    if (e.mode == OpenMode.VIEW && e.pkg != null) {
        openExternally(ctx, UiEvent.OpenFile(e.file, e.mime, e.mode, null))
    } else {
        false
    }
}

@Composable
private fun Backdrop(s: AppSettings) {
    when (s.bgMode) {
        BgMode.NONE -> {}
        BgMode.COLOR -> Box(Modifier.fillMaxSize().background(Color(s.bgColor1)))
        BgMode.GRADIENT -> Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(s.bgColor1), Color(s.bgColor2)))),
        )
        BgMode.IMAGE -> {
            val ctx = LocalContext.current
            val bmp by produceState<ImageBitmap?>(null, s.bgImageVersion) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        BitmapFactory.decodeFile(File(ctx.filesDir, AppViewModel.BACKGROUND_FILE).path)?.asImageBitmap()
                    }.getOrNull()
                }
            }
            bmp?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = s.bgDim)))
            }
        }
    }
}

@Composable
fun AppRoot(
    vm: AppViewModel,
    hasAccess: Boolean,
    requestAccess: () -> Unit,
    onLanguageChanged: () -> Unit,
) {
    val settings by vm.settingsRepo.state.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Msg -> scope.launch { snackbar.showSnackbar(context.getString(e.res, *e.args.toTypedArray())) }
                is UiEvent.Text -> scope.launch { snackbar.showSnackbar(e.text) }
                is UiEvent.OpenFile -> if (!openExternally(context, e)) {
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.no_app)) }
                }
            }
        }
    }

    FileManagerTheme(settings) {
        val animScale = if (settings.animations) settings.animSpeed else 0f
        val thumbLoader = remember { buildThumbLoader(context) }
        CompositionLocalProvider(
            LocalBackdrop provides (settings.bgMode != BgMode.NONE),
            LocalAnimScale provides animScale,
            LocalDeleteColor provides Color(settings.deleteColor),
            LocalThumbLoader provides thumbLoader,
            // text must stay readable in every theme: it follows the theme, not the default black
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Backdrop(settings)
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    AnimatedContent(
                        targetState = vm.screen,
                        transitionSpec = {
                            if (animScale <= 0f) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                (fadeIn(animSpec(animScale, 260)) + slideInHorizontally(animSpec(animScale, 260)) { it / 14 }) togetherWith
                                    fadeOut(animSpec(animScale, 160))
                            }
                        },
                        label = "screen",
                    ) { screen ->
                        when (screen) {
                            Screen.BROWSER -> BrowserHost(vm, settings, hasAccess, requestAccess)
                            Screen.SETTINGS -> SettingsScreen(vm, settings, onLanguageChanged)
                            Screen.NETWORK -> NetworkScreen(vm)
                            Screen.SERVERS -> ServersScreen(vm)
                            Screen.EDITOR -> EditorScreen(vm)
                            Screen.IMAGE -> ImageViewerScreen(vm)
                            Screen.PLAYER -> PlayerScreen(vm)
                        }
                    }
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
                }
            }
            vm.op?.let { OperationDialog(it, vm::cancelOp) }
            vm.props?.let { PropsDialog(it, vm::closeProps) }
            vm.archiveChoice?.let { item ->
                val actions = buildList {
                    if (Archives.canBrowse(item.name)) {
                        add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.browse_archive)) { vm.browseArchive(item) })
                    }
                    add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.extract_here)) { vm.extractArchive(item, toFolder = false) })
                    add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.extract_to_folder)) { vm.extractArchive(item, toFolder = true) })
                    add(MenuAction(Icons.Filled.OpenInNew, stringResource(R.string.open_with)) { vm.openWith(item) })
                }
                ItemMenuDialog(item.name, actions, onDismiss = vm::dismissArchiveChoice)
            }
            vm.passwordPrompt?.let { pr ->
                PasswordDialog(
                    name = pr.item.name,
                    wrong = pr.wrong,
                    onDismiss = vm::dismissPassword,
                    onSubmit = { pwd -> vm.submitPassword(pr, pwd) },
                )
            }
            vm.createRequest?.let { req ->
                CreateArchiveDialog(
                    defaultName = if (req.items.size == 1) Archives.baseName(req.items[0].name) else stringResource(R.string.archive_default_name),
                    onDismiss = vm::dismissCreateArchive,
                    onCreate = { name, opt -> vm.createArchive(req.items, name, opt) },
                )
            }
            vm.connDialog?.let { st ->
                ConnectionDialog(
                    initial = st.conn,
                    isEdit = st.isEdit,
                    protocols = st.allowed,
                    onDismiss = vm::dismissConnDialog,
                    onSubmit = { c, save -> vm.submitConnection(c, save) },
                    onDelete = if (st.isEdit) ({ vm.deleteConnection(st.conn) }) else null,
                    onTest = { c -> vm.testConnection(c) },
                )
            }
        }
    }
}

@Composable
private fun BrowserHost(vm: AppViewModel, settings: AppSettings, hasAccess: Boolean, requestAccess: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(
                    vm,
                    settings,
                    onNavigated = {},
                    modifier = Modifier
                        .width(300.dp)
                        .fillMaxHeight()
                        .background(panelColor()),
                )
                BrowserPane(
                    vm, settings, hasAccess, requestAccess, onMenu = null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = panelColor()) {
                        Sidebar(vm, settings, onNavigated = { scope.launch { drawerState.close() } })
                    }
                },
            ) {
                BrowserPane(
                    vm, settings, hasAccess, requestAccess,
                    onMenu = { scope.launch { drawerState.open() } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // composed last so it has the highest back-press priority
            BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
        }
    }
}
