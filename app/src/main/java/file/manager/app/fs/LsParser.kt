package file.manager.app.fs

import file.manager.app.FileItem
import file.manager.app.Paths
import java.text.SimpleDateFormat
import java.util.Locale

/** Parses `ls -lA` output (toybox format) into file items. Symlinks are flagged, their target type is not resolved. */
object LsParser {
    private val lineRe = Regex(
        """^([\-dlcbpsD][rwxsStT\-]{9})[.+@]?\s+(?:(\d+)\s+)?(\S+)\s+(\S+)\s+(?:(\d+)|\d+,\s*\d+)\s+(\d{4}-\d{2}-\d{2})\s+(\d{2}:\d{2})(?::\d{2})?\s+(.+)$""",
    )

    fun parse(path: String, output: String): List<FileItem> {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val items = ArrayList<FileItem>()
        for (line in output.lineSequence()) {
            val m = lineRe.matchEntire(line.trimEnd()) ?: continue
            val g = m.groupValues
            val perms = g[1]
            var name = g[8]
            val isLink = perms[0] == 'l'
            if (isLink) name = name.substringBefore(" -> ")
            if (name == "." || name == "..") continue
            val dir = perms[0] == 'd'
            val size = g[5].toLongOrNull() ?: 0L
            val time = try {
                df.parse(g[6] + " " + g[7])?.time ?: 0L
            } catch (e: Exception) {
                0L
            }
            items.add(FileItem(name, Paths.join(path, name), dir, if (dir) 0L else size, time, isLink, perms))
        }
        return items
    }
}
