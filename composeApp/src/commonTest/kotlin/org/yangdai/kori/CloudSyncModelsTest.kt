package org.yangdai.kori

import org.yangdai.kori.data.sync.CloudSyncConfig
import org.yangdai.kori.data.sync.CloudSyncProvider
import org.yangdai.kori.data.sync.GitHubSyncConfig
import org.yangdai.kori.data.sync.OneDriveSyncConfig
import org.yangdai.kori.data.sync.WebDavConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CloudSyncModelsTest {

    @Test
    fun providerFromIdDefaultsToWebDav() {
        assertEquals(CloudSyncProvider.WEBDAV, CloudSyncProvider.fromId(""))
        assertEquals(CloudSyncProvider.WEBDAV, CloudSyncProvider.fromId("unknown"))
        assertEquals(CloudSyncProvider.GITHUB, CloudSyncProvider.fromId("GitHub"))
        assertEquals(CloudSyncProvider.ONEDRIVE, CloudSyncProvider.fromId(" onedrive "))
        assertEquals(
            listOf(CloudSyncProvider.WEBDAV, CloudSyncProvider.GITHUB),
            CloudSyncProvider.visibleEntries
        )
    }

    @Test
    fun gitHubRepositoryNormalizationHandlesUrlsAndSuffixes() {
        val fromHttps = GitHubSyncConfig(
            repository = "https://github.com/alice/kori-notes.git",
            branch = " main ",
            remoteDir = "/KoriNote/",
            token = "github_pat_123"
        )
        assertEquals("alice/kori-notes", fromHttps.normalizedRepository)
        assertEquals("alice", fromHttps.owner)
        assertEquals("kori-notes", fromHttps.repoName)
        assertEquals("main", fromHttps.normalizedBranch)
        assertEquals("KoriNote", fromHttps.normalizedRemoteDir)
        assertTrue(fromHttps.isConfigured)

        val fromShort = GitHubSyncConfig(
            repository = "github.com/bob/my-vault/",
            branch = "",
            remoteDir = "",
            token = "tok"
        )
        assertEquals("bob/my-vault", fromShort.normalizedRepository)
        assertEquals("main", fromShort.normalizedBranch)
        assertEquals("", fromShort.normalizedRemoteDir)
        assertTrue(fromShort.isConfigured)

        val incomplete = GitHubSyncConfig(repository = "onlyowner", token = "tok")
        assertFalse(incomplete.isConfigured)
    }

    @Test
    fun oneDriveConfigRequiresClientIdAndToken() {
        val noSignIn = OneDriveSyncConfig(clientId = "cid-123", remoteDir = "KoriNote")
        assertFalse(noSignIn.isSignedIn)
        assertFalse(noSignIn.isConfigured)

        val signedIn = noSignIn.copy(
            accountEmail = "user@outlook.com",
            refreshToken = "refresh-xyz"
        )
        assertTrue(signedIn.isSignedIn)
        assertTrue(signedIn.isConfigured)
        assertEquals("user@outlook.com · Apps/KoriNote/KoriNote", signedIn.displayTarget)

        val rootDir = signedIn.copy(remoteDir = "")
        assertEquals("user@outlook.com · Apps/KoriNote", rootDir.displayTarget)
    }

    @Test
    fun cloudSyncConfigTracksActiveProviderIndependently() {
        val config = CloudSyncConfig(
            activeProvider = CloudSyncProvider.GITHUB,
            enabled = true,
            webDav = WebDavConfig(
                serverUrl = "https://dav.jianguoyun.com/dav/",
                username = "u",
                password = "p"
            ),
            gitHub = GitHubSyncConfig(
                repository = "alice/notes",
                token = "pat"
            ),
            oneDrive = OneDriveSyncConfig(clientId = "cid")
        )
        assertTrue(config.isProviderConfigured(CloudSyncProvider.WEBDAV))
        assertTrue(config.isProviderConfigured(CloudSyncProvider.GITHUB))
        assertFalse(config.isProviderConfigured(CloudSyncProvider.ONEDRIVE))
        assertTrue(config.isReadyToSync)

        val switchedToOneDrive = config.copy(activeProvider = CloudSyncProvider.ONEDRIVE)
        assertFalse(switchedToOneDrive.isConfigured)
        assertFalse(switchedToOneDrive.isReadyToSync)
    }
}
