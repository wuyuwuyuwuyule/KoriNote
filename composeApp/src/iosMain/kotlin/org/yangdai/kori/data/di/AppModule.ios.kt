package org.yangdai.kori.data.di

import org.koin.core.module.Module
import org.koin.dsl.module
import org.yangdai.kori.data.createDataStore
import org.yangdai.kori.data.getDatabaseBuilder
import org.yangdai.kori.data.local.getRoomDatabase
import org.yangdai.kori.data.sync.StubSyncPlatformSupport
import org.yangdai.kori.data.sync.StubWebDavTransport
import org.yangdai.kori.data.sync.SyncPlatformSupport
import org.yangdai.kori.data.sync.WebDavTransport

actual fun platformModule(): Module = module {
    single { getRoomDatabase(getDatabaseBuilder()) }
    single { createDataStore() }
    single<WebDavTransport> { StubWebDavTransport() }
    single<SyncPlatformSupport> { StubSyncPlatformSupport() }
}
