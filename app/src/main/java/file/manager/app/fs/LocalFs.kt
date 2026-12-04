package file.manager.app.fs

import file.manager.app.FileItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class AccessDenied(val path: String) : IOException("Cannot read: $path")

private val ROOT_DIRS = listOf(
    "system", "system_ext", "vendor", "product", "odm", "apex", "etc", "storage", "mnt",
    "sdcard", "data", "cache", "oem", "metadata", "proc", "sys", "dev",
)

class LocalFs(override val readOnly: Boolean = false) : FsProvider {
    override val id: String = if (readOnly) "local-ro" else "local"

    private fun rw() {
        if (readOnly) throw IOException("Read-only")
    }

    override fun list(path: String): List<FileItem> {
        var items: List<FileItem>? = File(path).listFiles()?.map { f ->
            val dir = f.isDirectory
            FileItem(f.name, f.absolutePath, dir, if (dir) 0L else f.length(), f.lastModified(), denied = dir && !f.canRead())
        }
        if (items == null) {
            // Some ROMs refuse File.listFiles() but still allow the app shell to run `ls`.
            items = try {
                val r = RootShell.exec("ls -lA ${RootShell.q(path)}", asRoot = false)
                LsParser.parse(path, r.out)
                    .map { if (it.isLink) it.copy(isDir = File(it.path).isDirectory) else it }
                    .takeIf { it.isNotEmpty() }
            } catch (e: Exception) {
                null
            }
        }
        if (items == null) throw AccessDenied(path)
        if (path == "/") {
            // Show the well-known top-level folders even if the ROM hides them from the listing.
            val have = items.map { it.name }.toSet()
            val extra = ROOT_DIRS.filter { it !in have && File("/$it").isDirectory }
                .map { FileItem(it, "/$it", true, 0L, 0L) }
            items = items + extra
        }
        return items
    }

    override fun mkdir(path: String) {
        rw()
        val f = File(path)
        if (!f.mkdirs() && !f.isDirectory) throw IOException("Cannot create folder")
    }

    override fun createFile(path: String) {
        rw()
        if (!File(path).createNewFile()) throw IOException("Cannot create file")
    }

    override fun deleteFile(path: String) {
        rw()
        if (!File(path).delete()) throw IOException("Cannot delete: $path")
    }

    override fun deleteEmptyDir(path: String) = deleteFile(path)

    override fun delete(item: FileItem) {
        rw()
        if (!File(item.path).deleteRecursively()) throw IOException("Cannot delete: ${item.name}")
    }

    override fun move(item: FileItem, dstPath: String) {
        rw()
        if (!File(item.path).renameTo(File(dstPath))) throw IOException("Cannot move: ${item.name}")
    }

    override fun input(path: String): InputStream = FileInputStream(path)

    override fun output(path: String): OutputStream {
        rw()
        return FileOutputStream(path)
    }

    override fun exists(path: String): Boolean = File(path).exists()
}
