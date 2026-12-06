package com.recall.app.backup

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Coroutine-reentrant gate: mutations cannot race snapshotting or restore/recovery. */
object RecallDataGate {
    val ready = CompletableDeferred<Unit>()
    private val mutex = Mutex()
    @Volatile private var frozen=false
    fun freeze() { frozen=true }
    private object Held : AbstractCoroutineContextElement(Key) {
        object Key : CoroutineContext.Key<Held>
    }
    suspend fun <T> access(block: suspend () -> T): T {
        ready.await()
        return exclusive { check(!frozen) { "Recovery required" };block() }
    }
    suspend fun <T> exclusive(block: suspend () -> T): T {
        if (currentCoroutineContext()[Held.Key] != null) return block()
        return mutex.withLock { withContext(Held) { block() } }
    }
}
