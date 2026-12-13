package io.github.nexalloy.activity

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.DexSource
import io.github.nexalloy.Patch
import io.github.nexalloy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

internal enum class ForkAlloyCatalogSort(val label: String, @StringRes val labelRes: Int) {
    InstalledFirst("Installed First", R.string.fa_sort_installed_first),
    Alphabetical("A–Z", R.string.fa_sort_alphabetical),
    MostPatches("Most Patches", R.string.fa_sort_most_patches),
}

internal enum class ForkAlloyCatalogFilter(val label: String) {
    All("All"),
    Installed("Installed"),
    Uninstalled("Available"),
}

internal fun sortAndFilterApps(
    apps: List<AppPatchInfo>,
    installedVersions: Map<String, String>,
    sort: ForkAlloyCatalogSort,
    filter: ForkAlloyCatalogFilter,
): List<AppPatchInfo> = sortAndFilterCatalog(
    items = apps,
    packageName = { it.packageName },
    appName = { it.appName },
    patchCount = { it.patches.size },
    installedVersions = installedVersions,
    sort = sort,
    filter = filter,
)

internal fun <T> sortAndFilterCatalog(
    items: List<T>,
    packageName: (T) -> String,
    appName: (T) -> String,
    patchCount: (T) -> Int,
    installedVersions: Map<String, String>,
    sort: ForkAlloyCatalogSort,
    filter: ForkAlloyCatalogFilter,
): List<T> {
    val filtered = when (filter) {
        ForkAlloyCatalogFilter.All -> items
        ForkAlloyCatalogFilter.Installed -> items.filter { packageName(it) in installedVersions }
        ForkAlloyCatalogFilter.Uninstalled -> items.filter { packageName(it) !in installedVersions }
    }
    return when (sort) {
        ForkAlloyCatalogSort.InstalledFirst -> filtered.sortedWith(
            compareByDescending<T> { packageName(it) in installedVersions }
                .thenBy { appName(it).lowercase() },
        )
        ForkAlloyCatalogSort.Alphabetical -> filtered.sortedBy { appName(it).lowercase() }
        ForkAlloyCatalogSort.MostPatches -> filtered.sortedWith(
            compareByDescending<T> { patchCount(it) }
                .thenByDescending { packageName(it) in installedVersions }
                .thenBy { appName(it).lowercase() },
        )
    }
}

internal fun DexSource.displayLabelRes(): Int = when (this) {
    DexSource.APK_PATH -> R.string.fa_dex_source_apk
    DexSource.APK_WITH_SPLITS -> R.string.fa_dex_source_splits
    DexSource.CLASS_LOADER -> R.string.fa_dex_source_classloader
}

internal fun DexSource.displayLabel(): String = when (this) {
    DexSource.APK_PATH -> "APK DexKit"
    DexSource.APK_WITH_SPLITS -> "Split APKs"
    DexSource.CLASS_LOADER -> "ClassLoader"
}

private val visiblePatchesCache = ConcurrentHashMap<String, List<Patch>>()

/** Hidden patches are internal plumbing; skip blank names and `<`-prefixed entries. */
internal fun visiblePatches(info: AppPatchInfo): List<Patch> =
    visiblePatchesCache.getOrPut(info.packageName) {
        info.patches
            .filterNot { it.name.isBlank() || it.name.startsWith("<") }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

/** Cache loaded launcher icons (and missing-package misses) to avoid Binder IPC and bitmap uploads on scroll. */
private object AppIconCache {
    private val missing = Any()
    private val cache = ConcurrentHashMap<String, Any>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getCached(pkg: String): ImageBitmap? = cache[pkg] as? ImageBitmap

    fun hasEntry(pkg: String): Boolean = cache.containsKey(pkg)

    fun get(context: Context, pkg: String): ImageBitmap? {
        cache[pkg]?.let { cached -> return cached as? ImageBitmap }
        val loaded = runCatching {
            val targetSize = if (ForkAlloyDeviceTier.isLowEndDevice(context)) 96 else 128
            val drawable: Drawable = context.packageManager.getApplicationIcon(pkg)
            val bitmap = when (drawable) {
                is BitmapDrawable -> {
                    val src = drawable.bitmap
                    if (src.width > targetSize || src.height > targetSize) {
                        Bitmap.createScaledBitmap(src, targetSize, targetSize, true)
                    } else {
                        src
                    }
                }
                else -> {
                    Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888).also { bmp ->
                        drawable.setBounds(0, 0, targetSize, targetSize)
                        drawable.draw(android.graphics.Canvas(bmp))
                    }
                }
            }
            bitmap.prepareToDraw()
            bitmap.asImageBitmap()
        }.getOrNull()
        cache[pkg] = loaded ?: missing
        return loaded
    }

    fun prefetchAsync(context: Context, packages: List<String>) {
        val appContext = context.applicationContext ?: context
        ioScope.launch {
            packages.forEach { pkg ->
                if (!cache.containsKey(pkg)) {
                    get(appContext, pkg)
                }
            }
        }
    }

    fun clear() = cache.clear()
}

internal fun clearAppIconCache() = AppIconCache.clear()

internal fun prefetchAppIcons(context: Context, packages: List<String>) =
    AppIconCache.prefetchAsync(context, packages)

@Composable
internal fun rememberAppIcon(context: Context, pkg: String): ImageBitmap? {
    val cached = remember(pkg) { AppIconCache.getCached(pkg) }
    val loaded by produceState(initialValue = cached, pkg) {
        if (!AppIconCache.hasEntry(pkg)) {
            value = withContext(Dispatchers.IO) {
                AppIconCache.get(context.applicationContext ?: context, pkg)
            }
        }
    }
    return loaded
}

private object InstalledVersionCache {
    private val missing = Any()
    private val cache = ConcurrentHashMap<String, Any>()

    fun getCached(pkg: String): String? = cache[pkg] as? String

    fun hasEntry(pkg: String): Boolean = cache.containsKey(pkg)

    fun put(pkg: String, version: String?) {
        cache[pkg] = version ?: missing
    }

    fun clear() = cache.clear()
}

internal fun clearInstalledVersionCache() = InstalledVersionCache.clear()

internal fun installedVersionName(context: Context, packageName: String): String? {
    if (InstalledVersionCache.hasEntry(packageName)) {
        return InstalledVersionCache.getCached(packageName)
    }
    val resolved = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: info.longVersionCode.toString()
    }.getOrNull()
    InstalledVersionCache.put(packageName, resolved)
    return resolved
}

internal fun openAndroidAppInfo(context: Context, packageName: String) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

internal fun openLaunchableApp(context: Context, packageName: String): Boolean = runCatching {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    true
}.getOrDefault(false)

@Volatile
private var cachedVibrator: Vibrator? = null

@Volatile
private var vibratorResolved = false

internal fun vibrateTick(context: Context) {
    runCatching {
        if (!vibratorResolved) {
            val appCtx = context.applicationContext ?: context
            cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibratorResolved = true
        }
        val vibrator = cachedVibrator
        if (vibrator?.hasVibrator() == true) {
            vibrator.vibrate(VibrationEffect.createOneShot(32L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}

private val AppBadgePalettes = listOf(
    Color(0xFF0A84FF) to Color(0xFF5AC8FA),
    Color(0xFFFF375F) to Color(0xFFFF6961),
    Color(0xFFBF5AF2) to Color(0xFF5E5CE6),
    Color(0xFF30D158) to Color(0xFF34C759),
    Color(0xFFFF9F0A) to Color(0xFFFF6B00),
    Color(0xFF64D2FF) to Color(0xFF007AFF),
    Color(0xFFFF2D55) to Color(0xFFAF52DE),
)

@Composable
internal fun AppIconBadge(
    appName: String,
    icon: ImageBitmap?,
    size: Dp = 32.dp,
) {
    val shape = remember(size) { RoundedCornerShape((size.value * 0.25f).dp) }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        val palette = remember(appName) {
            AppBadgePalettes[abs(appName.hashCode()) % AppBadgePalettes.size]
        }
        val gradient = remember(palette) {
            Brush.linearGradient(listOf(palette.first, palette.second))
        }
        val initial = remember(appName) { appName.take(1).uppercase(Locale.ROOT) }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(gradient),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.48f).sp,
            )
        }
    }
}

private object SelfAppIconCache {
    @Volatile
    var bitmap: ImageBitmap? = null
}

/**
 * Loads and caches the current application launcher icon once off the main thread for crest display.
 */
@Composable
internal fun rememberSelfAppIcon(): ImageBitmap? {
    val cached = SelfAppIconCache.bitmap
    if (cached != null) return cached
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            SelfAppIconCache.bitmap ?: runCatching {
                val drawable = context.packageManager.getApplicationIcon(context.applicationInfo)
                drawable.toBitmap(width = 128, height = 128, config = Bitmap.Config.ARGB_8888)
                    .apply { prepareToDraw() }
                    .asImageBitmap()
            }.getOrNull()?.also { SelfAppIconCache.bitmap = it }
        }
        bitmap = loaded
    }
    return bitmap
}
