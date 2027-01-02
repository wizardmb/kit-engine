package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Sheets in files of [folder], which must hold nothing else. When they take more than [limitBytes],
 * those unused for the longest time are deleted.
 *
 * Sheets of another [version] are never read, so it must change whenever any art may look different.
 * By default that is any change of the code, see [codeVersion].
 */
class FileSheetStore(
    private val folder: File,
    private val limitBytes: Long = 512L * 1024 * 1024,
    version: String? = null
) : SheetStore {

    // Hashing takes a moment, so it waits for the first sheet, which is asked for in the background.
    private val version by lazy { version ?: codeVersion() }

    // One thread with low priority: saving must not slow down the drawing of other sheets.
    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sheet-store").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }
    private val pendingBytes = AtomicLong()

    // Used by the writer thread only. Negative until the folder is measured.
    private var storedBytes = -1L

    override fun read(key: String): ImageBitmap? {
        val file = fileOf(key)
        return try {
            if (!file.isFile) return null
            decode(file).also { file.setLastModified(System.currentTimeMillis()) }
        } catch (_: IOException) {
            null
        } catch (_: DataFormatException) {
            null
        }
    }

    override fun write(key: String, sheet: ImageBitmap) {
        val bytes = 4L * sheet.width * sheet.height
        // Waiting sheets take memory. A skipped one is saved the next time it is drawn.
        if (pendingBytes.addAndGet(bytes) > MAX_PENDING) {
            pendingBytes.addAndGet(-bytes)
            return
        }
        writer.execute {
            try {
                save(fileOf(key), sheet)
            } catch (_: IOException) {
                // For example, the disk is full. The game works without the store too.
            } finally {
                pendingBytes.addAndGet(-bytes)
            }
        }
    }

    /** Waits until everything given to [write] is saved. */
    internal fun flush() {
        writer.submit {}.get(1, TimeUnit.MINUTES)
    }

    private fun fileOf(key: String) = File(folder, hash("$version/$key") + EXTENSION)

    private fun save(file: File, sheet: ImageBitmap) {
        val pixels = sheet.asSkiaBitmap().readPixels(infoOf(sheet.width, sheet.height)) ?: return
        folder.mkdirs()
        val temporary = File.createTempFile("sheet", TEMPORARY, folder)
        try {
            val deflater = Deflater(Deflater.BEST_SPEED)
            val packed = ByteArray(pixels.size + pixels.size / 1000 + 64)
            val size = try {
                deflater.setInput(pixels)
                deflater.finish()
                deflater.deflate(packed)
            } finally {
                deflater.end()
            }
            DataOutputStream(temporary.outputStream().buffered()).use {
                it.writeInt(MAGIC)
                it.writeInt(sheet.width)
                it.writeInt(sheet.height)
                it.writeInt(size)
                it.writeLong(checksum(packed, size))
                it.write(packed, 0, size)
            }
            // Only whole files get the final name, even if the game is closed now.
            val replaced = file.length()
            Files.move(temporary.toPath(), file.toPath(), REPLACE_EXISTING)
            if (storedBytes >= 0) storedBytes += file.length() - replaced
        } finally {
            temporary.delete()
        }
        if (storedBytes < 0 || storedBytes > limitBytes) shrink()
    }

    private fun decode(file: File): ImageBitmap? = DataInputStream(file.inputStream().buffered()).use {
        if (it.readInt() != MAGIC) return null
        val width = it.readInt()
        val height = it.readInt()
        val size = it.readInt()
        val checksum = it.readLong()
        if (width !in 1..MAX_SIDE || height !in 1..MAX_SIDE || size.toLong() != file.length() - HEADER) return null
        val packed = it.readNBytes(size)
        if (packed.size != size || checksum(packed, size) != checksum) return null
        val pixels = ByteArray(4 * width * height)
        val inflater = Inflater()
        try {
            inflater.setInput(packed)
            if (inflater.inflate(pixels) != pixels.size) return null
        } finally {
            inflater.end()
        }
        val bitmap = Bitmap()
        if (!bitmap.installPixels(infoOf(width, height), pixels, 4 * width)) return null
        bitmap.asComposeImageBitmap()
    }

    /** Deletes the oldest files until a tenth of the limit is free, and what an interrupted launch left. */
    private fun shrink() {
        val files = folder.listFiles().orEmpty()
        val dayAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        for (file in files) if (file.name.endsWith(TEMPORARY) && file.lastModified() < dayAgo) file.delete()
        val sheets = files.filter { it.name.endsWith(EXTENSION) }.map { Triple(it, it.lastModified(), it.length()) }
        storedBytes = sheets.sumOf { it.third }
        if (storedBytes <= limitBytes) return
        for ([file, _, size] in sheets.sortedBy { it.second }) {
            if (storedBytes <= limitBytes / 10 * 9) break
            if (file.delete()) storedBytes -= size
        }
    }

    companion object {
        private const val EXTENSION = ".sheet"
        private const val TEMPORARY = ".tmp"
        private const val MAGIC = 0x4B695431
        private const val HEADER = 24L
        private const val MAX_SIDE = 32768
        private const val MAX_PENDING = 128L * 1024 * 1024

        private fun infoOf(width: Int, height: Int) = ImageInfo.makeN32Premul(width, height)

        private fun checksum(bytes: ByteArray, size: Int) = CRC32().apply { update(bytes, 0, size) }.value

        private fun hash(text: String) =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(16).joinToString("") { "%02x".format(it) }

        /**
         * Changes with any class or library of the program. It looks at names, sizes and dates, not at the contents.
         * Resources in folders do not count, so art that reads them needs a version of its own.
         */
        fun codeVersion(classPath: String = System.getProperty("java.class.path").orEmpty()): String {
            val text = StringBuilder()
            for (entry in classPath.split(File.pathSeparatorChar).filter { it.isNotEmpty() }) {
                val root = File(entry)
                val files = if (root.isDirectory) root.walk().filter { it.extension == "class" }.sortedBy { it.path } else sequenceOf(root)
                for (file in files) text.append(file.path).append('|').append(file.length()).append('|').append(file.lastModified()).append('\n')
            }
            return hash(text.toString())
        }
    }
}
