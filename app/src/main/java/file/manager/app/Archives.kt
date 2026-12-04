package file.manager.app

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

/** The archive needs a password (wrong == a password was given but did not work). */
class PasswordRequired(val wrong: Boolean) : IOException("Password required")

object Archives {
    private val tarSuffixes = listOf(".tar.gz", ".tgz", ".tar.bz2", ".tbz2", ".tar.xz", ".txz", ".tar")
    private val singleSuffixes = listOf(".gz", ".bz2", ".xz")

    private fun lower(name: String) = name.lowercase(Locale.ROOT)

    fun isArchive(name: String): Boolean {
        val n = lower(name)
        return n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".rar") ||
            tarSuffixes.any { n.endsWith(it) } || singleSuffixes.any { n.endsWith(it) }
    }

    fun isRar(name: String): Boolean = lower(name).endsWith(".rar")

    /** Archives that can be opened as a folder. */
    fun canBrowse(name: String): Boolean {
        val n = lower(name)
        return n.endsWith(".zip") || n.endsWith(".7z") || tarSuffixes.any { n.endsWith(it) }
    }

    /** File name without the archive extension, used as the default extraction folder. */
    fun baseName(name: String): String {
        val n = lower(name)
        val suffix = (tarSuffixes + singleSuffixes + listOf(".zip", ".7z", ".rar")).firstOrNull { n.endsWith(it) }
        return if (suffix != null) name.substring(0, name.length - suffix.length).ifEmpty { name } else name
    }

    private fun safeTarget(dest: File, entryName: String): File {
        val target = File(dest, entryName)
        val destPath = dest.canonicalPath
        val targetPath = target.canonicalPath
        if (targetPath != destPath && !targetPath.startsWith(destPath + File.separator)) {
            throw IOException("Unsafe path in archive: $entryName") // zip-slip protection
        }
        return target
    }

    private fun pump(i: InputStream, o: FileOutputStream, p: OpProgress) {
        val buf = ByteArray(64 * 1024)
        while (true) {
            if (p.cancelled.get()) throw UserCancelled()
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n)
            p.bytes += n
        }
    }

    private fun looksLikePasswordError(e: Throwable): Boolean {
        val m = (e.message ?: "").lowercase(Locale.ROOT)
        val c = e.javaClass.simpleName.lowercase(Locale.ROOT)
        return "password" in m || "password" in c || "encrypt" in c || "checksum" in m || "crc" in m || "crc" in c
    }

    /** Extracts [src] into the (new) folder [dest]. Throws [PasswordRequired] when a password is needed. */
    fun extract(src: File, dest: File, password: String?, p: OpProgress) {
        dest.mkdirs()
        val n = lower(src.name)
        when {
            n.endsWith(".zip") -> extractZip(src, dest, password, p)
            n.endsWith(".7z") -> extract7z(src, dest, password, p)
            n.endsWith(".rar") -> extractRar(src, dest, password, p)
            tarSuffixes.any { n.endsWith(it) } -> extractTar(src, dest, n, p)
            else -> extractSingle(src, dest, n, p)
        }
    }

    private fun extractZip(src: File, dest: File, password: String?, p: OpProgress) {
        val zip = if (password.isNullOrEmpty()) ZipFile(src) else ZipFile(src, password.toCharArray())
        try {
            if (zip.isEncrypted && password.isNullOrEmpty()) throw PasswordRequired(false)
            for (h in zip.fileHeaders) {
                if (p.cancelled.get()) throw UserCancelled()
                p.current = h.fileName
                zip.extractFile(h, dest.path)
                if (!h.isDirectory) p.bytes += h.uncompressedSize
            }
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD) throw PasswordRequired(true)
            throw e
        } finally {
            zip.close()
        }
    }

    private fun extract7z(src: File, dest: File, password: String?, p: OpProgress) {
        try {
            val sz = if (password.isNullOrEmpty()) SevenZFile(src) else SevenZFile(src, password.toCharArray())
            sz.use { f ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val entry = f.nextEntry ?: break
                    if (p.cancelled.get()) throw UserCancelled()
                    p.current = entry.name
                    val target = safeTarget(dest, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                        continue
                    }
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out ->
                        while (true) {
                            if (p.cancelled.get()) throw UserCancelled()
                            val r = f.read(buf)
                            if (r < 0) break
                            out.write(buf, 0, r)
                            p.bytes += r
                        }
                    }
                }
            }
        } catch (e: PasswordRequiredException) {
            throw PasswordRequired(false)
        } catch (e: UserCancelled) {
            throw e
        } catch (e: IOException) {
            if (!password.isNullOrEmpty() && looksLikePasswordError(e)) throw PasswordRequired(true)
            throw e
        }
    }

    private fun extractRar(src: File, dest: File, password: String?, p: OpProgress) {
        try {
            if (password.isNullOrEmpty()) {
                com.github.junrar.Junrar.extract(src, dest)
            } else {
                com.github.junrar.Junrar.extract(src, dest, password)
            }
        } catch (e: Exception) {
            if (looksLikePasswordError(e)) throw PasswordRequired(!password.isNullOrEmpty())
            throw if (e is IOException) e else IOException(e.message ?: "RAR error", e)
        }
    }

    private fun extractTar(src: File, dest: File, lowerName: String, p: OpProgress) {
        val raw = BufferedInputStream(FileInputStream(src))
        val stream: InputStream = when {
            lowerName.endsWith(".gz") || lowerName.endsWith(".tgz") -> GzipCompressorInputStream(raw)
            lowerName.endsWith(".bz2") || lowerName.endsWith(".tbz2") -> BZip2CompressorInputStream(raw)
            lowerName.endsWith(".xz") || lowerName.endsWith(".txz") -> XZCompressorInputStream(raw)
            else -> raw
        }
        stream.use { s ->
            TarArchiveInputStream(s).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    if (p.cancelled.get()) throw UserCancelled()
                    p.current = entry.name
                    val target = safeTarget(dest, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else if (entry.isFile) {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { out -> pump(tar, out, p) }
                    }
                }
            }
        }
    }

    private fun extractSingle(src: File, dest: File, lowerName: String, p: OpProgress) {
        val raw = BufferedInputStream(FileInputStream(src))
        val stream: InputStream = when {
            lowerName.endsWith(".gz") -> GzipCompressorInputStream(raw)
            lowerName.endsWith(".bz2") -> BZip2CompressorInputStream(raw)
            else -> XZCompressorInputStream(raw)
        }
        val outName = baseName(src.name)
        p.current = outName
        stream.use { s -> FileOutputStream(File(dest, outName)).use { out -> pump(s, out, p) } }
    }

    // ---------- creating ----------

    fun createZip(files: List<File>, out: File, opt: ArchiveOptions, p: OpProgress) {
        val params = ZipParameters()
        if (opt.level == ZipLevel.STORE) {
            params.setCompressionMethod(CompressionMethod.STORE)
        } else {
            params.setCompressionMethod(CompressionMethod.DEFLATE)
            params.setCompressionLevel(
                when (opt.level) {
                    ZipLevel.FAST -> CompressionLevel.FAST
                    ZipLevel.MAXIMUM -> CompressionLevel.MAXIMUM
                    ZipLevel.ULTRA -> CompressionLevel.ULTRA
                    else -> CompressionLevel.NORMAL
                },
            )
        }
        val pwd = opt.password
        val encrypted = opt.enc != ZipEnc.NONE && !pwd.isNullOrEmpty()
        if (encrypted) {
            params.setEncryptFiles(true)
            when (opt.enc) {
                ZipEnc.ZIPCRYPTO -> params.setEncryptionMethod(EncryptionMethod.ZIP_STANDARD)
                ZipEnc.AES128 -> {
                    params.setEncryptionMethod(EncryptionMethod.AES)
                    params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_128)
                }
                ZipEnc.AES192 -> {
                    params.setEncryptionMethod(EncryptionMethod.AES)
                    params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_192)
                }
                else -> {
                    params.setEncryptionMethod(EncryptionMethod.AES)
                    params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256)
                }
            }
        }
        val zip = if (encrypted) ZipFile(out, pwd!!.toCharArray()) else ZipFile(out)
        try {
            for (f in files) {
                if (p.cancelled.get()) throw UserCancelled()
                p.current = f.name
                if (f.isDirectory) zip.addFolder(f, params) else zip.addFile(f, params)
                p.bytes += if (f.isFile) f.length() else 0L
            }
        } finally {
            zip.close()
        }
    }

    fun create7z(files: List<File>, out: File, method: SevenMethod, p: OpProgress) {
        SevenZOutputFile(out).use { sz ->
            sz.setContentCompression(
                when (method) {
                    SevenMethod.LZMA2 -> SevenZMethod.LZMA2
                    SevenMethod.BZIP2 -> SevenZMethod.BZIP2
                    SevenMethod.DEFLATE -> SevenZMethod.DEFLATE
                    SevenMethod.COPY -> SevenZMethod.COPY
                },
            )
            val buf = ByteArray(64 * 1024)
            fun add(f: File, name: String) {
                if (p.cancelled.get()) throw UserCancelled()
                p.current = f.name
                val entry = sz.createArchiveEntry(f, name)
                sz.putArchiveEntry(entry)
                if (f.isFile) {
                    FileInputStream(f).use { i ->
                        while (true) {
                            if (p.cancelled.get()) throw UserCancelled()
                            val r = i.read(buf)
                            if (r < 0) break
                            sz.write(buf, 0, r)
                            p.bytes += r
                        }
                    }
                }
                sz.closeArchiveEntry()
                if (f.isDirectory) f.listFiles()?.forEach { add(it, "$name/${it.name}") }
            }
            for (f in files) add(f, f.name)
            sz.finish()
        }
    }

    fun createTar(files: List<File>, out: File, format: ArchiveFormat, p: OpProgress) {
        val raw = BufferedOutputStream(FileOutputStream(out))
        val comp: OutputStream = when (format) {
            ArchiveFormat.TAR_GZ -> GzipCompressorOutputStream(raw)
            ArchiveFormat.TAR_XZ -> XZCompressorOutputStream(raw)
            else -> BZip2CompressorOutputStream(raw)
        }
        TarArchiveOutputStream(comp).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            val buf = ByteArray(64 * 1024)
            fun add(f: File, name: String) {
                if (p.cancelled.get()) throw UserCancelled()
                p.current = f.name
                tar.putArchiveEntry(TarArchiveEntry(f, name))
                if (f.isFile) {
                    FileInputStream(f).use { i ->
                        while (true) {
                            if (p.cancelled.get()) throw UserCancelled()
                            val r = i.read(buf)
                            if (r < 0) break
                            tar.write(buf, 0, r)
                            p.bytes += r
                        }
                    }
                }
                tar.closeArchiveEntry()
                if (f.isDirectory) f.listFiles()?.forEach { add(it, "$name/${it.name}") }
            }
            for (f in files) add(f, f.name)
            tar.finish()
        }
    }

    fun create(files: List<File>, out: File, opt: ArchiveOptions, p: OpProgress) {
        when (opt.format) {
            ArchiveFormat.ZIP -> createZip(files, out, opt, p)
            ArchiveFormat.SEVEN_Z -> create7z(files, out, opt.sevenMethod, p)
            else -> createTar(files, out, opt.format, p)
        }
    }
}
