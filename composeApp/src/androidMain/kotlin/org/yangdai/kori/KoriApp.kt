package org.yangdai.kori

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.yangdai.kori.data.cache.NoteContentCache
import org.yangdai.kori.data.di.initKoin
import org.yangdai.kori.presentation.component.note.richtext.RichTextWebViewPool
import org.yangdai.kori.presentation.util.Constants

class KoriApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        initKoin {
            androidContext(this@KoriApp)
        }

        appScope.launch {
            registerDynamicShortcutsIfNeeded()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            RichTextWebViewPool.clearIdlePool()
            GlobalContext.getOrNull()?.getOrNull<NoteContentCache>()?.invalidateAll()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        RichTextWebViewPool.clearIdlePool()
        GlobalContext.getOrNull()?.getOrNull<NoteContentCache>()?.invalidateAll()
    }

    private fun registerDynamicShortcutsIfNeeded() {
        val prefs = getSharedPreferences("kori_startup_cache", Context.MODE_PRIVATE)
        val currentVersionCode = runCatching {
            PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0))
        }.getOrDefault(-1L)
        val savedVersionCode = prefs.getLong("shortcuts_version_code", -2L)
        val existingShortcuts = runCatching {
            ShortcutManagerCompat.getDynamicShortcuts(applicationContext)
        }.getOrDefault(emptyList())

        if (savedVersionCode == currentVersionCode && existingShortcuts.size >= 4) {
            return
        }

        registerDynamicShortcuts()
        if (currentVersionCode > 0L) {
            prefs.edit().putLong("shortcuts_version_code", currentVersionCode).apply()
        }
    }

    private fun registerDynamicShortcuts() {
        // Note shortcut (Rich Text default)
        val noteShortcut = ShortcutInfoCompat.Builder(applicationContext, "id_rich_text")
            .setShortLabel(getString(R.string.new_rich_text))
            .setIcon(
                IconCompat.createWithResource(
                    applicationContext,
                    R.drawable.new_text_24px
                )
            )
            .setIntent(
                Intent(applicationContext, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = ("${Constants.DEEP_LINK}/note?noteType=4").toUri()
                }
            )
            .build()

        val noteMarkdownShortcut = ShortcutInfoCompat.Builder(applicationContext, "id_markdown")
            .setShortLabel(getString(R.string.new_markdown))
            .setIcon(
                IconCompat.createWithResource(
                    applicationContext,
                    R.drawable.new_markdown_24px
                )
            )
            .setIntent(
                Intent(applicationContext, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = ("${Constants.DEEP_LINK}/note?noteType=1").toUri()
                }
            )
            .build()

        val noteTodoShortcut = ShortcutInfoCompat.Builder(applicationContext, "id_todo")
            .setShortLabel(getString(R.string.new_todo))
            .setIcon(
                IconCompat.createWithResource(
                    applicationContext,
                    R.drawable.new_todo_24px
                )
            )
            .setIntent(
                Intent(applicationContext, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = ("${Constants.DEEP_LINK}/note?noteType=2").toUri()
                }
            )
            .build()

        val noteDrawingShortcut = ShortcutInfoCompat.Builder(applicationContext, "id_drawing")
            .setShortLabel(getString(R.string.new_drawing))
            .setIcon(
                IconCompat.createWithResource(
                    applicationContext,
                    R.drawable.new_draw_24px
                )
            )
            .setIntent(
                Intent(applicationContext, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = ("${Constants.DEEP_LINK}/note?noteType=3").toUri()
                }
            )
            .build()

        runCatching {
            ShortcutManagerCompat.removeAllDynamicShortcuts(applicationContext)
            ShortcutManagerCompat.pushDynamicShortcut(applicationContext, noteShortcut)
            ShortcutManagerCompat.pushDynamicShortcut(applicationContext, noteMarkdownShortcut)
            ShortcutManagerCompat.pushDynamicShortcut(applicationContext, noteTodoShortcut)
            ShortcutManagerCompat.pushDynamicShortcut(applicationContext, noteDrawingShortcut)
        }
    }
}