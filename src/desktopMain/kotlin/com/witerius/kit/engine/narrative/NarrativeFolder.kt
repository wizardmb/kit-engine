package com.witerius.kit.engine.narrative

import java.io.File
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** The narrative in a folder on disk, usually among the sources of the game. */
class NarrativeFolder(root: File) : NarrativeFiles {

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
    }

    /** Only computes the path. Asking the disk for the canonical one makes reading thousands of cards much slower. */
    private fun resolve(path: String): Path {
        val file = root.resolve(path).normalize()
        require(file != root && file.startsWith(root)) { "$path is outside the narrative folder" }
        return file
    }
}
