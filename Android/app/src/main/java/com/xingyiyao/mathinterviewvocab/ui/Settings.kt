package com.xingyiyao.mathinterviewvocab.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import com.xingyiyao.mathinterviewvocab.updates.UpdateUiState
import java.util.Locale
import kotlin.math.abs

internal fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

val SpeedOptions = listOf(0.75 to "慢速", 1.0 to "正常", 1.25 to "快速")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    update: UpdateUiState,
    viewModel: AppViewModel,
    onToggleThemeWithOrigin: ((Offset, Boolean) -> Unit)? = null,
) {
    val activity = LocalContext.current.findActivity()
    var resetConfirm by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportProgress(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importProgress(uri)
    }
    var showNotes by remember { mutableStateOf(false) }
    var accentRipple by remember { mutableIntStateOf(0) }
    var accentOrigin by remember { mutableIntStateOf(0) }
    var themeRipple by remember { mutableIntStateOf(0) }
    var themeOrigin by remember { mutableIntStateOf(0) }
    var lightRowCenter by remember { mutableStateOf(Offset(540f, 320f)) }
    var darkRowCenter by remember { mutableStateOf(Offset(540f, 400f)) }
    val updater = viewModel.updater
    val previewText = voicePreviewText(state.terms)
    val updateBusy = update.status in setOf("checking", "downloading", "verifying", "installing")
    ReadingColumn(maxWidth = 560.dp) {
        SectionHeading("设置", "外观主题、英语发音、软件更新与本地数据。")
        AcademicCard {
            Text("界面主题", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            BoxWithOrigin(onCenter = { lightRowCenter = it }) {
                ChoiceRow(
                    label = "浅色学术纸面",
                    selected = !state.screen.darkTheme,
                    onSelect = {
                        themeOrigin = 0
                        themeRipple += 1
                        if (onToggleThemeWithOrigin != null) {
                            onToggleThemeWithOrigin(lightRowCenter, false)
                        } else {
                            viewModel.toggleTheme(false)
                        }
                    },
                    supporting = "明亮纸张底色与深蓝墨字",
                    rippleSignal = themeRipple,
                    rippleDistance = abs(0 - themeOrigin),
                )
            }
            BoxWithOrigin(onCenter = { darkRowCenter = it }) {
                ChoiceRow(
                    label = "深色静谧夜读",
                    selected = state.screen.darkTheme,
                    onSelect = {
                        themeOrigin = 1
                        themeRipple += 1
                        if (onToggleThemeWithOrigin != null) {
                            onToggleThemeWithOrigin(darkRowCenter, true)
                        } else {
                            viewModel.toggleTheme(true)
                        }
                    },
                    supporting = "墨蓝护眼暗底，以触点为圆心柔和扩散换页",
                    rippleSignal = themeRipple,
                    rippleDistance = abs(1 - themeOrigin),
                )
            }
        }
        AcademicCard {
            Text("英语发音", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            Text("默认口音", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
            ChoiceRow(
                label = "美式英语",
                selected = state.settings.accent == "en-US",
                onSelect = {
                    accentOrigin = 0
                    accentRipple += 1
                    viewModel.saveSettings(state.settings.copy(accent = "en-US"))
                },
                enabled = !state.busy,
                supporting = "American English",
                rippleSignal = accentRipple,
                rippleDistance = abs(0 - accentOrigin),
            )
            ChoiceRow(
                label = "英式英语",
                selected = state.settings.accent == "en-GB",
                onSelect = {
                    accentOrigin = 1
                    accentRipple += 1
                    viewModel.saveSettings(state.settings.copy(accent = "en-GB"))
                },
                enabled = !state.busy,
                supporting = "British English",
                rippleSignal = accentRipple,
                rippleDistance = abs(1 - accentOrigin),
            )
            Text("朗读语速（拖动滑杆或点击刻度）", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
            SnapPhysicsSlider(
                options = SpeedOptions,
                selected = state.settings.speed,
                onSelect = { viewModel.saveSettings(state.settings.copy(speed = it)) },
                enabled = !state.busy,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { previewText?.let { viewModel.speak(it, "en-US") } },
                    enabled = previewText != null,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(previewText != null),
                ) { Text("试听美式") }
                OutlinedButton(
                    onClick = { previewText?.let { viewModel.speak(it, "en-GB") } },
                    enabled = previewText != null,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(previewText != null),
                ) { Text("试听英式") }
                TextButton(
                    onClick = viewModel::stopSpeech,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("停止朗读") }
            }
            HorizontalDivider(color = Academic.Grid)
            Text("Kokoro 自然语音 · 完全离线", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
            Text(
                "内置 2328 段英美音频，学习和发音无需联网。只播放已收录的完整词组和选中片段；缺少音频时会明确提示，不联网补音，也不切换系统机械语音。",
                color = Academic.Muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        AcademicCard {
            Text("软件更新", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            Text("当前版本 " + update.currentVersion, color = Academic.Muted)
            if (update.availableVersion != null) Text(
                "GitHub 正式版 " + update.availableVersion,
                style = MaterialTheme.typography.titleMedium,
                color = Academic.Ink,
            )
            Text("更新线路", style = MaterialTheme.typography.titleSmall, color = Academic.Ink)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "auto" to "智能多线加速",
                    "mirror" to "加速镜像优先",
                    "direct" to "GitHub 直连",
                ).forEach { (mode, label) ->
                    ElasticTagChip(
                        label = label,
                        selected = update.routeMode == mode,
                        compact = true,
                        onClick = { if (!updateBusy) updater.setRouteMode(mode) },
                    )
                }
            }
            Text(
                update.message.ifBlank { "仅在你点击时检查 GitHub 正式版，不在启动时联网；支持多线择优、镜像加速与断点续传。" },
                color = if (update.status == "error") Academic.Error else Academic.Muted,
            )
            if (update.activeRouteLabel.isNotBlank() && update.status in setOf("current", "available", "unavailable", "ready")) {
                Text(
                    "本次使用线路：${update.activeRouteLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Academic.Blue,
                )
            }
            if (update.status in setOf("downloading", "verifying")) {
                if (update.totalBytes > 0) {
                    MasteryLine(update.downloadedBytes.toDouble() / update.totalBytes)
                    Text(
                        formatDownloadDetail(update),
                        style = MaterialTheme.typography.bodySmall,
                        color = Academic.Muted,
                    )
                } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = updater::check,
                    enabled = !updateBusy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!updateBusy),
                ) { Text(if (update.status == "error") "重新检查" else "检查更新") }
                if (update.canDownload) Button(
                    onClick = updater::download,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(),
                ) {
                    Text(if (update.status == "error") "重试下载" else "下载更新")
                }
                if (update.status in setOf("checking", "downloading", "verifying")) {
                    TextButton(onClick = updater::cancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") }
                }
                if (update.canInstall && activity != null) Button(
                    onClick = { updater.requestInstall(activity) },
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(),
                ) { Text("安装更新") }
                if (update.needsInstallPermission && activity != null) OutlinedButton(
                    onClick = { updater.openInstallPermission(activity) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("允许此来源安装") }
                if (update.needsUserConfirmation && activity != null) Button(
                    onClick = { updater.continueInstall(activity) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("继续系统安装") }
                if (activity != null) TextButton(
                    onClick = { updater.openReleaseNotes(activity) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("打开发布页面") }
            }
            if (update.notes.isNotBlank()) {
                ExpandableSection(
                    title = if (showNotes) "收起更新说明" else "查看更新说明",
                    expanded = showNotes,
                    onToggle = { showNotes = !showNotes },
                ) {
                    Text(update.notes, style = MaterialTheme.typography.bodyMedium, color = Academic.Ink)
                }
            }
            Text(
                "安装前核对大小、SHA-256、包名、签名与版本。安装由系统请求你确认；拒绝或取消不会清除学习记录。",
                style = MaterialTheme.typography.bodySmall,
                color = Academic.Muted,
            )
        }
        AcademicCard {
            Text("本地学习数据", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            Text(
                "收藏、错题、掌握状态和答题记录仅保存在本机。相同签名的覆盖更新会保留记录；卸载应用会删除本机数据。" +
                    "换设备时可导出为 progress.json，再在另一台设备（含 macOS／Windows 版）导入合并，不经过任何服务器。",
                color = Academic.Muted,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val date = java.time.LocalDate.now().toString().replace("-", "")
                        exportLauncher.launch("MathInterviewVocab-progress-$date.json")
                    },
                    enabled = !state.busy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
                ) { Text("导出学习记录") }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    enabled = !state.busy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
                ) { Text("导入并合并") }
            }
            state.transferMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Academic.Ink) }
            OutlinedButton(
                onClick = { resetConfirm = true },
                enabled = !state.busy,
                modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
            ) { Text("重置学习记录", color = Academic.Error) }
        }
        Text(
            "数学面试词汇 · Android\n不含账号、广告或跨端同步。",
            color = Academic.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (resetConfirm) AlertDialog(
        onDismissRequest = { resetConfirm = false },
        title = { Text("重置学习记录？") },
        text = { Text("将清除本机收藏、错题、掌握状态和答题记录，保留发音设置及检测偏好。此操作不能在应用中撤销。") },
        confirmButton = {
            TextButton(onClick = { resetConfirm = false; viewModel.resetProgress() }) {
                Text("确认重置", color = Academic.Error)
            }
        },
        dismissButton = { TextButton(onClick = { resetConfirm = false }) { Text("取消") } },
    )
}

@Composable
private fun BoxWithOrigin(
    onCenter: (Offset) -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            onCenter(Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f))
        },
    ) {
        content()
    }
}

internal fun formatBytes(bytes: Long): String = String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)

internal fun formatSpeed(bytesPerSecond: Long): String = when {
    bytesPerSecond >= 1_048_576L -> String.format(Locale.ROOT, "%.1f MB/s", bytesPerSecond / 1_048_576.0)
    bytesPerSecond >= 1024L -> "${bytesPerSecond / 1024L} KB/s"
    bytesPerSecond > 0L -> "$bytesPerSecond B/s"
    else -> ""
}

internal fun formatDownloadDetail(update: UpdateUiState): String {
    val pct = if (update.totalBytes > 0L) ((update.downloadedBytes * 100L) / update.totalBytes).coerceIn(0L, 100L) else 0L
    val speed = formatSpeed(update.speedBytesPerSecond)
    return buildList {
        add("$pct% · ${formatBytes(update.downloadedBytes)} / ${formatBytes(update.totalBytes)}")
        if (speed.isNotEmpty()) add(speed)
        if (update.activeRouteLabel.isNotBlank()) add(update.activeRouteLabel)
    }.joinToString(" · ")
}

internal fun formatDownloadBanner(update: UpdateUiState): String = when (update.status) {
    "verifying" -> "正在校验新版本安装包与签名…"
    "ready" -> "新版本 ${update.availableVersion.orEmpty()} 已就绪，可安装"
    else -> {
        val pct = if (update.totalBytes > 0L) ((update.downloadedBytes * 100L) / update.totalBytes).coerceIn(0L, 100L) else 0L
        val speed = formatSpeed(update.speedBytesPerSecond)
        buildList {
            add("后台下载更新 ${update.availableVersion.orEmpty()}：$pct%")
            if (speed.isNotEmpty()) add(speed)
            if (update.activeRouteLabel.isNotBlank()) add(update.activeRouteLabel)
        }.joinToString(" · ")
    }
}
