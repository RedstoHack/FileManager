package file.manager.app

import file.manager.app.fs.FsProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

class UserCancelled : IOException("Cancelled")

class OpProgress {
    @Volatile var current: String = ""
    @Volatile var bytes: Long = 0L
    val cancelled = AtomicBoolean(false)
}

object FileOps {
    @Volatile var tempDir: File = File("/data/local/tmp")

    fun uniqueName(fs: FsProvider, dir: String, name: String): String {
        if (!fs.exists(Paths.join(dir, name))) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val cand = "$base ($i)$ext"
            if (!fs.exists(Paths.join(dir, cand))) return cand
            i++
        }
    }

    private fun isInside(parent: String, child: String): Boolean {
        val p = parent.trimEnd('/')
        val c = child.trimEnd('/')
        return c == p || c.startsWith("$p/")
    }

    private fun pump(i: InputStream, o: OutputStream, p: OpProgress) {
        val buf = ByteArray(128 * 1024)
        while (true) {
            if (p.cancelled.get()) throw UserCancelled()
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n)
            p.bytes += n
        }
        o.flush()
    }

    private fun copyFile(srcFs: FsProvider, item: FileItem, dstFs: FsProvider, dstPath: String, p: OpProgress) {
        try {
            if (srcFs.id == dstFs.id && srcFs.selfCopyNeedsTemp) {
                tempDir.mkdirs()
                val tmp = File.createTempFile("cp", ".tmp", tempDir)
                try {
                    srcFs.input(item.path).use { i -> FileOutputStream(tmp).use { o -> pump(i, o, p) } }
                    FileInputStream(tmp).use { i -> dstFs.output(dstPath).use { o -> pump(i, o, p) } }
                } finally {
                    tmp.delete()
                }
            } else {
                srcFs.input(item.path).use { i -> dstFs.output(dstPath).use { o -> pump(i, o, p) } }
            }
        } catch (e: Exception) {
            try {
                dstFs.deleteFile(dstPath) // do not leave a half-written file behind
            } catch (_: Exception) {
            }
            throw e
        }
    }

    /** Copies [item] into directory [dstDir]; returns the new path. Existing names get " (1)" appended. */
    fun copy(srcFs: FsProvider, item: FileItem, dstFs: FsProvider, dstDir: String, p: OpProgress): String {
        if (p.cancelled.get()) throw UserCancelled()
        val name = uniqueName(dstFs, dstDir, item.name)
        val dstPath = Paths.join(dstDir, name)
        p.current = item.name
        if (item.isLink && item.isDir) return dstPath // never follow directory links (loops)
        if (item.isDir) {
            if (srcFs === dstFs && isInside(item.path, dstDir)) throw AppError(R.string.err_into_itself)
            dstFs.mkdir(dstPath)
            for (child in srcFs.list(item.path)) copy(srcFs, child, dstFs, dstPath, p)
        } else {
            copyFile(srcFs, item, dstFs, dstPath, p)
        }
        return dstPath
    }

    fun move(srcFs: FsProvider, item: FileItem, dstFs: FsProvider, dstDir: String, p: OpProgress): String {
        if (p.cancelled.get()) throw UserCancelled()
        if (srcFs === dstFs) {
            if (Paths.parent(item.path).trimEnd('/') == dstDir.trimEnd('/')) return item.path // already there
            if (item.isDir && isInside(item.path, dstDir)) throw AppError(R.string.err_into_itself)
            val dst = Paths.join(dstDir, uniqueName(dstFs, dstDir, item.name))
            p.current = item.name
            try {
                srcFs.move(item, dst)
                return dst
            } catch (e: Exception) {
                // fall through to copy + delete (e.g. across volumes)
            }
        }
        val result = copy(srcFs, item, dstFs, dstDir, p)
        srcFs.delete(item)
        return result
    }

    /** Recursive size and file count. */
    fun sizeOf(fs: FsProvider, item: FileItem, cancel: AtomicBoolean): Pair<Long, Int> {
        if (cancel.get()) return 0L to 0
        if (!item.isDir) return item.size to 1
        if (item.isLink) return 0L to 0
        var bytes = 0L
        var count = 0
        for (c in fs.list(item.path)) {
            val r = sizeOf(fs, c, cancel)
            bytes += r.first
            count += r.second
        }
        return bytes to count
    }

    /** Downloads a file into the cache so another app can open it. */
    fun toCache(fs: FsProvider, item: FileItem, p: OpProgress): File {
        val dir = File(tempDir, "open/${System.nanoTime()}")
        dir.mkdirs()
        val out = File(dir, item.name)
        p.current = item.name
        fs.input(item.path).use { i -> FileOutputStream(out).use { o -> pump(i, o, p) } }
        return out
    }
}
