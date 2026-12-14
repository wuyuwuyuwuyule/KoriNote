package org.yangdai.kori.data.cache

import platform.Foundation.NSLock

actual class SyncLock actual constructor() {
    private val delegate = NSLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
