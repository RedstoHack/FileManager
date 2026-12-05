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
    "system", "system_ext", "vendor", "product", "odm", "vendor_dlkm", "odm_dlkm", "system_dlkm", "apex", "etc",
    "bin", "lib", "mnt", "storage", "sdcard", "data", "cache", "oem", "metadata", "proc", "sys", "dev",
    "config", "acct", "linkerconfig", "mi_ext", "my_product", "my_region", "my_stock",
)

class LocalFs(override val readOnly: Boolean = false) : FsProvider {
    override val id: String = if (readOnly) "local-ro" else "local"

    private fun rw() {
        if (readOnly) throw IOException("Read-only")
    }

    private fun listViaFileApi(path: String): List<FileItem>? =
        File(path).listFiles()?.map { f ->
            val dir = f.isDirectory
            FileItem(f.name, f.absolutePath, dir, if (dir) 0L else f.length(), f.lastModified(), denied = dir && !f.canRead())
        }

    /** Some ROMs refuse File.listFiles() but still allow the app shell to run `ls`. */
    private fun listViaShell(path: String): List<FileItem>? = try {
        val r = RootShell.exec("ls -lA ${RootShell.q(path)}", asRoot = false)
        LsParser.parse(path, r.out)
            .map { if (it.isLink) it.copy(isDir = File(it.path).isDirectory) else it }
            .takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    override fun list(path: String): List<FileItem> {
        val found = listViaFileApi(path) ?: listViaShell(path)
        if (path != "/") return found ?: throw AccessDenied(path)

        // The root "/" is often not listable for normal apps (SELinux). File managers that "open the root folder"
        // without root therefore probe the well-known top-level folders one by one - so do we.
        val base = found ?: emptyList()
        val have = base.map { it.name }.toSet()
        val extra = ROOT_DIRS.filter { it !in have }.mapNotNull { name ->
            val f = File("/$name")
            if (f.isDirectory && f.canRead()) FileItem(name, "/$name", true, 0L, f.lastModified()) else null
        }
        val merged = base + extra
        if (merged.isEmpty()) throw AccessDenied(path)
        return merged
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
