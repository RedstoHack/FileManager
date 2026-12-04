package file.manager.app.fs

import java.io.IOException
import kotlin.concurrent.thread

object RootShell {
    class Result(val code: Int, val out: String, val err: String)

    fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** Runs [cmd] through `su` (asRoot) or through the plain app shell. */
    fun exec(cmd: String, asRoot: Boolean = true): Result {
        val p = ProcessBuilder(if (asRoot) "su" else "sh", "-c", cmd).start()
        val out = StringBuilder()
        val err = StringBuilder()
        val t1 = thread(isDaemon = true) { out.append(p.inputStream.bufferedReader(Charsets.UTF_8).readText()) }
        val t2 = thread(isDaemon = true) { err.append(p.errorStream.bufferedReader(Charsets.UTF_8).readText()) }
        try {
            p.outputStream.close()
        } catch (_: IOException) {
        }
        val code = p.waitFor()
        t1.join()
        t2.join()
        return Result(code, out.toString(), err.toString())
    }

    fun isAvailable(): Boolean = try {
        val r = exec("id")
        r.code == 0 && r.out.contains("uid=0")
    } catch (e: Exception) {
        false
    }
}
