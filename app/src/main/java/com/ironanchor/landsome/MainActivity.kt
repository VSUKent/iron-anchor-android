package com.ironanchor.landsome

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ironanchor.landsome.data.CloudListingsGatewayProvider
import com.ironanchor.landsome.data.EmailAuthServiceProvider
import com.ironanchor.landsome.data.ListingsRepositoryProvider
import com.ironanchor.landsome.data.ThemePreference
import com.ironanchor.landsome.data.WorkspaceRepositoryProvider
import com.ironanchor.landsome.ui.app.LandsomeApp
import com.ironanchor.landsome.ui.app.LandsomeAppStateHolder
import com.ironanchor.landsome.ui.theme.LandsomeTheme
import kotlinx.coroutines.Dispatchers
import java.io.File

open class MainActivity : ComponentActivity() {
    private val appStateHolder: LandsomeAppStateHolder by lazy {
        ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (!modelClass.isAssignableFrom(LandsomeAppStateHolder::class.java)) {
                        throw IllegalArgumentException("Unsupported ViewModel type: ${modelClass.name}")
                    }
                    return modelClass.cast(
                        LandsomeAppStateHolder(
                            listingsRepository = ListingsRepositoryProvider.create(BuildConfig.API_BASE_URL),
                            workspaceRepository = WorkspaceRepositoryProvider.create(applicationContext),
                            emailAuthService = EmailAuthServiceProvider.create(),
                            cloudListingsGateway = CloudListingsGatewayProvider.create(),
                            stateDispatcher = Dispatchers.Main.immediate,
                        ),
                    ) ?: throw IllegalStateException("Could not create LandsomeAppStateHolder.")
                }
            },
        )[LandsomeAppStateHolder::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureImageLoaderConfigured()
        enableEdgeToEdge()
        handleIncomingAuthIntent(intent)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val isDark = when (appStateHolder.state.themePreference) {
                ThemePreference.SYSTEM -> systemDark
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            LandsomeTheme(darkTheme = isDark) {
                LandsomeApp(
                    stateHolder = appStateHolder,
                    isDarkTheme = isDark,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAuthIntent(intent)
    }

    private fun handleIncomingAuthIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "landsome" && data.host == "auth-callback") {
            appStateHolder.handleOAuthCallbackUri(data.toString(), applicationContext)
            intent.data = null
        }
    }

    private fun ensureImageLoaderConfigured() {
        if (imageLoaderConfigured) return
        synchronized(MainActivity::class.java) {
            if (imageLoaderConfigured) return
            val appCtx = applicationContext
            Coil.setImageLoader(
                ImageLoader.Builder(appCtx)
                    .memoryCache {
                        MemoryCache.Builder(appCtx)
                            .maxSizePercent(0.20)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(File(appCtx.cacheDir, "image_cache"))
                            .maxSizeBytes(50L * 1024L * 1024L)
                            .build()
                    }
                    .crossfade(true)
                    .build(),
            )
            imageLoaderConfigured = true
        }
    }

    private companion object {
        @Volatile
        var imageLoaderConfigured: Boolean = false
    }
}
