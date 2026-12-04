package file.manager.app.fs

import file.manager.app.FileItem
import file.manager.app.Paths
import file.manager.app.PasswordRequired
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

/**
 * Read-only view of an archive as a folder tree (ZIP, 7z, TAR, TAR.GZ/BZ2/XZ).
 * Paths look like "/folder/file.txt". The index is built lazily on the first list() call.
 */
class ArchiveFs(private val file: File, private val password: String?) : FsProvider {
    override val id: String = "arc-" + file.absolutePath
    override val readOnly: Boolean = true

    private class Entry(val rawName: String, val isDir: Boolean, val size: Long, val time: Long)

    private val lowerName = file.name.lowercase(Locale.ROOT)
    private val isZip = lowerName.endsWith(".zip")
    private val is7z = lowerName.endsWith(".7z")

    private var zip: ZipFile? = null

    /** directory path -> children */
    private val index: Map<String, List<FileItem>> by lazy { buildIndex() }
    private val rawByPath = HashMap<String, Entry>()

    private fun norm(name: String): String = "/" + name.replace('\\', '/').trim('/')

    private fun buildIndex(): Map<String, List<FileItem>> {
        val entries = ArrayList<Entry>()
        when {
            isZip -> readZip(entries)
            is7z -> read7z(entries)
            else -> readTar(entries)
        }
        val dirs = HashMap<String, MutableMap<String, FileItem>>()
        dirs["/"] = LinkedHashMap()
        for (e in entries) {
            val full = norm(e.rawName)
            if (full == "/") continue
            // make sure all parent folders exist
            var parent = "/"
            val parts = full.trim('/').split('/')
            for ((i, part) in parts.withIndex()) {
                val path = if (parent == "/") "/$part" else "$parent/$part"
                val last = i == parts.lastIndex
                val isDir = !last || e.isDir
                val children = dirs.getOrPut(parent) { LinkedHashMap() }
                if (isDir) {
                    dirs.getOrPut(path) { LinkedHashMap() }
                    if (!children.containsKey(path)) children[path] = FileItem(part, path, true, 0L, if (last) e.time else 0L)
                } else {
                    children[path] = FileItem(part, path, false, e.size, e.time)
                    rawByPath[path] = e
                }
                parent = path
            }
        }
        return dirs.mapValues { it.value.values.toList() }
    }

    private fun readZip(out: MutableList<Entry>) {
        val z = if (password.isNullOrEmpty()) ZipFile(file) else ZipFile(file, password.toCharArray())
        if (z.isEncrypted && password.isNullOrEmpty()) throw PasswordRequired(false)
        zip = z
        for (h in z.fileHeaders) {
            out.add(Entry(h.fileName, h.isDirectory, h.uncompressedSize, h.lastModifiedTimeEpoch))
        }
    }

    private fun open7z(): SevenZFile = try {
        if (password.isNullOrEmpty()) SevenZFile(file) else SevenZFile(file, password.toCharArray())
    } catch (e: PasswordRequiredException) {
        throw PasswordRequired(false)
    }

    private fun read7z(out: MutableList<Entry>) {
        open7z().use { sz ->
            while (true) {
                val e = sz.nextEntry ?: break
                out.add(Entry(e.name, e.isDirectory, e.size, if (e.hasLastModifiedDate) e.lastModifiedDate.time else 0L))
            }
        }
    }

    private fun openTar(): TarArchiveInputStream {
        val raw = BufferedInputStream(FileInputStream(file))
        val s: InputStream = when {
            lowerName.endsWith(".gz") || lowerName.endsWith(".tgz") -> GzipCompressorInputStream(raw)
            lowerName.endsWith(".bz2") || lowerName.endsWith(".tbz2") -> BZip2CompressorInputStream(raw)
            lowerName.endsWith(".xz") || lowerName.endsWith(".txz") -> XZCompressorInputStream(raw)
            else -> raw
        }
        return TarArchiveInputStream(s)
    }

    private fun readTar(out: MutableList<Entry>) {
        openTar().use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                out.add(Entry(e.name, e.isDirectory, e.size, e.lastModifiedDate.time))
            }
        }
    }

    override fun list(path: String): List<FileItem> {
        val key = if (path.trim('/').isEmpty()) "/" else "/" + path.trim('/')
        return index[key] ?: throw IOException("Cannot read: $path")
    }

    override fun input(path: String): InputStream {
        index // make sure the index exists
        val key = "/" + path.trim('/')
        val entry = rawByPath[key] ?: throw IOException("Not found: $path")
        return when {
            isZip -> {
                val z = zip ?: throw IOException("Archive is closed")
                val header = z.getFileHeader(entry.rawName) ?: throw IOException("Not found: $path")
                try {
                    z.getInputStream(header)
                } catch (e: ZipException) {
                    if (e.type == ZipException.Type.WRONG_PASSWORD) throw PasswordRequired(true)
                    throw e
                }
            }
            is7z -> {
                val sz = open7z()
                try {
                    while (true) {
                        val e = sz.nextEntry ?: throw IOException("Not found: $path")
                        if (e.name == entry.rawName) break
                    }
                } catch (ex: IOException) {
                    sz.close()
                    throw ex
                }
                object : InputStream() {
                    override fun read(): Int {
                        val b = ByteArray(1)
                        val n = sz.read(b, 0, 1)
                        return if (n <= 0) -1 else b[0].toInt() and 0xFF
                    }

                    override fun read(b: ByteArray, off: Int, len: Int): Int = sz.read(b, off, len)

                    override fun close() {
                        sz.close()
                    }
                }
            }
            else -> {
                val tar = openTar()
                try {
                    while (true) {
                        val e = tar.nextEntry ?: throw IOException("Not found: $path")
                        if (e.name == entry.rawName) break
                    }
                } catch (ex: IOException) {
                    tar.close()
                    throw ex
                }
                tar
            }
        }
    }

    private fun ro(): Nothing = throw IOException("Archives are read-only")

    override fun mkdir(path: String) = ro()
    override fun createFile(path: String) = ro()
    override fun deleteFile(path: String) = ro()
    override fun deleteEmptyDir(path: String) = ro()
    override fun move(item: FileItem, dstPath: String) = ro()
    override fun output(path: String): OutputStream = ro()
    override fun exists(path: String): Boolean = false

    override fun close() {
        try {
            zip?.close()
        } catch (_: Exception) {
        }
        zip = null
    }
}
