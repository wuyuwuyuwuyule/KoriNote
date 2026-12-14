package org.yangdai.kori.data.cache

import java.util.concurrent.locks.ReentrantLock

actual class SyncLock actual constructor() {
    private val delegate = ReentrantLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
