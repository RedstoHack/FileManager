package file.manager.app.fs

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import file.manager.app.Connection
import file.manager.app.FileItem
import file.manager.app.Paths
import java.io.InputStream
import java.io.OutputStream

class SftpFs(private val c: Connection) : FsProvider {
    override val id: String = "conn-" + c.id
    override val selfCopyNeedsTemp: Boolean = true

    private val lock = Any()
    private var session: Session? = null
    private var channel: ChannelSftp? = null

    private fun sftp(): ChannelSftp {
        val cur = channel
        if (cur != null && cur.isConnected && session?.isConnected == true) return cur
        closeQuietly()
        val s = JSch().getSession(c.user, c.host, c.port)
        s.setPassword(c.password)
        s.setConfig("StrictHostKeyChecking", "no")
        s.setConfig("PreferredAuthentications", "password,keyboard-interactive")
        s.connect(15000)
        val ch = s.openChannel("sftp") as ChannelSftp
        ch.connect(15000)
        session = s
        channel = ch
        return ch
    }

    private fun closeQuietly() {
        try {
            channel?.disconnect()
        } catch (_: Exception) {
        }
        try {
            session?.disconnect()
        } catch (_: Exception) {
        }
        channel = null
        session = null
    }

    override fun home(): String = synchronized(lock) { sftp().pwd() }

    override fun list(path: String): List<FileItem> = synchronized(lock) {
        val s = sftp()
        val v = s.ls(path)
        val out = ArrayList<FileItem>()
        for (o in v) {
            val e = o as ChannelSftp.LsEntry
            val name = e.getFilename()
            if (name == "." || name == "..") continue
            val a = e.getAttrs()
            val full = Paths.join(path, name)
            var dir = a.isDir()
            if (a.isLink()) {
                dir = try {
                    s.stat(full).isDir()
                } catch (ex: Exception) {
                    false
                }
            }
            out.add(
                FileItem(
                    name = name,
                    path = full,
                    isDir = dir,
                    size = if (dir) 0L else a.getSize(),
                    modified = a.getMTime() * 1000L,
                    isLink = a.isLink(),
                    perms = a.getPermissionsString(),
                ),
            )
        }
        out
    }

    override fun mkdir(path: String) = synchronized(lock) { sftp().mkdir(path) }

    override fun createFile(path: String) = synchronized(lock) { sftp().put(path).close() }

    override fun deleteFile(path: String) = synchronized(lock) { sftp().rm(path) }

    override fun deleteEmptyDir(path: String) = synchronized(lock) { sftp().rmdir(path) }

    override fun move(item: FileItem, dstPath: String) = synchronized(lock) { sftp().rename(item.path, dstPath) }

    override fun input(path: String): InputStream = synchronized(lock) { sftp().get(path) }

    override fun output(path: String): OutputStream = synchronized(lock) { sftp().put(path) }

    override fun exists(path: String): Boolean = synchronized(lock) {
        try {
            sftp().stat(path)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun close() = synchronized(lock) { closeQuietly() }
}
