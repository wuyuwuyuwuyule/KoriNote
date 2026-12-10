package org.yangdai.kori.data.sync

class AndroidCloudSyncTransportRegistry(
    private val webDavTransport: AndroidWebDavTransport,
    private val gitHubTransport: AndroidGitHubTransport,
    private val oneDriveTransport: AndroidOneDriveTransport
) : CloudSyncTransportRegistry {

    override val isSupported: Boolean = true

    override fun transportFor(provider: CloudSyncProvider): CloudSyncTransport = when (provider) {
        CloudSyncProvider.WEBDAV -> webDavTransport
        CloudSyncProvider.GITHUB -> gitHubTransport
        CloudSyncProvider.ONEDRIVE -> oneDriveTransport
    }

    override fun bindOneDriveTokenUpdater(updater: OneDriveTokenUpdater) {
        oneDriveTransport.tokenUpdater = updater
    }
}
