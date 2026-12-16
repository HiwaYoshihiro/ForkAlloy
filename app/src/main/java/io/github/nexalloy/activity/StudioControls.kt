package io.github.nexalloy.activity

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.nexalloy.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun StudioControls(prefs: ForkAlloyUiPreferences, lite: Boolean, update: (ForkAlloyUiPreferences) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val mode = ForkAlloyThemeMode.entries
    PanelCard {
        Row(Modifier.fillMaxWidth().padding(14.dp)) {
            FilterSegments(mode.map { stringResource(it.labelRes) }, mode.indexOf(prefs.themeMode)) {
                update(prefs.copy(themeMode = mode[it]))
            }
        }
        ToggleRow(stringResource(R.string.studio_blur),
            summary = if (lite) stringResource(R.string.studio_lite) else null,
            checked = LocalStudio.current.glass, startAction = { ManagerPrefIcon("drop") }) {
            update(prefs.copy(blurEnabled = it,
                performanceMode = if (it && lite) ForkAlloyPerformanceMode.Quality else prefs.performanceMode))
        }
        ToggleRow(stringResource(R.string.studio_back), checked = prefs.swipeBack,
            startAction = { ManagerPrefIcon("chevron.backward") }) { update(prefs.copy(swipeBack = it)) }
        ChoiceRow(stringResource(R.string.studio_pager), null,
            listOf(R.string.studio_native, R.string.studio_axis, R.string.studio_off).map { stringResource(it) },
            prefs.pagerMode, { ManagerPrefIcon("hand.draw") }) { update(prefs.copy(pagerMode = it)) }
        DisclosureRow(stringResource(R.string.studio_studio), stringResource(R.string.studio_summary),
            startAction = { ManagerPrefIcon("paintpalette") }) { expanded = !expanded }
        if (expanded) StudioEditor(prefs, update)
    }
}

@Composable
private fun StudioEditor(prefs: ForkAlloyUiPreferences, update: (ForkAlloyUiPreferences) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(prefs)
    val save by rememberUpdatedState(update)
    var index by rememberSaveable { mutableIntStateOf(0) }
    val slot = studioSlots[index]
    var busy by remember { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    fun message(success: Boolean) {
        Toast.makeText(context, if (success) R.string.studio_saved else R.string.studio_error, Toast.LENGTH_SHORT).show()
    }
    fun replace(slotId: String, file: String?) {
        val old = current.media[slotId]
        val media = if (file != null) current.media + (slotId to file) else current.media - slotId
        save(current.copy(media = media, musicEnabled = current.musicEnabled && "music" in media))
        if (old != null && old !in media.values) context.studioFile(old).delete()
    }
    fun applyStyle(raw: String) {
        if (runCatching { StudioStyle.parse(raw) }.isFailure) return message(false)
        save(current.copy(studioJson = raw))
        draft = null
        message(true)
    }
    val assetPicker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { runCatching { context.importStudioAsset(slot, uri) } }
            result.onSuccess { replace(slot, it) }
            message(result.isSuccess)
            busy = false
        }
    }
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    require(uri.scheme == "content")
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        buildString {
                            val buffer = CharArray(2048)
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                require(length + count <= StudioStyle.LIMIT)
                                append(buffer, 0, count)
                            }
                        }
                    }
                }.getOrNull()
            }
            if (raw != null) applyStyle(raw) else message(false)
        }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val raw = current.studioJson
            message(withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(raw) }
                }.isSuccess
            })
        }
    }
    val labels = listOf(R.string.studio_all, R.string.fa_nav_home, R.string.fa_nav_apps,
        R.string.fa_nav_settings, R.string.fa_cd_details, R.string.fa_nav_about, R.string.studio_hero,
        R.string.studio_font, R.string.studio_music).map { stringResource(it) }
    ChoiceRow(stringResource(R.string.studio_slot), null, labels, index, { ManagerPrefIcon("photo") }) { index = it }
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionButton(stringResource(R.string.studio_choose), {
            assetPicker.launch(arrayOf(when (slot) {
                "font" -> "*/*"
                "music" -> "audio/*"
                else -> "image/*"
            }))
        }, Modifier.weight(1f), enabled = !busy)
        if (slot in prefs.media) ActionButton(stringResource(R.string.studio_clear),
            { replace(slot, null) }, Modifier.weight(1f), enabled = !busy)
    }
    if ("music" in prefs.media) ToggleRow(stringResource(R.string.studio_play), checked = prefs.musicEnabled) {
        update(prefs.copy(musicEnabled = it))
    }
    DisclosureRow(stringResource(R.string.studio_import)) { load.launch(arrayOf("application/json", "text/*")) }
    DisclosureRow(stringResource(R.string.studio_export)) { export.launch("ForkAlloy-theme.json") }
    DisclosureRow(stringResource(R.string.studio_edit)) { draft = prefs.studioJson }
    DisclosureRow(stringResource(R.string.studio_reset)) { applyStyle(StudioStyle.EXAMPLE) }
    ManagerSheet(draft != null, stringResource(R.string.studio_edit), { draft = null }) {
        BasicTextField(draft.orEmpty(), { if (it.length <= StudioStyle.LIMIT) draft = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 270.dp).padding(10.dp),
            textStyle = GlasmioTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace, color = GlasmioTheme.colors.content),
            cursorBrush = SolidColor(GlasmioTheme.colors.accent))
        ActionButton(stringResource(R.string.studio_apply), { applyStyle(draft.orEmpty()) },
            Modifier.fillMaxWidth().imePadding())
    }
}
