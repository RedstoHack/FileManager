package file.manager.app

import android.webkit.MimeTypeMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Paths {
    fun join(parent: String, name: String): String =
        if (parent.endsWith("/")) parent + name else "$parent/$name"

    fun parent(path: String): String {
        val p = path.trimEnd('/')
        val i = p.lastIndexOf('/')
        return if (i <= 0) "/" else p.substring(0, i)
    }

    fun name(path: String): String = path.trimEnd('/').substringAfterLast('/')

    fun ext(name: String): String {
        val i = name.lastIndexOf('.')
        return if (i <= 0 || i == name.length - 1) "" else name.substring(i + 1).lowercase(Locale.ROOT)
    }
}

enum class Cat { FOLDER, IMAGE, VIDEO, AUDIO, ARCHIVE, APK, PDF, DOC, SHEET, SLIDES, CODE, OTHER }

object FileTypes {
    private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "avif", "ico")
    private val video = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "ts", "m4v", "flv", "wmv", "mpg", "mpeg")
    private val audio = setOf("mp3", "flac", "wav", "ogg", "m4a", "aac", "opus", "wma", "mid", "amr")
    private val archive = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "jar")
    private val doc = setOf("doc", "docx", "dot", "dotx", "odt", "ott", "rtf", "epub", "txt", "md", "fodt")
    private val sheet = setOf("xls", "xlsx", "xlsm", "xlt", "xltx", "ods", "ots", "fods", "csv")
    private val slides = setOf("ppt", "pptx", "pps", "ppsx", "pot", "potx", "odp", "otp", "fodp", "odg", "otg")
    /** Office / LibreOffice types that Android's MimeTypeMap often does not know. */
    private val officeMimes = mapOf(
        "doc" to "application/msword",
        "dot" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "dotx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
        "xls" to "application/vnd.ms-excel",
        "xlt" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "xlsm" to "application/vnd.ms-excel.sheet.macroEnabled.12",
        "xltx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.template",
        "ppt" to "application/vnd.ms-powerpoint",
        "pps" to "application/vnd.ms-powerpoint",
        "pot" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "ppsx" to "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
        "potx" to "application/vnd.openxmlformats-officedocument.presentationml.template",
        "odt" to "application/vnd.oasis.opendocument.text",
        "ott" to "application/vnd.oasis.opendocument.text-template",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
        "ots" to "application/vnd.oasis.opendocument.spreadsheet-template",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        "otp" to "application/vnd.oasis.opendocument.presentation-template",
        "odg" to "application/vnd.oasis.opendocument.graphics",
        "otg" to "application/vnd.oasis.opendocument.graphics-template",
        "odf" to "application/vnd.oasis.opendocument.formula",
        "rtf" to "application/rtf",
        "csv" to "text/csv",
        "epub" to "application/epub+zip",
    )
    private val code = setOf(
        "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "sh", "c", "h", "cpp", "yml", "yaml",
        "ini", "conf", "cfg", "properties", "prop", "rc", "sql", "gradle", "toml", "csv", "log", "smali", "bat", "lua",
    )
    private val textNames = setOf("build.prop", "hosts", "fstab", "init.rc", "default.prop", "local.prop")

    fun category(item: FileItem): Cat {
        if (item.isDir) return Cat.FOLDER
        val e = Paths.ext(item.name)
        return when {
            e in image -> Cat.IMAGE
            e in video -> Cat.VIDEO
            e in audio -> Cat.AUDIO
            e in archive -> Cat.ARCHIVE
            e == "apk" || e == "apks" || e == "xapk" -> Cat.APK
            e == "pdf" -> Cat.PDF
            e in doc -> Cat.DOC
            e in sheet -> Cat.SHEET
            e in slides -> Cat.SLIDES
            e in code -> Cat.CODE
            else -> Cat.OTHER
        }
    }

    fun isText(name: String): Boolean {
        val e = Paths.ext(name)
        return e == "txt" || e == "md" || e in code || name.lowercase(Locale.ROOT) in textNames
    }

    fun mime(name: String): String {
        val e = Paths.ext(name)
        if (e == "apk") return "application/vnd.android.package-archive"
        officeMimes[e]?.let { return it }
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(e)
            ?: if (isText(name)) "text/plain" else "*/*"
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = -1
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return String.format(Locale.getDefault(), "%.1f %s", v, units[i])
}

object DateFmt {
    private val fmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }

    fun format(ms: Long): String = if (ms <= 0L) "" else fmt.get()!!.format(Date(ms))
}

fun visibleItems(all: List<FileItem>, s: AppSettings, query: String): List<FileItem> {
    var list = if (s.showHidden) all else all.filter { !it.isHidden }
    val q = query.trim()
    if (q.isNotEmpty()) list = list.filter { it.name.contains(q, ignoreCase = true) }
    val byName: Comparator<FileItem> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    val field: Comparator<FileItem> = when (s.sortBy) {
        SortBy.NAME -> byName
        SortBy.SIZE -> compareBy<FileItem> { it.size }.then(byName)
        SortBy.DATE -> compareBy<FileItem> { it.modified }.then(byName)
        SortBy.TYPE -> compareBy<FileItem> { Paths.ext(it.name) }.then(byName)
    }
    var cmp: Comparator<FileItem> = if (s.sortAsc) field else field.reversed()
    if (s.foldersFirst) cmp = compareBy<FileItem> { if (it.isDir) 0 else 1 }.then(cmp)
    return list.sortedWith(cmp)
}
