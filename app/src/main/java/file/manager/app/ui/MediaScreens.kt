package file.manager.app.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import file.manager.app.AppViewModel
import file.manager.app.OpenMode
import file.manager.app.R
import file.manager.app.Screen
import kotlinx.coroutines.launch
import java.io.File

private fun buildImageLoader(ctx: Context): ImageLoader = ImageLoader.Builder(ctx)
    .components {
        if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        add(SvgDecoder.Factory())
    }
    .build()

@Composable
private fun MediaTopBar(
    title: String,
    vm: AppViewModel,
    file: File?,
    modifier: Modifier = Modifier,
) {
    Surface(color = Color.Black.copy(alpha = 0.55f), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.closeMedia() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White)
            }
            Text(
                title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (file != null) {
                IconButton(onClick = { vm.openFileExternally(file, OpenMode.CHOOSER) }) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = stringResource(R.string.open_with), tint = Color.White)
                }
                IconButton(onClick = { vm.openFileExternally(file, OpenMode.SHARE) }) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share), tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun ImageViewerScreen(vm: AppViewModel) {
    val st = vm.media
    if (st == null) {
        LaunchedEffect(Unit) { vm.screen = Screen.BROWSER }
        return
    }
    BackHandler { vm.closeMedia() }
    val ctx = LocalContext.current
    val loader = remember { buildImageLoader(ctx) }
    val pager = rememberPagerState(initialPage = st.index, pageCount = { st.files.size })
    var zoomed by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun go(delta: Int) {
        val target = (pager.currentPage + delta).coerceIn(0, st.files.size - 1)
        scope.launch { pager.animateScrollToPage(target) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (e.key) {
                        Key.DirectionRight, Key.PageDown, Key.MediaNext -> { go(1); true }
                        Key.DirectionLeft, Key.PageUp, Key.MediaPrevious -> { go(-1); true }
                        else -> false
                    }
                }
            }
            .focusable(),
    ) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            key = { st.files[it].path },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            ZoomableImage(
                file = st.files[page],
                loader = loader,
                onZoom = { z -> if (page == pager.currentPage) zoomed = z },
                onTap = { chrome = !chrome },
            )
        }
        if (chrome) {
            val current = st.files[pager.currentPage.coerceIn(0, st.files.size - 1)]
            MediaTopBar(
                title = current.name + if (st.files.size > 1) "  (${pager.currentPage + 1}/${st.files.size})" else "",
                vm = vm,
                file = current,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomableImage(file: File, loader: ImageLoader, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val state = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 6f)
        val maxX = box.width * (newScale - 1f) / 2f
        val maxY = box.height * (newScale - 1f) / 2f
        scale = newScale
        offset = if (newScale > 1f) {
            Offset((offset.x + panChange.x).coerceIn(-maxX, maxX), (offset.y + panChange.y).coerceIn(-maxY, maxY))
        } else {
            Offset.Zero
        }
        onZoom(newScale > 1f)
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                            onZoom(false)
                        } else {
                            scale = 2.5f
                            onZoom(true)
                        }
                    },
                )
            }
            .transformable(state = state, canPan = { scale > 1f }),
    ) {
        AsyncImage(
            model = file,
            contentDescription = file.name,
            imageLoader = loader,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

@Composable
fun PlayerScreen(vm: AppViewModel) {
    val st = vm.media
    if (st == null) {
        LaunchedEffect(Unit) { vm.screen = Screen.BROWSER }
        return
    }
    BackHandler { vm.closeMedia() }
    val ctx = LocalContext.current
    val view = LocalView.current
    val exo = remember { ExoPlayer.Builder(ctx).build() }
    var error by remember { mutableStateOf<String?>(null) }
    var index by remember { mutableIntStateOf(st.index) }
    var controls by remember { mutableStateOf(true) }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = e.message ?: e.errorCodeName
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                index = exo.currentMediaItemIndex
                error = null
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }
    LaunchedEffect(st) {
        exo.setMediaItems(st.files.map { MediaItem.fromUri(Uri.fromFile(it)) }, st.index, 0L)
        exo.prepare()
        exo.playWhenReady = true
    }

    // full-screen playback: hide system bars, keep the screen on
    DisposableEffect(Unit) {
        val window = ctx.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }

    val current = st.files[index.coerceIn(0, st.files.size - 1)]
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                PlayerView(c).apply {
                    this.player = exo
                    setShowNextButton(true)
                    setShowPreviousButton(true)
                    setControllerShowTimeoutMs(4000)
                    isFocusable = true
                    setBackgroundColor(android.graphics.Color.BLACK)
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility -> controls = visibility == android.view.View.VISIBLE },
                    )
                }
            },
            update = { it.requestFocus() },
        )
        if (controls) {
            MediaTopBar(
                title = current.name + if (st.files.size > 1) "  (${index + 1}/${st.files.size})" else "",
                vm = vm,
                file = current,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        error?.let { msg ->
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            ) {
                Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.player_error), color = Color.White)
                    Text(msg, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { vm.openFileExternally(current, OpenMode.CHOOSER) }) {
                        Text(stringResource(R.string.open_with))
                    }
                }
            }
        }
    }
}
