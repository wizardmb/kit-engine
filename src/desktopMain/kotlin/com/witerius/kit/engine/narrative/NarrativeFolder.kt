package com.witerius.kit.engine.narrative

import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The narrative in a folder on disk, usually among the sources of the game.
 * Paths of pictures start from the folder [pictures].
 */
class NarrativeFolder(root: File, private val pictures: File = root) : NarrativeFiles {

    private val root: Path = root.toPath().toAbsolutePath().normalize()

    override fun read(path: String): ByteArray? = try {
        Files.readAllBytes(resolve(path))
    } catch (_: NoSuchFileException) {
        null
    }

    override fun write(path: String, bytes: ByteArray) {
        val target = resolve(path)
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, "kit", ".tmp")
        try {
            Files.write(temporary, bytes)
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    override fun delete(path: String) {
        val target = resolve(path)
        check(target.toFile().deleteRecursively()) { "Cannot delete $target" }
        // Folders that became empty go too. Others are not deleted by this call.
        var parent = target.parent
        while (parent != root && parent.toFile().delete()) parent = parent.parent
    }

    override fun move(from: String, to: String) {
        val source = resolve(from)
        val target = resolve(to)
        if (source == target && source.toString() != target.toString()) {
            // Only the case changes. To Windows it is the same file, and a direct move does nothing.
            val between = source.resolveSibling("${source.fileName}.renaming")
            Files.move(source, between)
            try {
                Files.move(between, target)
            } catch (e: Exception) {
                Files.move(between, source)
                throw e
            }
        } else Files.move(source, target)
    }

    override fun list(path: String): List<String> = resolve(path).toFile().list().orEmpty().sorted()

    override fun readPicture(path: String): ByteArray? = pictureFile(path).takeIf { it.isFile }?.readBytes()

    /** A picture outside [pictures] would be lost to the game and to other computers, so it is copied. */
    override fun importPicture(path: String): String {
        val file = pictureFile(path)
        val kept = shortPath(file, pictures)
        if (!File(kept).isAbsolute) return kept
        if (!file.isFile) throw FileNotFoundException("$path: there is no such file")
        val bytes = file.readBytes()
        var copy = "images/${file.name}"
        var number = 2
        while (true) {
            val taken = read(copy) ?: break
            if (taken.contentEquals(bytes)) return pictureInside(copy)
            copy = "images/${file.nameWithoutExtension}-${number++}.${file.extension}"
        }
        write(copy, bytes)
        return pictureInside(copy)
    }

    override fun pictureInside(path: String): String = shortPath(resolve(path).toFile(), pictures)

    /** Quotes come from "Copy as path" of Windows. */
    private fun pictureFile(path: String): File = pictures.absoluteFile.resolve(path.trim().trim('"'))

    /** Only computes the path. Asking the disk for the canonical one makes reading thousands of cards much slower. */
    private fun resolve(path: String): Path {
        val file = root.resolve(path).normalize()
        require(file != root && file.startsWith(root)) { "$path is outside the narrative folder" }
        return file
    }

    internal companion object {
        /** The path from [folder] if [file] is inside it, otherwise the whole one. */
        fun shortPath(file: File, folder: File): String {
            val target = file.absoluteFile.normalize()
            val base = folder.absoluteFile.normalize()
            return (if (target.startsWith(base)) target.relativeTo(base) else target).invariantSeparatorsPath
        }
    }
}
