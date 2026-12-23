package org.yangdai.kori.data.di

import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.yangdai.kori.data.cache.NoteContentCache
import org.yangdai.kori.data.local.AppDatabase
import org.yangdai.kori.data.repository.DataStoreRepositoryImpl
import org.yangdai.kori.data.repository.FolderRepositoryImpl
import org.yangdai.kori.data.repository.NoteRepositoryImpl
import org.yangdai.kori.data.repository.SnapshotRepositoryImpl
import org.yangdai.kori.data.repository.TodoRepositoryImpl
import org.yangdai.kori.data.sync.CloudSyncManager
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.domain.repository.FolderRepository
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.domain.repository.SnapshotRepository
import org.yangdai.kori.domain.repository.TodoRepository
import org.yangdai.kori.presentation.screen.file.FileViewModel
import org.yangdai.kori.presentation.screen.folders.FoldersViewModel
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.note.NoteViewModel
import org.yangdai.kori.presentation.screen.template.TemplateViewModel

expect fun platformModule(): Module

val appModule = module {
    includes(platformModule())
    single<DataStoreRepository>(createdAtStart = true) { DataStoreRepositoryImpl(get()) }
    single { NoteContentCache() }
    single { CloudSyncManager(get(), get(), get(), get(), get(), get()) }
    single<SyncChangeNotifier> { get<CloudSyncManager>() }
    single<FolderRepository> {
        val db = get<AppDatabase>()
        FolderRepositoryImpl(db.folderDao(), db.noteDao(), db.noteSearchDao(), db.syncRecordDao(), get(), get())
    }
    single<NoteRepository> {
        val db = get<AppDatabase>()
        NoteRepositoryImpl(db.noteDao(), db.noteSearchDao(), db.syncRecordDao(), get(), get())
    }
    single<TodoRepository> {
        val db = get<AppDatabase>()
        TodoRepositoryImpl(db.todoDao(), db.syncRecordDao(), get())
    }
    single<SnapshotRepository> { SnapshotRepositoryImpl(get<AppDatabase>().snapshotDao()) }
    viewModelOf(::MainViewModel)
    viewModelOf(::FoldersViewModel)
    viewModelOf(::NoteViewModel)
    viewModelOf(::TemplateViewModel)
    viewModelOf(::FileViewModel)
}

fun initKoin(config: KoinAppDeclaration? = null) {
    startKoin {
        config?.invoke(this)
        modules(appModule)
    }
}
