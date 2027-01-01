package com.witerius.kit.engine.core

/**
 * Splits the indices from 0 until [count] into ranges, handles them on several threads and waits for all of them.
 * Results follow the order of the ranges. Small work stays on the calling thread, so it costs nothing extra.
 *
 * Meant for short work inside a frame. [transform] must not write anything that another range reads or writes,
 * and must not rely on being observed by Compose.
 *
 * @param minChunk fewest indices worth a thread. Handing work over takes tens of microseconds,
 * so a range should take longer than that
 */
fun <R> mapChunks(count: Int, minChunk: Int, transform: (from: Int, until: Int) -> R): List<R> {
    require(count >= 0 && minChunk > 0)
    // More ranges than threads: a thread that gets easy ones takes more of them.
    val chunks = minOf(count / minChunk, parallelThreads * 3)
    if (chunks < 2 || parallelThreads < 2) return listOf(transform(0, count))
    val results = arrayOfNulls<Any?>(chunks)
    runParallel(chunks) { chunk ->
        results[chunk] = transform(
            (count.toLong() * chunk / chunks).toInt(), (count.toLong() * (chunk + 1) / chunks).toInt()
        )
    }
    @Suppress("UNCHECKED_CAST")
    return results.asList() as List<R>
}

/** How many threads [runParallel] uses, including the calling one. */
internal expect val parallelThreads: Int

/** Runs [task] for every index from 0 until [count] and returns when all are done. An exception is passed on. */
internal expect fun runParallel(count: Int, task: (Int) -> Unit)
