package org.yangdai.kori.data.sync

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Lightweight transparent callback activity that captures OAuth 2.0 browser redirects
 * (e.g., `korinote://oauth/onedrive?code=...`) without duplicating or recreating MainActivity.
 */
class OAuthCallbackActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme.equals("korinote", ignoreCase = true) &&
            data.host.equals("oauth", ignoreCase = true)
        ) {
            OneDriveOAuthBroker.onRedirectUri(data)
        }
        finish()
    }
}
