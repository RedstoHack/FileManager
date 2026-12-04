package file.manager.app.fs

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import file.manager.app.Connection
import file.manager.app.FileItem
import file.manager.app.Paths
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class FtpFs(private val c: Connection) : FsProvider {
    override val id: String = "conn-" + c.id
    override val selfCopyNeedsTemp: Boolean = true

    private val lock = Any()
    private var client: FTPClient? = null

    private fun ftp(): FTPClient {
        val cur = client
        if (cur != null && cur.isConnected) {
            val alive = try {
                cur.sendNoOp()
            } catch (e: Exception) {
                false
            }
            if (alive) return cur
        }
        closeQuietly()
        val f = FTPClient()
        f.setConnectTimeout(15000)
        f.setDefaultTimeout(30000)
        f.setControlEncoding("UTF-8")
        f.connect(c.host, c.port)
        val anonymous = c.user.isBlank()
        val ok = f.login(if (anonymous) "anonymous" else c.user, if (anonymous) "anonymous@" else c.password)
        if (!ok) {
            try {
                f.disconnect()
            } catch (_: Exception) {
            }
            throw IOException("FTP login failed")
        }
        f.enterLocalPassiveMode()
        f.setFileType(FTP.BINARY_FILE_TYPE)
        f.setSoTimeout(30000)
        client = f
        return f
    }

    private fun closeQuietly() {
        try {
            client?.logout()
        } catch (_: Exception) {
        }
        try {
            client?.disconnect()
        } catch (_: Exception) {
        }
        client = null
    }

    override fun home(): String = synchronized(lock) { ftp().printWorkingDirectory() ?: "/" }

    override fun list(path: String): List<FileItem> = synchronized(lock) {
        val f = ftp()
        if (!f.changeWorkingDirectory(path)) throw IOException("Cannot open: $path")
        val out = ArrayList<FileItem>()
        for (x in f.listFiles()) {
            if (x == null) continue
            val name = x.name ?: continue
            if (name == "." || name == "..") continue
            val full = Paths.join(path, name)
            var dir = x.isDirectory
            if (x.isSymbolicLink) dir = f.changeWorkingDirectory(full)
            out.add(
                FileItem(
                    name = name,
                    path = full,
                    isDir = dir,
                    size = if (dir) 0L else x.size,
                    modified = x.timestamp?.timeInMillis ?: 0L,
                    isLink = x.isSymbolicLink,
                ),
            )
        }
        out
    }

    private fun check(ok: Boolean, what: String) {
        if (!ok) throw IOException("FTP: $what failed")
    }

    override fun mkdir(path: String) = synchronized(lock) { check(ftp().makeDirectory(path), "mkdir") }

    override fun createFile(path: String) =
        synchronized(lock) { check(ftp().storeFile(path, ByteArrayInputStream(ByteArray(0))), "create") }

    override fun deleteFile(path: String) = synchronized(lock) { check(ftp().deleteFile(path), "delete") }

    override fun deleteEmptyDir(path: String) = synchronized(lock) { check(ftp().removeDirectory(path), "rmdir") }

    override fun move(item: FileItem, dstPath: String) =
        synchronized(lock) { check(ftp().rename(item.path, dstPath), "rename") }

    override fun input(path: String): InputStream = synchronized(lock) {
        val f = ftp()
        val s = f.retrieveFileStream(path) ?: throw IOException("FTP: cannot read ${f.replyString}")
        object : FilterInputStream(s) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    synchronized(lock) {
                        try {
                            f.completePendingCommand()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    override fun output(path: String): OutputStream = synchronized(lock) {
        val f = ftp()
        val s = f.storeFileStream(path) ?: throw IOException("FTP: cannot write ${f.replyString}")
        object : FilterOutputStream(s) {
            override fun write(b: ByteArray, off: Int, len: Int) {
                out.write(b, off, len)
            }

            override fun close() {
                try {
                    super.close()
                } finally {
                    synchronized(lock) {
                        try {
                            f.completePendingCommand()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    override fun exists(path: String): Boolean = synchronized(lock) {
        try {
            val f = ftp()
            f.changeWorkingDirectory(path) || f.listFiles(path).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    override fun close() = synchronized(lock) { closeQuietly() }
}
