package org.yangdai.kori.data.sync

import android.net.Uri
import kotlinx.coroutines.CompletableDeferred

object OneDriveOAuthBroker {
    private val lock = Any()
    private var pendingDeferred: CompletableDeferred<Uri>? = null

    fun beginAwait(): CompletableDeferred<Uri> {
        synchronized(lock) {
            pendingDeferred?.cancel()
            val deferred = CompletableDeferred<Uri>()
            pendingDeferred = deferred
            return deferred
        }
    }

    fun onRedirectUri(uri: Uri?) {
        val target = synchronized(lock) {
            val current = pendingDeferred
            pendingDeferred = null
            current
        }
        if (uri != null) {
            target?.complete(uri)
        } else {
            target?.cancel()
        }
    }

    fun cancelPending() {
        synchronized(lock) {
            pendingDeferred?.cancel()
            pendingDeferred = null
        }
    }
}
