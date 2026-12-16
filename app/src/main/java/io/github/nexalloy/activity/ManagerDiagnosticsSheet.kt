package io.github.nexalloy.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ManagerDiagnosticsSheet(
    show: Boolean,
    serviceInfo: ForkAlloyServiceInfo?,
    installedPackages: Set<String>,
    onRefreshServiceInfo: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val detailedVersions by produceState<Map<String, InstalledPackageVersionInfo>>(
        initialValue = emptyMap(),
        show,
        installedPackages,
    ) {
        if (show) {
            value = withContext(Dispatchers.IO) {
                DiagnosticsHelper.readInstalledVersions(
                    appContext,
                    appPatchConfigurations.map { it.packageName }.filter { it in installedPackages },
                )
            }
        }
    }

    var loadingRootPkg by remember(show) { mutableStateOf<String?>(null) }
    var loadedRootReport by remember(show) { mutableStateOf<AppDiagnosticFiles?>(null) }
    var emptyRootPkg by remember(show) { mutableStateOf<String?>(null) }
    var expanded by remember(show) { mutableStateOf(false) }
    LaunchedEffect(loadingRootPkg, show) {
        val pkg = loadingRootPkg ?: return@LaunchedEffect
        val files = DiagnosticsHelper.readRootAppReportAsync(pkg)
        loadedRootReport = files
        emptyRootPkg = pkg.takeIf { files == null }
        loadingRootPkg = null
    }

    val fullTextReport = remember(serviceInfo, detailedVersions, show) {
        if (!show) "" else DiagnosticsHelper.formatDiagnosticsReport(serviceInfo, detailedVersions)
    }

    ManagerSheet(
        show = show,
        title = stringResource(R.string.fa_diag_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel(Modifier.fillMaxWidth()) {
                ValueRow(
                    title = stringResource(R.string.fa_diag_framework),
                    summary = if (serviceInfo != null) {
                        "${serviceInfo.frameworkName} ${serviceInfo.frameworkVersion} · API v${serviceInfo.apiVersion}"
                    } else {
                        stringResource(R.string.fa_status_preview)
                    },
                    startAction = { ManagerPrefIcon(if (serviceInfo != null) "checkmark" else "lock") },
                    endActions = {
                        GlasmioIconButton(onClick = onRefreshServiceInfo) {
                            SfIcon(
                                "arrow.clockwise",
                                contentDescription = stringResource(R.string.fa_cd_refresh),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                )
                if (serviceInfo != null) {
                    ValueRow(
                        title = stringResource(R.string.fa_scope_title),
                        summary = "${serviceInfo.scope.size} / ${appPatchConfigurations.size}",
                    )
                }
            }

            if (serviceInfo != null) {
                val running = serviceInfo.runningTargets
                Panel(Modifier.fillMaxWidth()) {
                    ValueRow(
                        title = stringResource(R.string.fa_diag_running_targets, running.size),
                        summary = if (running.isEmpty()) stringResource(R.string.fa_diag_no_running) else null,
                    )
                    running.forEach { target ->
                        val installed = detailedVersions[target.packageName]
                        val mismatch = installed != null && (
                            target.isStale ||
                                (target.loadedVersionCode > 0L && target.loadedVersionCode != installed.versionCode)
                            )
                        ValueRow(
                            title = target.processName,
                            summary = if (mismatch) {
                                stringResource(
                                    R.string.fa_diag_version_mismatch,
                                    target.loadedVersionCode,
                                    installed.versionCode,
                                )
                            } else {
                                "PID ${target.pid} · ${target.stateName}"
                            },
                            endActions = {
                                if (mismatch) {
                                    ManagerTagPill("STALE", Color(0xFFD97706))
                                } else {
                                    ManagerTagPill(target.stateName, MaterialTheme.colorScheme.primary)
                                }
                            },
                        )
                    }
                }
            }

            val inspectableApps = remember(installedPackages, serviceInfo) {
                appPatchConfigurations.filter { app ->
                    app.packageName in installedPackages &&
                        (serviceInfo == null || app.packageName in serviceInfo.scope)
                }
            }
            if (inspectableApps.isNotEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    ValueRow(
                        title = stringResource(R.string.fa_diag_root_report),
                        summary = loadingRootPkg?.let { stringResource(R.string.fa_diag_root_loading, it) }
                            ?: emptyRootPkg?.let { stringResource(R.string.fa_diag_root_empty, it) },
                    )
                    val visible = if (expanded) inspectableApps else inspectableApps.take(8)
                    visible.forEach { app ->
                        DisclosureRow(
                            title = app.appName,
                            summary = app.packageName,
                            onClick = {
                                emptyRootPkg = null
                                loadedRootReport = null
                                loadingRootPkg = app.packageName
                            },
                        )
                    }
                    if (visible.size < inspectableApps.size) {
                        DisclosureRow(
                            title = stringResource(R.string.fa_diag_show_all, inspectableApps.size),
                            onClick = { expanded = true },
                        )
                    }
                }
            }

            val rootReport = loadedRootReport
            if (rootReport != null) {
                Panel(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = rootReport.packageName,
                                style = GlasmioTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ActionButton(
                                text = stringResource(R.string.fa_action_copy),
                                onClick = {
                                    copyToClipboard(
                                        context,
                                        "ForkAlloy Hook Report",
                                        rootReport.reportText ?: rootReport.diagnosticsJsonText.orEmpty(),
                                    )
                                },
                            )
                        }
                        if (rootReport.status != null) {
                            Text(
                                text = stringResource(
                                    R.string.fa_diag_root_summary,
                                    rootReport.status,
                                    rootReport.cacheHits,
                                    rootReport.cacheHits + rootReport.cacheMisses,
                                    rootReport.hookMissCount,
                                ),
                                style = GlasmioTheme.typography.bodySmall,
                                color = if (rootReport.hookMissCount > 0) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = (rootReport.reportText ?: rootReport.diagnosticsJsonText.orEmpty()).take(4000),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlasmioButton(
                    onClick = { copyToClipboard(context, "ForkAlloy Diagnostics", fullTextReport) },
                    modifier = Modifier.weight(1f),
                    emphasis = GlassEmphasis.Prominent,
                ) {
                    Text(stringResource(R.string.fa_action_copy), color = MaterialTheme.colorScheme.onPrimary)
                }
                ActionButton(
                    text = stringResource(R.string.fa_action_share),
                    onClick = {
                        runCatching {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "ForkAlloy Diagnostics")
                                putExtra(Intent.EXTRA_TEXT, fullTextReport)
                            }
                            context.startActivity(Intent.createChooser(share, "ForkAlloy Diagnostics"))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun RootAppReportInlineCard(
    packageName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember(packageName) { mutableStateOf(false) }
    var report by remember(packageName) { mutableStateOf<AppDiagnosticFiles?>(null) }
    var checkedEmpty by remember(packageName) { mutableStateOf(false) }

    Panel(Modifier.fillMaxWidth()) {
        DisclosureRow(
            title = stringResource(R.string.fa_diag_root_report),
            summary = when {
                loading -> stringResource(R.string.fa_diag_root_loading, packageName)
                report?.status != null -> stringResource(
                    R.string.fa_diag_root_summary,
                    report!!.status!!,
                    report!!.cacheHits,
                    report!!.cacheHits + report!!.cacheMisses,
                    report!!.hookMissCount,
                )
                checkedEmpty -> stringResource(R.string.fa_diag_root_empty, packageName)
                else -> "/data/user/0/$packageName/files/"
            },
            startAction = { ManagerPrefIcon("info.circle") },
            onClick = {
                if (loading) return@DisclosureRow
                loading = true
                checkedEmpty = false
                scope.launch {
                    val result = DiagnosticsHelper.readRootAppReportAsync(packageName)
                    loading = false
                    report = result
                    checkedEmpty = result == null
                }
            },
        )
        val body = report?.reportText ?: report?.diagnosticsJsonText
        if (!body.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = body.take(3500),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState()),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ActionButton(
                        text = stringResource(R.string.fa_action_copy),
                        onClick = { copyToClipboard(context, "ForkAlloy Hook Report", body) },
                    )
                    Spacer(Modifier.width(4.dp))
                }
            }
        }
    }
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, context.getString(R.string.fa_copied_to_clipboard), Toast.LENGTH_SHORT).show()
}
