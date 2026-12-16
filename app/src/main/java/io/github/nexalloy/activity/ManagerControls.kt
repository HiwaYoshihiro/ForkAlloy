package io.github.nexalloy.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.preference.*
import io.github.neoruaa.glasmio.ui.*
import io.github.nexalloy.R

@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    colors: Color = Color.Transparent,
    id: String = "card",
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    StudioCard(modifier, id, onClick) {
        Column(Modifier.background(colors), content = content)
    }
}

@Composable
internal fun ValueRow(
    title: String,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    GlasmioPreferenceEntry(
        title = { Text(title) }, description = summary, icon = startAction,
        trailingContent = endActions, onClick = onClick, isEnabled = enabled,
    )
}

@Composable
internal fun DisclosureRow(
    title: String,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ValueRow(title, summary, startAction, {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            endActions?.invoke()
            SfIcon("chevron.right", null, tint = GlasmioTheme.colors.tertiaryContent, size = 14.dp, mirrored = true)
        }
    }, enabled, onClick)
}

@Composable
internal fun ToggleRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    GlasmioSwitchPreference(
        title = { Text(title) }, description = summary, icon = startAction,
        checked = checked, onCheckedChange = onCheckedChange, isEnabled = enabled,
    )
}

@Composable
internal fun ChoiceRow(
    title: String,
    summary: String?,
    items: List<String>,
    selectedIndex: Int,
    startAction: @Composable () -> Unit,
    onSelectedIndexChange: (Int) -> Unit,
) {
    ValueRow(title, summary, startAction, endActions = {
        GlasmioPopUpButton(
            selected = selectedIndex.coerceIn(items.indices), items = items.indices.toList(),
            label = { items[it] }, onSelected = onSelectedIndexChange,
            modifier = Modifier.widthIn(max = 156.dp),
        )
    })
}

@Composable
internal fun ManagerSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (show) GlasmioBottomSheet(
        onDismissRequest = onDismissRequest, title = title, fitContent = true,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
    }
}

// Glasmio's fit-content sheet always scales the frame inwards. Keep the action
// rows in Glasmio, but let the modal surface reach the window edges.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PatchActionSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show) return
    val colors = GlasmioTheme.colors
    val shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    val backdrop = LocalBlurBackdrop.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.fillMaxWidth().semantics { paneTitle = title },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = Dp.Unspecified,
        shape = shape,
        containerColor = Color.Transparent,
        contentColor = colors.content,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null,
    ) {
        // Reuse Glasmio's sheet material over the wallpaper. Only the glass
        // reaches the screen edges, with the original panel inset inside it.
        GlasmioSheetSurface(
            backdrop = backdrop,
            shape = shape,
            applyDragScale = false,
            interactive = false,
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 6.dp, bottom = 9.dp).size(58.dp, 4.dp)
                    .background(colors.secondaryContent.copy(alpha = .55f), RoundedCornerShape(50)))
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun ManagerAlert(
    show: Boolean, title: String, summary: String, onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (show) GlasmioAlertDialog(onDismissRequest, title, summary, content = content)
}

@Composable
internal fun ActionButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    emphasis: GlassEmphasis = GlassEmphasis.Regular,
) {
    GlasmioButton(onClick, modifier, enabled = enabled, emphasis = emphasis) { Text(text) }
}

@Composable
internal fun CatalogSearch(
    value: TextFieldValue, update: (TextFieldValue) -> Unit, hint: String, request: Int = 0,
) {
    var active by remember { mutableStateOf(false) }
    var handled by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(request) {
        if (request > handled) {
            active = true
            handled = request
        }
    }
    GlasmioSearchBar(
        query = value, onQueryChange = update, active = active, onActiveChange = { active = it },
        onClose = { active = false; update(TextFieldValue()) },
        placeholder = hint, closeContentDescription = stringResource(R.string.fa_cd_clear),
        modifier = Modifier.fillMaxWidth(),
    )
}
