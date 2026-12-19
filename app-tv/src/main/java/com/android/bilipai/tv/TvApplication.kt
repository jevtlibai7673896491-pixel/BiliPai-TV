package com.android.bilipai.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.request.maxBitmapSize
import coil3.size.Size
import com.android.purebilibili.core.network.CoreNetworkConfig
import com.android.purebilibili.core.network.NetworkModule
import com.android.purebilibili.core.network.WbiKeyManager
import com.android.purebilibili.core.store.TokenManager

class TvApplication : Application(), SingletonImageLoader.Factory {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(TvLocaleHelper.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        // 启动路径逐段隔离：任一初始化在异常固件上失败只降级功能，不允许杀死进程
        // （用户侧表现为「应用启动失败」弹窗）。失败原因写入 logcat 供定位。
        runCatching {
            NetworkModule.init(this, CoreNetworkConfig(isPrivacyModeEnabled = { TvPreferences(it).privacyMode }))
        }.onFailure { android.util.Log.e("TvApplication", "NetworkModule.init failed", it) }
        runCatching { TokenManager.init(this) }
            .onFailure { android.util.Log.e("TvApplication", "TokenManager.init failed", it) }
        runCatching { WbiKeyManager.restoreFromStorage(this) }
            .onFailure { android.util.Log.e("TvApplication", "WbiKeyManager.restore failed", it) }
    }

    override fun newImageLoader(context: Context): ImageLoader = try {
        buildImageLoader(context)
    } catch (t: Throwable) {
        // 首帧图片路径同样不允许崩溃：退回不依赖网络组件与内存服务的最简加载器。
        android.util.Log.e("TvApplication", "ImageLoader init failed; using minimal fallback", t)
        ImageLoader.Builder(context).build()
    }

    private fun buildImageLoader(context: Context): ImageLoader {
        // 部分电视固件的系统服务可能缺失：非空强转会让 Kotlin 的隐式空检查
        // （R8 重写为 Object.getClass() NPE）在启动首帧直接杀死应用。
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val maxMemoryBytes = if (activityManager == null) {
            24L * 1024L * 1024L
        } else {
            (activityManager.memoryClass.toLong() * 1024L * 1024L / 10L)
                .coerceIn(16L * 1024L * 1024L, if (activityManager.isLowRamDevice) 24L * 1024L * 1024L else 48L * 1024L * 1024L)
        }
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { NetworkModule.imageOkHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(maxMemoryBytes)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("tv_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .maxBitmapSize(Size(1920, 1920))
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowRgb565(false)
            .crossfade(true)
            .build()
    }
}
