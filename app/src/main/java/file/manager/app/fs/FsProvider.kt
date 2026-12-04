package file.manager.app.fs

import file.manager.app.FileItem
import java.io.InputStream
import java.io.OutputStream

/** Blocking file-system abstraction. Always call from a background thread. Paths are absolute, "/"-separated. */
interface FsProvider {
    val id: String
    val readOnly: Boolean get() = false

    /** Remote protocols that use one connection for everything cannot read and write the same server at once. */
    val selfCopyNeedsTemp: Boolean get() = false

    fun home(): String = "/"
    fun list(path: String): List<FileItem>
    fun mkdir(path: String)
    fun createFile(path: String)
    fun deleteFile(path: String)
    fun deleteEmptyDir(path: String)
    fun move(item: FileItem, dstPath: String)
    fun input(path: String): InputStream
    fun output(path: String): OutputStream
    fun exists(path: String): Boolean
    fun close() {}

    fun delete(item: FileItem) {
        if (item.isLink || !item.isDir) {
            deleteFile(item.path)
            return
        }
        for (child in list(item.path)) delete(child)
        deleteEmptyDir(item.path)
    }
}
