package file.manager.app

import androidx.annotation.StringRes
import file.manager.app.fs.FsProvider
import java.io.File

data class FileItem(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long = 0L,
    val modified: Long = 0L,
    val isLink: Boolean = false,
    val perms: String? = null,
    val denied: Boolean = false,
) {
    val isHidden: Boolean get() = name.startsWith(".")
}

enum class Protocol(val label: String, val defaultPort: Int) {
    FTP("FTP", 21),
    SFTP("SFTP", 22),
    SMB("SMB", 445),
}

data class Connection(
    val id: String,
    val name: String,
    val protocol: Protocol,
    val host: String,
    val port: Int,
    val user: String = "",
    val password: String = "",
    val domain: String = "",
    val path: String = "",
)

enum class PlaceKind { INTERNAL, REMOVABLE, SYSTEM, REMOTE, ARCHIVE }

data class Place(
    val key: String,
    val kind: PlaceKind,
    val title: String,
    val root: String,
    val conn: Connection? = null,
    val archive: File? = null,
    val archivePassword: String? = null,
)

enum class Screen { BROWSER, SETTINGS, NETWORK, SERVERS, EDITOR, IMAGE, PLAYER }

data class Clipboard(val fs: FsProvider, val items: List<FileItem>, val cut: Boolean)

data class OpState(@StringRes val title: Int, val current: String, val bytes: Long)

data class PropsState(
    val item: FileItem,
    val bytes: Long? = null,
    val count: Int? = null,
    val done: Boolean = false,
)

data class EditorState(val fs: FsProvider, val item: FileItem, val text: String, val readOnly: Boolean)

class ConnDialogState(val conn: Connection, val isEdit: Boolean, val allowed: List<Protocol>)

class AppError(@StringRes val res: Int, val args: List<Any> = emptyList()) : Exception()

sealed interface UiEvent {
    class Msg(@StringRes val res: Int, val args: List<Any> = emptyList()) : UiEvent
    class Text(val text: String) : UiEvent
    class OpenFile(val file: File, val mime: String, val mode: OpenMode, val pkg: String? = null) : UiEvent
}

data class Host(
    val ip: String,
    val name: String?,
    val smb: Boolean,
    val sftp: Boolean,
    val ftp: Boolean,
    val sortKey: Long,
)

sealed interface ScanEvent {
    class Progress(val fraction: Float) : ScanEvent
    class Found(val host: Host) : ScanEvent
}

data class LanState(
    val scanning: Boolean = false,
    val done: Boolean = false,
    val progress: Float = 0f,
    val hosts: List<Host> = emptyList(),
    @StringRes val error: Int? = null,
)

enum class OpenMode { VIEW, CHOOSER, SHARE }

enum class ArchiveFormat(val ext: String, val label: String) {
    ZIP("zip", "ZIP"),
    SEVEN_Z("7z", "7z"),
    TAR_GZ("tar.gz", "TAR.GZ"),
    TAR_XZ("tar.xz", "TAR.XZ"),
    TAR_BZ2("tar.bz2", "TAR.BZ2"),
}

enum class ZipLevel { STORE, FAST, NORMAL, MAXIMUM, ULTRA }
enum class ZipEnc { NONE, ZIPCRYPTO, AES128, AES192, AES256 }
enum class SevenMethod { LZMA2, BZIP2, DEFLATE, COPY }

data class ArchiveOptions(
    val format: ArchiveFormat = ArchiveFormat.ZIP,
    val level: ZipLevel = ZipLevel.NORMAL,
    val enc: ZipEnc = ZipEnc.NONE,
    val password: String? = null,
    val sevenMethod: SevenMethod = SevenMethod.LZMA2,
    val deleteSource: Boolean = false,
)

/** Files shown by the built-in image viewer / media player. */
data class MediaState(val files: List<File>, val index: Int, val isImage: Boolean)

/** Asks the user for an archive password (wrong = the previous attempt failed). */
data class PasswordPrompt(
    val item: FileItem,
    val toFolder: Boolean,
    val wrong: Boolean,
    /** Set when the prompt belongs to browsing an archive that is already on disk. */
    val browseFile: File? = null,
)

/** Pending "add to archive" request. */
data class CreateArchiveRequest(val items: List<FileItem>)

/** Disabled = system folder hidden; Normal = read-only system folder via the file API; Superuser(+RW) = through su. */
enum class RootMode { DISABLED, NORMAL, SUPERUSER, SUPERUSER_RW }
