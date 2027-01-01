package com.witerius.kit.engine.core

import java.util.concurrent.ForkJoinPool
import java.util.concurrent.ForkJoinTask
import java.util.concurrent.RecursiveAction
import java.util.concurrent.atomic.AtomicInteger

// Memory becomes the limit long before the threads run out, and loading of sprites needs some of them too.
internal actual val parallelThreads: Int = (ForkJoinPool.getCommonPoolParallelism() + 1).coerceAtMost(8)

internal actual fun runParallel(count: Int, task: (Int) -> Unit) {
    if (count < 2 || parallelThreads < 2) {
        for (i in 0 until count) task(i)
        return
    }
    val next = AtomicInteger()
    ForkJoinTask.invokeAll(List(minOf(count, parallelThreads)) { Worker(count, next, task) })
}

/** Takes the next index as soon as it is done with the previous one. */
private class Worker(private val count: Int, private val next: AtomicInteger, private val task: (Int) -> Unit) :
    RecursiveAction() {
    override fun compute() {
        while (true) {
            val index = next.getAndIncrement()
            if (index >= count) return
            task(index)
        }
    }
}
