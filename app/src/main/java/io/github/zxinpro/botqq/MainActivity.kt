package io.github.zxinpro.botqq

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.service.BotService
import io.github.zxinpro.botqq.ui.BotQQRoot
import io.github.zxinpro.botqq.ui.BotQQTheme
import io.github.zxinpro.botqq.util.KeyboardState

class MainActivity : ComponentActivity() {

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        BotRuntime.init(applicationContext)
        val imageLoader = ImageLoader.Builder(applicationContext)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            // 头像/图片都缓存到磁盘：忽略源头缓存头，联网一次以后离线也能显示
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .build()
        Coil.setImageLoader(imageLoader)
        handleIntent(intent)
        // 软键盘高度监听（给 imePadding 拿不到 insets 的机型兜底）
        val decor = window.decorView
        decor.viewTreeObserver.addOnGlobalLayoutListener {
            try {
                val frame = android.graphics.Rect()
                decor.getWindowVisibleDisplayFrame(frame)
                val diff = decor.height - frame.bottom
                val kb = if (decor.height > 0 && diff > decor.height / 6) diff else 0
                if (kb != KeyboardState.heightPx) KeyboardState.heightPx = kb
            } catch (_: Throwable) {
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            BotQQTheme { BotQQRoot() }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (BotRuntime.loggedIn.value) {
            BotService.start(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val convId = intent?.getStringExtra("convId")
        if (!convId.isNullOrBlank()) {
            BotRuntime.openConvRequest.value = convId
        }
    }
}
