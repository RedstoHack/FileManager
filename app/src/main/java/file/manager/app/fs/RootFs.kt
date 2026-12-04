package file.manager.app.fs

import file.manager.app.FileItem
import file.manager.app.Paths
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread

/** File access through `su`. Works on any path, including /data and a remounted /system. */
class RootFs : FsProvider {
    override val id: String = "root"

    private fun run(cmd: String): RootShell.Result {
        val r = RootShell.exec(cmd)
        if (r.code != 0) throw IOException(r.err.trim().ifEmpty { "su: exit code ${r.code}" })
        return r
    }

    override fun list(path: String): List<FileItem> {
        val r = RootShell.exec("ls -lA ${RootShell.q(path)}")
        if (r.code != 0 && r.out.isBlank()) throw IOException(r.err.trim().ifEmpty { "ls failed" })
        val items = LsParser.parse(path, r.out)
        val links = items.filter { it.isLink }.map { it.name }
        if (links.isEmpty()) return items
        val script = "cd ${RootShell.q(path)} && for f in ${links.joinToString(" ") { RootShell.q(it) }}; do [ -d \"\$f\" ] && echo \"\$f\"; done"
        val dirs = RootShell.exec(script).out.lines().filter { it.isNotEmpty() }.toSet()
        return items.map { if (it.isLink && it.name in dirs) it.copy(isDir = true, size = 0L) else it }
    }

    override fun mkdir(path: String) {
        run("mkdir -p ${RootShell.q(path)}")
    }

    override fun createFile(path: String) {
        run("touch ${RootShell.q(path)}")
    }

    override fun deleteFile(path: String) {
        run("rm -f ${RootShell.q(path)}")
    }

    override fun deleteEmptyDir(path: String) {
        run("rmdir ${RootShell.q(path)}")
    }

    override fun delete(item: FileItem) {
        if (item.path == "/" || item.path.isBlank()) throw IOException("Refusing to delete /")
        run("rm -rf ${RootShell.q(item.path)}")
    }

    override fun move(item: FileItem, dstPath: String) {
        run("mv ${RootShell.q(item.path)} ${RootShell.q(dstPath)}")
    }

    override fun exists(path: String): Boolean = RootShell.exec("[ -e ${RootShell.q(path)} ]").code == 0

    override fun input(path: String): InputStream {
        val p = ProcessBuilder("su", "-c", "cat ${RootShell.q(path)}").start()
        try {
            p.outputStream.close()
        } catch (_: IOException) {
        }
        thread(isDaemon = true) { runCatching { p.errorStream.readBytes() } }
        return object : FilterInputStream(p.inputStream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    p.destroy()
                }
            }
        }
    }

    override fun output(path: String): OutputStream {
        val p = ProcessBuilder("su", "-c", "cat > ${RootShell.q(path)}").start()
        thread(isDaemon = true) { runCatching { p.inputStream.readBytes() } }
        thread(isDaemon = true) { runCatching { p.errorStream.readBytes() } }
        return object : FilterOutputStream(p.outputStream) {
            override fun write(b: ByteArray, off: Int, len: Int) {
                out.write(b, off, len)
            }

            override fun close() {
                try {
                    super.close()
                } finally {
                    p.waitFor()
                }
            }
        }
    }
}
