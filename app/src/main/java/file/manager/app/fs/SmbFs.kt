package file.manager.app.fs

import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import file.manager.app.Connection
import file.manager.app.FileItem
import file.manager.app.Paths
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties

/** SMB / CIFS (Windows shares, Samba, NAS). Path "/" lists shares, "/share/dir" is inside a share. */
class SmbFs(private val c: Connection) : FsProvider {
    override val id: String = "conn-" + c.id

    private val ctx: CIFSContext by lazy {
        val props = Properties()
        props.setProperty("jcifs.smb.client.connTimeout", "10000")
        props.setProperty("jcifs.smb.client.responseTimeout", "20000")
        props.setProperty("jcifs.smb.client.soTimeout", "30000")
        val base = BaseContext(PropertyConfiguration(props))
        if (c.user.isBlank()) {
            base.withCredentials(NtlmPasswordAuthenticator(null, "GUEST", ""))
        } else {
            base.withCredentials(NtlmPasswordAuthenticator(c.domain.ifBlank { null }, c.user, c.password))
        }
    }

    private fun url(path: String, dir: Boolean): String {
        val p = path.trim('/')
        val base = "smb://${c.host}${if (c.port != 445) ":${c.port}" else ""}/"
        return if (p.isEmpty()) base else base + p + (if (dir) "/" else "")
    }

    private fun file(path: String, dir: Boolean) = SmbFile(url(path, dir), ctx)

    override fun list(path: String): List<FileItem> {
        val atRoot = path.trim('/').isEmpty()
        val out = ArrayList<FileItem>()
        for (f in file(path, true).listFiles()) {
            val name = f.name.trimEnd('/')
            if (atRoot && name.endsWith("$")) continue // hide admin shares (IPC$, C$ ...)
            val dir = f.isDirectory
            out.add(FileItem(name, Paths.join(path, name), dir, if (dir) 0L else f.length(), f.lastModified()))
        }
        return out
    }

    override fun mkdir(path: String) {
        file(path, true).mkdir()
    }

    override fun createFile(path: String) {
        file(path, false).createNewFile()
    }

    override fun deleteFile(path: String) {
        file(path, false).delete()
    }

    override fun deleteEmptyDir(path: String) {
        file(path, true).delete()
    }

    override fun delete(item: FileItem) {
        file(item.path, item.isDir).delete()
    }

    override fun move(item: FileItem, dstPath: String) {
        file(item.path, item.isDir).renameTo(file(dstPath, item.isDir))
    }

    override fun input(path: String): InputStream = file(path, false).inputStream

    override fun output(path: String): OutputStream = file(path, false).outputStream

    override fun exists(path: String): Boolean = try {
        file(path, false).exists() || file(path, true).exists()
    } catch (e: IOException) {
        false
    }

    override fun close() {
        try {
            ctx.close()
        } catch (_: Exception) {
        }
    }
}
