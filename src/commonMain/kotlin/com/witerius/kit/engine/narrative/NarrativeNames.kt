package com.witerius.kit.engine.narrative

/** Names that the user gives and that become names of files and folders. The rules are the ones of Windows, the strictest. */
internal object NarrativeNames {
    /** Paths on Windows are limited to 260 characters in many programs. */
    private const val MAX_LENGTH = 40
    private val forbidden = Regex("""\s*[\\/:*?"<>|\p{Cntrl}][\s\\/:*?"<>|\p{Cntrl}]*""")
    private val reserved = Regex("(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?", RegexOption.IGNORE_CASE)

    /** The closest name that a file can have. May be empty. */
    fun clean(text: String): String {
        val short = text.replace(forbidden, " ").trim().take(MAX_LENGTH)
        val whole = if (short.lastOrNull()?.isHighSurrogate() == true) short.dropLast(1) else short
        val name = whole.trimEnd('.', ' ')
        return if (reserved.matches(name)) "_$name" else name
    }

    fun isValid(name: String): Boolean = name.isNotEmpty() && clean(name) == name

    /** Adds a number if the name is taken. Upper and lower case are the same to Windows. */
    fun unique(name: String, taken: Collection<String>): String {
        fun isFree(name: String) = taken.none { it.equals(name, ignoreCase = true) }
        if (isFree(name)) return name
        return generateSequence(2) { it + 1 }.map { "${name.take(MAX_LENGTH - 5).trimEnd()} $it" }.first(::isFree)
    }
}
