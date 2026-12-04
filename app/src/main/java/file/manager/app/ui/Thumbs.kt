package file.manager.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import file.manager.app.Cat
import file.manager.app.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ThumbCache {
    val lru = LruCache<String, ImageBitmap>(160)
    val misses = HashSet<String>()
}

private fun apkIcon(ctx: Context, path: String): ImageBitmap? = try {
    val pm = ctx.packageManager
    val info = pm.getPackageArchiveInfo(path, 0)
    val ai = info?.applicationInfo
    if (ai == null) {
        null
    } else {
        ai.sourceDir = path
        ai.publicSourceDir = path
        ai.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
    }
} catch (e: Throwable) {
    null
}

private fun albumArt(path: String): ImageBitmap? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(path)
        val data = r.embeddedPicture
        if (data == null) {
            null
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeByteArray(data, 0, data.size, opts)?.asImageBitmap()
        }
    } catch (e: Throwable) {
        null
    } finally {
        try {
            r.release()
        } catch (_: Throwable) {
        }
    }
}

/**
 * Draws a thumbnail over the standard icon. Returns true while the thumbnail is visible so the caller can hide the icon.
 * Falls back silently (icon stays) when the format is unknown or the file has no preview.
 */
@Composable
fun MediaThumbnail(item: FileItem, cat: Cat, modifier: Modifier = Modifier, onShown: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    when (cat) {
        Cat.IMAGE, Cat.VIDEO -> {
            val loader = LocalThumbLoader.current ?: return
            val request = remember(item.path, item.modified) {
                ImageRequest.Builder(ctx)
                    .data(File(item.path))
                    .apply { if (cat == Cat.VIDEO) videoFrameMillis(1000) }
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                imageLoader = loader,
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize(),
                onSuccess = { onShown(true) },
                onError = { onShown(false) },
            )
        }
        Cat.APK, Cat.AUDIO -> {
            val key = item.path + "|" + item.modified
            val bmp by produceState<ImageBitmap?>(ThumbCache.lru.get(key), key) {
                if (value == null && !ThumbCache.misses.contains(key)) {
                    val loaded = withContext(Dispatchers.IO) {
                        if (cat == Cat.APK) apkIcon(ctx, item.path) else albumArt(item.path)
                    }
                    if (loaded != null) {
                        ThumbCache.lru.put(key, loaded)
                        value = loaded
                    } else {
                        ThumbCache.misses.add(key)
                    }
                }
            }
            val shown = bmp
            SideEffect { onShown(shown != null) }
            if (shown != null) {
                Image(
                    bitmap = shown,
                    contentDescription = null,
                    contentScale = if (cat == Cat.APK) ContentScale.Fit else ContentScale.Crop,
                    modifier = modifier.fillMaxSize(),
                )
            }
        }
        else -> SideEffect { onShown(false) }
    }
}
