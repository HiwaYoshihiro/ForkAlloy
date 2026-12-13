package io.github.nexalloy.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.runtime.Composable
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
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixDiagnosticsSheet(
    show: Boolean,
    serviceInfo: ForkAlloyServiceInfo?,
    installedPackages: Set<String>,
    onRefreshServiceInfo: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val scope = rememberCoroutineScope()

    val detailedVersions by produceState<Map<String, InstalledPackageVersionInfo>>(
        initialValue = emptyMap(),
        show,
        installedPackages,
    ) {
        if (show) {
            value = withContext(Dispatchers.IO) {
                DiagnosticsHelper.readInstalledVersions(
                    appContext,
                    appPatchConfigurations.map { it.packageName },
                )
            }
        }
    }

    var loadingRootPkg by remember { mutableStateOf<String?>(null) }
    var loadedRootReport by remember { mutableStateOf<AppDiagnosticFiles?>(null) }
    var emptyRootPkg by remember { mutableStateOf<String?>(null) }

    val fullTextReport = remember(serviceInfo, detailedVersions, show) {
        if (!show) "" else DiagnosticsHelper.formatDiagnosticsReport(serviceInfo, detailedVersions)
    }

    OverlayBottomSheet(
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
            Card(Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = stringResource(R.string.fa_diag_framework),
                    summary = if (serviceInfo != null) {
                        "${serviceInfo.frameworkName} ${serviceInfo.frameworkVersion} · API v${serviceInfo.apiVersion}"
                    } else {
                        stringResource(R.string.fa_status_preview)
                    },
                    startAction = { MiuixPrefIcon(if (serviceInfo != null) MiuixIcons.Ok else MiuixIcons.Lock) },
                    endActions = {
                        IconButton(onClick = onRefreshServiceInfo) {
                            Icon(
                                MiuixIcons.Refresh,
                                contentDescription = stringResource(R.string.fa_cd_refresh),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                )
                if (serviceInfo != null) {
                    BasicComponent(
                        title = stringResource(R.string.fa_scope_title),
                        summary = "${serviceInfo.scope.size} / ${appPatchConfigurations.size}",
                    )
                }
            }

            if (serviceInfo != null) {
                val running = serviceInfo.runningTargets
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = stringResource(R.string.fa_diag_running_targets, running.size),
                        summary = if (running.isEmpty()) stringResource(R.string.fa_diag_no_running) else null,
                    )
                    running.forEach { target ->
                        val installed = detailedVersions[target.packageName]
                        val mismatch = installed != null && (
                            target.isStale ||
                                (target.loadedVersionCode > 0L && target.loadedVersionCode != installed.versionCode)
                            )
                        BasicComponent(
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
                                    MiuixTagPill("STALE", Color(0xFFD97706))
                                } else {
                                    MiuixTagPill(target.stateName, MiuixTheme.colorScheme.primary)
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
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = stringResource(R.string.fa_diag_root_report),
                        summary = loadingRootPkg?.let { stringResource(R.string.fa_diag_root_loading, it) }
                            ?: emptyRootPkg?.let { stringResource(R.string.fa_diag_root_empty, it) },
                    )
                    inspectableApps.take(8).forEach { app ->
                        ArrowPreference(
                            title = app.appName,
                            summary = app.packageName,
                            onClick = {
                                emptyRootPkg = null
                                loadingRootPkg = app.packageName
                                scope.launch {
                                    val files = DiagnosticsHelper.readRootAppReportAsync(app.packageName)
                                    loadingRootPkg = null
                                    if (files == null) {
                                        loadedRootReport = null
                                        emptyRootPkg = app.packageName
                                    } else {
                                        loadedRootReport = files
                                    }
                                }
                            },
                        )
                    }
                }
            }

            val rootReport = loadedRootReport
            if (rootReport != null) {
                Card(Modifier.fillMaxWidth()) {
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
                                style = MiuixTheme.textStyles.headline1,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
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
                                style = MiuixTheme.textStyles.footnote1,
                                color = if (rootReport.hookMissCount > 0) Color(0xFFD97706) else MiuixTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = (rootReport.reportText ?: rootReport.diagnosticsJsonText.orEmpty()).take(4000),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
                Button(
                    onClick = { copyToClipboard(context, "ForkAlloy Diagnostics", fullTextReport) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(R.string.fa_action_copy), color = MiuixTheme.colorScheme.onPrimary)
                }
                TextButton(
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

    Card(Modifier.fillMaxWidth()) {
        ArrowPreference(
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
            startAction = { MiuixPrefIcon(MiuixIcons.Info) },
            onClick = {
                if (loading) return@ArrowPreference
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
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState()),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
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
