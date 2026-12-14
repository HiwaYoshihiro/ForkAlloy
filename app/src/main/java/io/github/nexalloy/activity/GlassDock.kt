package io.github.nexalloy.activity

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationBarWithTrailingItem
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.nexalloy.R

internal const val SEARCH_ACTION = 3

internal fun dispatchNavigation(key: Int, select: (Int) -> Unit, search: () -> Unit) {
    when (key) {
        in 0..2 -> select(key)
        SEARCH_ACTION -> search()
    }
}

@Composable
internal fun NavigationDock(
    selected: Int, select: (Int) -> Unit, search: () -> Unit, modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        GlasmioTabItem(0, stringResource(R.string.fa_nav_home), if (selected == 0) SfSymbol.HouseFilled else SfSymbol.House),
        GlasmioTabItem(1, stringResource(R.string.fa_nav_apps), SfSymbol.Layers),
        GlasmioTabItem(2, stringResource(R.string.fa_nav_settings), SfSymbol.Gearshape),
    )
    GlasmioNavigationBarWithTrailingItem(
        items = tabs,
        trailingItem = GlasmioTabItem(SEARCH_ACTION, stringResource(R.string.fa_search_apps_hint), SfSymbol.Search),
        selectedKey = selected,
        onSelected = { dispatchNavigation(it, select, search) },
        onExpand = {},
        compactProgress = remember { mutableFloatStateOf(0f) },
        // Keep the dock behind the keyboard. Following animated IME insets would
        // resample the moving glass every frame and cover the search results.
        modifier = modifier.windowInsetsPadding(
            WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        )
            .widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
