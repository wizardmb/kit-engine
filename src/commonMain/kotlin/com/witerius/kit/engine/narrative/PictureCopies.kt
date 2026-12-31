package com.witerius.kit.engine.narrative

/**
 * Copies of pictures that the game cannot reach where they are. Every entry has its own copies in its own folder:
 * `characters/<name>_<id>/character_<name>_<id>.png`, with a code at the end if the picture is for one language.
 * Only these copies are ever deleted. Originals and pictures of the game stay where they are.
 */
internal class PictureCopies(private val files: NarrativeFiles) {

    /** The entry with the paths to keep. If it could not be saved after all, [undo] brings the files back. */
    class Imported(val entry: NarrativeEntryData, private val undoing: List<() -> Unit>) {
        fun undo() = undoing.asReversed().forEach { it() }
    }

    private class Source(val bytes: ByteArray, val extension: String)

    /**
     * Copies what has to be copied and changes nothing else. [old] is the entry as it is saved now.
     * The name in the first of [languages] that has one goes to the names of the files.
     */
    fun import(kind: NarrativeKind, entry: NarrativeEntryData, old: NarrativeEntryData?, languages: List<String>): Imported {
        val slots = slots(entry)
        val name = folderName(kind, entry, languages)
        // Everything is read before anything is written, because one copy may take the place of another.
        val sources = HashMap<String?, Source>()
        val paths = HashMap<String?, String>()
        for ([code, typed] in slots) {
            if (typed.isBlank() || NarrativeArt.idOf(typed) != null) {
                paths[code] = typed.trim()
                continue
            }
            val path = files.picturePath(typed)
            val inside = path?.let(::insideOf)
            val isCopy = inside != null && inside.substringBefore('/') in FOLDERS
            if (path != null && (!isCopy || inside.startsWith("${kind.folder}/$name/${fileName(kind, name, code)}."))) {
                paths[code] = path
                continue
            }
            val bytes = files.readPicture(typed)
            when {
                bytes != null -> sources[code] = Source(bytes, (path ?: typed).trim().trim('"').extension())
                // The copy is gone. It is not a reason to refuse the rest of the changes.
                path != null -> paths[code] = path
                else -> throw NarrativeFormatException("$typed: there is no such file")
            }
        }
        val undoing = ArrayList<() -> Unit>()
        try {
            val replaceable = old?.let { slots(it).values }.orEmpty().filterTo(HashSet()) { isOwn(kind, entry.id, it) } - paths.values.toSet()
            for ([code, source] in sources) paths[code] = write("${kind.folder}/$name/${fileName(kind, name, code)}", source, replaceable, undoing)
        } catch (e: Throwable) {
            undoing.asReversed().forEach { it() }
            throw e
        }
        val data = entry.copy(
            picture = paths.getValue(null), texts = entry.texts.mapValues { [code, text] -> if (text.picture == null) text else text.copy(picture = paths[code]) }
        )
        return Imported(data, undoing)
    }

    private fun write(base: String, source: Source, replaceable: Set<String>, undoing: MutableList<() -> Unit>): String {
        var number = 1
        while (true) {
            val target = base + (if (number == 1) "" else "-$number") + source.extension
            val path = files.pictureInside(target)
            val present = files.read(target)
            if (present != null && present.contentEquals(source.bytes)) return path
            if (present == null || path in replaceable) {
                undoing += { if (present == null) files.delete(target) else files.write(target, present) }
                files.write(target, source.bytes)
                return path
            }
            number++
        }
    }

    /** Deletes the copies that [old] had and that nothing in [catalog] uses any more. */
    fun deleteUnused(kind: NarrativeKind, old: NarrativeEntryData, catalog: NarrativeCatalogData) {
        // Windows may show the same file under a name in another case.
        val used = references(catalog).mapTo(HashSet()) { it.lowercase() }
        for (path in slots(old).values.toSet()) {
            if (path.lowercase() !in used && isOwn(kind, old.id, path)) files.delete(checkNotNull(insideOf(path)))
        }
    }

    /** Copies used to lie together in `images`. Moves them to the entries. The files that no entry uses stay. */
    fun adoptOld(catalog: NarrativeCatalogData, languages: List<String>, save: (NarrativeCatalogData) -> Unit): NarrativeCatalogData {
        fun isOld(path: String) = insideOf(path)?.startsWith("$OLD_FOLDER/") == true && files.readPicture(path) != null
        val old = references(catalog).filter(::isOld).toSet()
        if (old.isEmpty()) return catalog
        val imported = ArrayList<Imported>()
        val updated = try {
            NarrativeKind.entries.fold(catalog) { data, kind ->
                data.with(kind, data.entries(kind).map { entry ->
                    if (slots(entry).values.none { it in old }) entry
                    else import(kind, entry, entry, languages).also(imported::add).entry
                })
            }.also(save)
        } catch (e: Throwable) {
            imported.asReversed().forEach { it.undo() }
            throw e
        }
        val used = references(updated).toSet()
        for (path in old - used) files.delete(checkNotNull(insideOf(path)))
        return updated
    }

    /** All pictures of the entry by languages. The common one is under null. */
    private fun slots(entry: NarrativeEntryData): Map<String?, String> =
        mapOf<String?, String>(null to entry.picture) + entry.texts.mapNotNull { [code, text] -> text.picture?.let { code to it } }

    private fun references(catalog: NarrativeCatalogData): List<String> =
        NarrativeKind.entries.flatMap { kind -> catalog.entries(kind).flatMap { slots(it).values } }

    private fun folderName(kind: NarrativeKind, entry: NarrativeEntryData, languages: List<String>): String {
        val title = (languages + entry.texts.keys).firstNotNullOfOrNull { code -> entry.texts[code]?.name?.takeIf { it.isNotBlank() } }
        val name = NarrativeStore.nameOf(entry.id, title.orEmpty())
        // A folder that differs only in case is the same one to Windows, but not to the packed game.
        return files.list(kind.folder).find { it.equals(name, ignoreCase = true) } ?: name
    }

    private fun fileName(kind: NarrativeKind, name: String, code: String?) = "${kind.prefix}_$name" + if (code == null) "" else "_$code"

    /** Whether the editor has made this copy for the entry [id]. */
    private fun isOwn(kind: NarrativeKind, id: String, path: String): Boolean {
        val parts = insideOf(path)?.split('/') ?: return false
        if (parts.size != 3 || parts[0] != kind.folder || !NarrativeStore.isNameOf(id, parts[1])) return false
        val rest = parts[2].removePrefix("${kind.prefix}_${parts[1]}")
        return rest != parts[2] && (rest.isEmpty() || rest[0] in "._-")
    }

    /** The path from the narrative folder, or null if the picture is not in it. */
    private fun insideOf(path: String): String? {
        val folder = files.pictureInside("x").removeSuffix("x")
        return if (path.startsWith(folder)) path.removePrefix(folder) else null
    }

    private fun String.extension(): String {
        val name = substringAfterLast('/').substringAfterLast('\\')
        return if ('.' in name) "." + name.substringAfterLast('.').lowercase() else ""
    }

    private companion object {
        const val OLD_FOLDER = "images"
        val FOLDERS = NarrativeKind.entries.map { it.folder } + OLD_FOLDER

        val NarrativeKind.prefix: String get() = name.lowercase()
        val NarrativeKind.folder: String get() = prefix + "s"
    }
}
