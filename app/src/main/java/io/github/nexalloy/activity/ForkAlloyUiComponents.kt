package io.github.nexalloy.activity

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderScrollState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.DexSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

internal const val ROUTE_APPS = "Apps"
internal const val ROUTE_MATERIALS = "Materials"
internal const val ROUTE_MODULE = "Module"
internal const val ROUTE_ABOUT = "About"
internal const val ROUTE_SEARCH = "SearchTab"
internal const val ROUTE_ADAPTIVE_GLASS = "AdaptiveGlass"
internal const val ROUTE_APP_PREFIX = "App:"

internal val topLevelRoutes = listOf(ROUTE_APPS, ROUTE_MATERIALS, ROUTE_MODULE, ROUTE_ABOUT)

internal fun appRoute(appName: String, highlightPatch: String? = null): String =
    if (highlightPatch.isNullOrBlank()) "$ROUTE_APP_PREFIX$appName"
    else "$ROUTE_APP_PREFIX$appName|$highlightPatch"

internal fun String.isSearchRoute(): Boolean = this == ROUTE_SEARCH
internal fun String.isAppDetailRoute(): Boolean = startsWith(ROUTE_APP_PREFIX)
internal fun String.appDetailName(): String = removePrefix(ROUTE_APP_PREFIX).substringBefore('|')
internal fun String.appDetailPatch(): String? = removePrefix(ROUTE_APP_PREFIX)
    .substringAfter('|', "")
    .takeIf { it.isNotEmpty() }

internal fun entryKey(
    route: String,
    tab: String = route.takeIf { it in topLevelRoutes || it == ROUTE_SEARCH } ?: ROUTE_APPS,
    level: Int = 0,
    id: String = UUID.randomUUID().toString(),
): String = "$route#$tab#$id#$level"

internal fun String.routeName(): String = substringBefore('#')

internal fun String.entryTabKey(defaultTab: String = ROUTE_APPS): String =
    split('#').getOrNull(1)?.takeIf { it.isNotEmpty() }
        ?: routeName().takeIf { it in topLevelRoutes || it == ROUTE_SEARCH }
        ?: defaultTab

internal fun String.entryLevel(): Int = split('#').getOrNull(3)?.toIntOrNull() ?: 0

internal fun usesTabTransition(fromKey: String?, toKey: String?): Boolean {
    if (fromKey == null || toKey == null) return false
    return fromKey.entryTabKey() != toKey.entryTabKey() ||
        (fromKey.entryLevel() == 0 && toKey.entryLevel() == 0)
}

internal enum class ForkAlloyCatalogSort(val label: String) {
    InstalledFirst("Installed First"),
    Alphabetical("A–Z"),
    MostPatches("Most Patches"),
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

internal fun DexSource.displayLabel(): String = when (this) {
    DexSource.APK_PATH -> "APK DexKit"
    DexSource.APK_WITH_SPLITS -> "Split APKs"
    DexSource.CLASS_LOADER -> "ClassLoader"
}

internal fun groupedListAlphaFor(style: ForkAlloySurfaceStyle, isDark: Boolean): Float = when (style) {
    ForkAlloySurfaceStyle.Clean -> 1f
    ForkAlloySurfaceStyle.Regular -> if (isDark) 0.66f else 0.78f
    ForkAlloySurfaceStyle.Clear -> if (isDark) 0.46f else 0.56f
}

internal class ForkAlloyHeaderEntry {
    var scroll by mutableStateOf<GlasmioHeaderScrollState?>(null)
    var actions by mutableStateOf<List<GlasmioHeaderAction>?>(null)
    var trailingGroups by mutableStateOf<List<GlasmioHeaderGroup>?>(null)
    var leadingGroups by mutableStateOf<List<GlasmioHeaderGroup>?>(null)
    var scrollable by mutableStateOf<ScrollableState?>(null)
}

internal val LocalForkAlloyHeaderEntry = staticCompositionLocalOf<ForkAlloyHeaderEntry> {
    error("Missing ForkAlloyHeaderEntry")
}

internal val LocalForkAlloyHeaderPadding = staticCompositionLocalOf { PaddingValues() }

@Composable
internal fun BindForkAlloyScroll(
    listState: LazyListState,
    entry: ForkAlloyHeaderEntry = LocalForkAlloyHeaderEntry.current,
    distance: Dp = 44.dp,
    scrollToTopTrigger: Int = 0,
    onRegisterNavigationScroll: ((ScrollableState?) -> Unit)? = null,
) {
    val collapseState = rememberGlasmioHeaderCollapseState(listState, enterBreakpoint = distance)
    val edgeState = rememberGlasmioHeaderScrollEdgeState(listState, distance)
    val latestCollapse by rememberUpdatedState(collapseState)
    val latestEdge by rememberUpdatedState(edgeState)
    DisposableEffect(entry, listState) {
        val headerScroll = GlasmioHeaderScrollState(
            collapseProgress = { latestCollapse.value },
            scrollEdgeProgress = { latestEdge.value },
        )
        entry.scroll = headerScroll
        entry.scrollable = listState
        onRegisterNavigationScroll?.invoke(listState)
        onDispose {
            if (entry.scroll === headerScroll) entry.scroll = null
            if (entry.scrollable === listState) entry.scrollable = null
            onRegisterNavigationScroll?.invoke(null)
        }
    }
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.animateScrollToItem(0)
        }
    }
}

@Composable
internal fun BindForkAlloyGridScroll(
    gridState: LazyGridState,
    entry: ForkAlloyHeaderEntry = LocalForkAlloyHeaderEntry.current,
    distance: Dp = 44.dp,
    scrollToTopTrigger: Int = 0,
    onRegisterNavigationScroll: ((ScrollableState?) -> Unit)? = null,
) {
    val collapseState = rememberGlasmioHeaderCollapseState(gridState, enterBreakpoint = distance)
    val edgeState = rememberGlasmioHeaderScrollEdgeState(gridState, distance)
    val latestCollapse by rememberUpdatedState(collapseState)
    val latestEdge by rememberUpdatedState(edgeState)
    DisposableEffect(entry, gridState) {
        val headerScroll = GlasmioHeaderScrollState(
            collapseProgress = { latestCollapse.value },
            scrollEdgeProgress = { latestEdge.value },
        )
        entry.scroll = headerScroll
        entry.scrollable = gridState
        onRegisterNavigationScroll?.invoke(gridState)
        onDispose {
            if (entry.scroll === headerScroll) entry.scroll = null
            if (entry.scrollable === gridState) entry.scrollable = null
            onRegisterNavigationScroll?.invoke(null)
        }
    }
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)) {
            gridState.animateScrollToItem(0)
        }
    }
}

private val PillCapsuleShape = Capsule()
private val PendingBannerShape = ContinuousRoundedRectangle(22.dp)
private val TopSheenColor = Color.White.copy(alpha = 0.22f)

/**
 * iOS 27 / Miuix hybrid squircle icon badge for grouped list rows, menus, and headers.
 */
@Composable
internal fun SquircleIconTile(
    systemName: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    iconSize: Dp = 15.dp,
    cornerRadius: Dp = 8.dp,
) {
    val shape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    val gradient = remember(tint) {
        Brush.verticalGradient(
            colors = listOf(
                tint,
                tint.copy(
                    red = (tint.red * 0.88f).coerceIn(0f, 1f),
                    green = (tint.green * 0.88f).coerceIn(0f, 1f),
                    blue = (tint.blue * 0.92f).coerceIn(0f, 1f),
                ),
            ),
        )
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(gradient)
            .border(0.5.dp, TopSheenColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            systemName = systemName,
            contentDescription = null,
            size = iconSize,
            tint = Color.White,
        )
    }
}

/**
 * Crisp HyperOS Miuix × iOS capsule status/telemetry badge pill.
 */
@Composable
internal fun StatusBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    systemName: String? = null,
) {
    val colors = LocalGlassColors.current
    val borderColor = contentColor.copy(alpha = if (colors.isDark) 0.24f else 0.14f)
    Row(
        modifier = modifier
            .clip(PillCapsuleShape)
            .background(containerColor)
            .border(0.6.dp, borderColor, PillCapsuleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(
                Modifier
                    .size(6.5.dp)
                    .clip(PillCapsuleShape)
                    .background(dotColor),
            )
        } else if (systemName != null) {
            SfIcon(
                systemName = systemName,
                contentDescription = null,
                size = 11.dp,
                tint = contentColor,
            )
        }
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight(600),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Contextual Miuix-style notification banner surfaced only when patches were edited in-session.
 */
@Composable
internal fun PendingRestartBanner(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val amber = if (colors.isDark) Color(0xFFFFB340) else Color(0xFFD97706)
    val bannerBg = if (colors.isDark) amber.copy(alpha = 0.14f) else amber.copy(alpha = 0.10f)
    val borderTint = amber.copy(alpha = if (colors.isDark) 0.34f else 0.24f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PendingBannerShape)
            .background(bannerBg)
            .drawWithCache {
                val strokePx = 0.8.dp.toPx()
                val stroke = Stroke(strokePx)
                val halfStroke = strokePx * 0.5f
                val insetOffset = Offset(halfStroke, halfStroke)
                val insetSize = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
                val corner = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                onDrawBehind {
                    drawRoundRect(
                        color = borderTint,
                        topLeft = insetOffset,
                        size = insetSize,
                        cornerRadius = corner,
                        style = stroke,
                    )
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SquircleIconTile(
            systemName = "arrow.clockwise",
            tint = amber,
            size = 34.dp,
            iconSize = 16.dp,
            cornerRadius = 10.dp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = IosTypography.subheadline.copy(fontWeight = FontWeight(650)),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = IosTypography.caption1,
                color = colors.secondaryContent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GlasmioButton(
            onClick = onAction,
            size = GlasmioButtonSize.Small,
            emphasis = GlassEmphasis.Prominent,
            sampleBackdrop = false,
        ) {
            Text(actionLabel)
        }
        if (onDismiss != null) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(PillCapsuleShape)
                    .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon("xmark", contentDescription = "Dismiss", size = 12.dp, tint = colors.secondaryContent)
            }
        }
    }
}

/**
 * Horizontally scrollable capsule filter chips inspired by Miuix Filter tags & iOS 27 pills.
 */
@Composable
internal fun QuickFilterChipsRow(
    chips: List<String>,
    selectedChip: String?,
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            val selected = chip == selectedChip
            val bg = if (selected) colors.accent else colors.elevatedBackground
            val fg = if (selected) Color.White else colors.content
            val borderColor = if (selected) Color.Transparent else colors.separator.copy(alpha = 0.7f)
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(PillCapsuleShape)
                    .background(bg)
                    .border(0.6.dp, borderColor, PillCapsuleShape)
                    .clickable(role = Role.Button) { onChipClick(chip) }
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!selected) {
                    SfIcon("sparkle", contentDescription = null, size = 11.dp, tint = colors.accent)
                }
                Text(
                    text = chip,
                    style = IosTypography.subheadline.copy(fontWeight = FontWeight(590)),
                    color = fg,
                    maxLines = 1,
                )
            }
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
                drawable.toBitmap(width = 192, height = 192, config = Bitmap.Config.ARGB_8888)
                    .apply { prepareToDraw() }
                    .asImageBitmap()
            }.getOrNull()?.also { SelfAppIconCache.bitmap = it }
        }
        bitmap = loaded
    }
    return bitmap
}

@Composable
internal fun AppCrestLogo(
    size: Dp = 84.dp,
    modifier: Modifier = Modifier,
) {
    val icon = rememberSelfAppIcon()
    val colors = LocalGlassColors.current
    val shape = remember(size) { ContinuousRoundedRectangle((size.value * 0.27f).dp) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = 0.22f),
                        colors.elevatedBackground,
                    ),
                ),
            )
            .border(1.dp, colors.content.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = "ForkAlloy Logo",
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
        } else {
            SfIcon("square.3.layers.3d", contentDescription = "ForkAlloy Logo", size = size * 0.45f, tint = colors.accent)
        }
    }
}
