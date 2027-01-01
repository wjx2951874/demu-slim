package com.handemu.slim.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.handemu.slim.core.GalleryOps
import com.demu.activation.ApkIntegrity
import com.demu.activation.DemuActivationScreen
import com.demu.activation.DemuLicense
import com.handemu.slim.core.Telemetry
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.util.Locale

/** 未激活先走激活页；已激活在每次启动时静默复核一次关注状态。 */
@Composable
fun SlimGate(vm: SlimViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 入口不再看本地那个布尔值：没有服务端签发的凭证就进不去
    var activated by remember {
        androidx.compose.runtime.mutableStateOf(DemuLicense.token(context) != null)
    }
    var notice by remember { androidx.compose.runtime.mutableStateOf("") }
    val repackaged by remember { androidx.compose.runtime.mutableStateOf(ApkIntegrity.isRepackaged(context, "8094F5903A4E198BDDEF79A84636E7F371795CB6ECFF43C00EF9C3277DB71AD7")) }

    LaunchedEffect(activated) {
        if (!activated) return@LaunchedEffect
        Telemetry.event(context, "app_open")

        // 这一版起不再看本地那个布尔值，而是拿服务端签发的设备凭证去问一次。
        // 改包的人删掉下面这段也没用：主界面的入口判断同样依赖这里的状态，
        // 而他能伪造的只有格式，签名过不去。
        if (DemuLicense.token(context).isNullOrBlank()) {
            notice = "这次更新把激活状态绑到了手机上，需要重新激活一次，之前填的账号不用改。"
            activated = false
            return@LaunchedEffect
        }

        when (val r = DemuLicense.verify(context, fresh = true)) {
            is DemuLicense.Result.Ok -> {
                if (r.fan == false) {
                    notice = "核对没通过：这个账号已经不再关注作者了。关注之后重新激活即可恢复。"
                    DemuLicense.clear(context)
                    activated = false
                    Telemetry.event(context, "launch_check_revoked")
                } else {
                    Telemetry.event(context, "launch_check_ok")
                }
            }
            DemuLicense.Result.Offline -> {
                // 连不上先不踢人，本地宽限期过了再要求重新激活
                Telemetry.event(context, "launch_check_offline")
            }
            is DemuLicense.Result.Invalid -> {
                notice = r.message
                DemuLicense.clear(context)
                activated = false
                Telemetry.event(context, "launch_check_revoked")
            }
        }
    }

    if (repackaged) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "安装包校验没通过。\n\n这份副本的签名和官方发布的不一致，说明它被重新打包过，" +
                    "所以不能在这上面激活。请到官方渠道重新下载安装。",
                fontSize = 15.sp,
                lineHeight = 23.sp,
            )
        }
    } else if (activated) {
        SlimApp(vm)
    } else {
        LaunchedEffect(Unit) { vm.refreshRoot(this) }
        DemuActivationScreen(
            device = vm.deviceModel.let { model ->
                val code = Build.DEVICE
                if (code.isNotBlank() && !model.contains(code, ignoreCase = true)) "$model · $code" else model
            },
            android = vm.androidVersion,
            galleryVersion = vm.galleryVersion,
            rootReady = vm.rootReady,
            initialNickname = Telemetry.coolapkName(context).orEmpty(),
            notice = notice,
            onActivate = { nickname, uid ->
                Telemetry.activate(context, nickname, uid)
                notice = ""
                activated = true
            },
            onReport = { event, extra -> Telemetry.event(context, event, extra) },
        )
    }
}

@Composable
fun SlimApp(vm: SlimViewModel) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.appearance) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    MiuixTheme(
        colors = if (dark) darkColorScheme() else lightColorScheme(),
    ) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
        val scrollBehavior = MiuixScrollBehavior()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        LaunchedEffect(Unit) { vm.refreshRoot(scope); vm.checkUpdate(scope) }

        // null / "slim" / "restore" / "purge"
        var pending by remember { mutableStateOf<String?>(null) }
        var hint by remember { mutableStateOf("") }
        // 日志默认只留一行，开始处理时自动展开
        var logExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(vm.busy) { if (vm.busy) logExpanded = true }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = "Demu轻册",
                    largeTitle = "Demu轻册",
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .widthIn(max = 640.dp)
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = paddingValues.calculateTopPadding() + 8.dp,
                        bottom = paddingValues.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "status") {
                        StatusCard(
                            rootReady = vm.rootReady,
                            busy = vm.busy,
                            onClick = { vm.refreshRoot(scope) },
                        )
                    }
                    if (vm.introVisible) {
                        item(key = "explain") { ExplainCard(onClose = { vm.hideIntro() }) }
                    } else {
                        item(key = "explainToggle") {
                            TextButton(
                                text = "查看功能介绍",
                                onClick = { vm.showIntro() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    item(key = "scope") {
                        ScopeCard(
                            days = vm.minAgeDays,
                            onPickAge = { vm.pickAgeDays(it) },
                            includeVideos = vm.includeVideos,
                            includePhotos = vm.includePhotos,
                            onVideos = { vm.updateIncludeVideos(it) },
                            onPhotos = { vm.updateIncludePhotos(it) },
                        )
                    }
                    item(key = "stats") {
                        StatsCard(
                            videoCount = vm.stats.videoLocalCount,
                            videoBytes = vm.stats.videoLocalBytes,
                            videoSyncedCount = vm.stats.videoSyncedCount,
                            videoSynced = vm.stats.videoSyncedBytes,
                            photoCount = vm.stats.photoLocalCount,
                            photoBytes = vm.stats.photoLocalBytes,
                            photoSyncedCount = vm.stats.photoSyncedCount,
                            photoSynced = vm.stats.photoSyncedBytes,
                            includeVideos = vm.includeVideos,
                            includePhotos = vm.includePhotos,
                            pendingCount = vm.stats.pendingFiles,
                            pendingBytes = vm.stats.pendingBytes,
                            dbOk = vm.stats.dbOk,
                            busy = vm.busy,
                            onScan = { vm.scan(scope) },
                            onViewVideos = { vm.loadDetails(scope, true) },
                            onViewPhotos = { vm.loadDetails(scope, false) },
                        )
                    }
                    if (vm.details.isNotEmpty()) {
                        item(key = "details") {
                            DetailCard(
                                title = vm.detailsTitle,
                                rows = vm.details,
                                onOpen = { row -> openMedia(context, row, onError = { msg: String -> vm.log("✗ $msg", SlimViewModel.RED) }) },
                            )
                        }
                    }
                    item(key = "actions") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(text = "操作", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "瘦身不会删除文件：先备份数据库，再把文件移到暂存区，" +
                                        "最后把数据库里的本地路径置空（和官方优化后一样的状态）。",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { pending = "slim" },
                                    enabled = !vm.busy && vm.rootReady,
                                    modifier = Modifier.fillMaxWidth(),
                                    minWidth = 0.dp,
                                    minHeight = 50.dp,
                                    cornerRadius = 25.dp,
                                    insideMargin = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    Text(
                                        text = if (vm.busy) "处理中…" else "一键瘦身",
                                        fontSize = 16.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Button(
                                    onClick = { pending = "restore" },
                                    enabled = !vm.busy && vm.rootReady,
                                    modifier = Modifier.fillMaxWidth(),
                                    minWidth = 0.dp,
                                    minHeight = 48.dp,
                                    cornerRadius = 24.dp,
                                    insideMargin = PaddingValues(0.dp),
                                ) {
                                    Text(
                                        text = "还原（把文件放回原处）",
                                        fontSize = 15.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (vm.stats.pendingFiles <= 0) {
                                            hint = "暂存区现在是空的，没有可清空的文件。先做一次瘦身，再回来清空。"
                                        } else {
                                            pending = "purge"
                                        }
                                    },
                                    enabled = !vm.busy && vm.rootReady,
                                    modifier = Modifier.fillMaxWidth(),
                                    minWidth = 0.dp,
                                    minHeight = 48.dp,
                                    cornerRadius = 24.dp,
                                    insideMargin = PaddingValues(0.dp),
                                ) {
                                    Text(
                                        text = "清空暂存区（彻底删除）",
                                        fontSize = 15.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "log") {
                        LogCard(
                            lines = vm.logs,
                            busy = vm.busy,
                            expanded = logExpanded,
                            onToggle = { logExpanded = !logExpanded },
                        )
                    }
                    item(key = "about") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "作者",
                                summary = "酷安 @${SlimViewModel.COOLAPK_USER}",
                                onClick = { openCoolapk(context) },
                            )
                            ArrowPreference(
                                title = "版本",
                                summary = if (vm.updateChecking) "正在检查…"
                                else "${vm.versionName} · 点这里检查更新",
                                onClick = { vm.checkUpdate(scope, manual = true) },
                            )
                        }
                    }
                }
            }
        }

        if (vm.updateNotice.isNotBlank()) {
            OverlayDialog(
                show = true,
                title = "检查更新",
                summary = vm.updateNotice,
                onDismissRequest = { vm.clearUpdateNotice() },
            ) {
                TextButton(
                    text = "知道了",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { vm.clearUpdateNotice() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        UpdateDialog(
            version = vm.updateVersion,
            currentVersion = vm.versionName,
            sizeText = vm.updateSizeText,
            changelog = vm.updateChangelog,
            downloading = vm.updateDownloading,
            progress = vm.updateProgress,
            error = vm.updateError,
            dark = dark,
            onDismiss = { vm.dismissUpdate() },
            onSkip = { vm.skipUpdate() },
            onStart = { vm.startUpdate(scope) },
        )

        ConfirmDialog(
            show = pending == "slim",
            title = "开始瘦身？",
            summary = "会按下面的范围处理，文件只会被移走，不会删除，随时可以还原。",
            confirmText = "开始",
            onDismiss = { pending = null },
            onConfirm = { vm.slim(scope) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (vm.includeVideos) {
                    DialogLine("视频", "${vm.stats.videoSyncedCount} 个 · ${format(vm.stats.videoSyncedBytes)}")
                }
                if (vm.includePhotos) {
                    DialogLine("照片", "${vm.stats.photoSyncedCount} 个 · ${format(vm.stats.photoSyncedBytes)}")
                }
                DialogLine(
                    "时间门槛",
                    if (vm.minAgeDays <= 0) "不限" else "${vm.minAgeDays} 天前（更新的不动）",
                )
                DialogLine("暂存位置", "/sdcard/DemuSlim/moved")
                Text(
                    text = "处理期间会强制停止小米相册，处理完再打开就行。",
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp),
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }

        ConfirmDialog(
            show = pending == "restore",
            title = "还原？",
            summary = "把暂存区里的文件搬回原位置，并把数据库恢复到第一次处理前的备份。",
            confirmText = "还原",
            onDismiss = { pending = null },
            onConfirm = { vm.restore(scope) },
        ) {
            DialogLine("待还原", "${vm.stats.pendingFiles} 个 · ${format(vm.stats.pendingBytes)}")
        }

        ConfirmDialog(
            show = pending == "purge",
            title = "清空暂存区？",
            summary = "暂存区里的文件会被彻底删除，无法还原。请先确认这些文件在云端能正常下载。",
            confirmText = "删除",
            onDismiss = { pending = null },
            onConfirm = { vm.purge(scope) },
        ) {
            DialogLine("将删除", "${vm.stats.pendingFiles} 个 · ${format(vm.stats.pendingBytes)}")
        }

        if (vm.slimDoneNotice.isNotEmpty()) {
            WindowDialog(
                show = true,
                title = "瘦身完成，检查一下",
                summary = vm.slimDoneNotice,
                onDismissRequest = { vm.clearSlimDone() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { openGalleryApp(context) },
                        modifier = Modifier.weight(1f),
                        minWidth = 0.dp,
                        minHeight = 46.dp,
                        cornerRadius = 23.dp,
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Text(
                            text = "打开相册",
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = { vm.clearSlimDone() },
                        modifier = Modifier.weight(1f),
                        minWidth = 0.dp,
                        minHeight = 46.dp,
                        cornerRadius = 23.dp,
                        insideMargin = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = "知道了",
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (hint.isNotEmpty()) {
            WindowDialog(
                show = true,
                title = "提示",
                summary = hint,
                onDismissRequest = { hint = "" },
            ) {
                Button(
                    onClick = { hint = "" },
                    modifier = Modifier.fillMaxWidth(),
                    minWidth = 0.dp,
                    minHeight = 46.dp,
                    cornerRadius = 23.dp,
                    insideMargin = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = "知道了",
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** miuix 原生弹窗，统一按钮排布 */
@Composable
private fun ConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    detail: @Composable () -> Unit = {},
) {
    WindowDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Column {
            detail()
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    minHeight = 46.dp,
                    cornerRadius = 23.dp,
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Text(
                        text = "取消",
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = { onConfirm(); onDismiss() },
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    minHeight = 46.dp,
                    cornerRadius = 23.dp,
                    insideMargin = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = confirmText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ExplainCard(onClose: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "介绍一下这个工具",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "收起",
                    tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { onClose() },
                )
            }

            Text(
                text = "它要做的事，对应小米相册官方「优化储存空间」的做法：已经备份到云端、超过 30 天没打开过的照片，" +
                    "本地只留一张缩略图，原图留在云端、不再占本地空间。官方只处理照片，门槛固定 30 天，视频没有这个入口。" +
                    "这里把这套思路做成可调版本：天数门槛由你自己设定，处理对象可选视频、照片或两者；" +
                    "视频处理后本地只留索引记录，原文件先移进暂存区，不是脚本批量删文件。",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            )
            SectionTitle("一键瘦身会做什么")
            StepLine("1", "先把相册数据库备份到 /sdcard/DemuSlim/backup，出问题能退回来")
            StepLine("2", "挑出满足两个条件的视频和图片：云端已经有备份、拍摄时间早于设定天数")
            StepLine("3", "强制停止小米相册，把挑中的视频/图片移到 /sdcard/DemuSlim/moved")
            StepLine("4", "数据库里把这些视频/图片的本地路径置空，只留云端索引——相册里照常能看到它们，本地空间就空出来了")

            SectionTitle("每个按钮做什么")
            StepLine("·", "一键瘦身：按上面四步处理，开始前会弹窗确认范围")
            StepLine("·", "还原：把暂存区的视频/图片搬回原位置，数据库也恢复到第一次处理前")
            StepLine("·", "清空暂存区：把 moved 里的视频/图片彻底删除，这一步不可恢复")
            StepLine("·", "视频清单 / 照片清单：列出还占着本地的每一项，点任意一行直接用小米相册打开")
            StepLine("·", "只处理多久之前的：视频和图片只有早于这个天数才会被处理")
            StepLine("·", "包含视频 / 包含照片：决定这次处理哪一类，不勾选就完全不碰")

            SectionTitle("不会做的事")
            StepLine("·", "不删除任何视频或图片，移走的都能还原")
            StepLine("·", "云端没有备份的视频或图片一律不动，避免以后下载不回来")
            StepLine("·", "比设定天数更新的视频或图片不动")
            StepLine("·", "处理那几秒相册会被强制停止，完事重新打开即可")

            SectionTitle("条件")
            StepLine("·", "需要 Root 权限；没有 Root 读不到相册数据库")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 6.dp),
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f),
    )
}

@Composable
private fun StepLine(mark: String, text: String) {
    Row {
        Text(
            text = mark,
            fontSize = 13.sp,
            modifier = Modifier.widthIn(min = 16.dp),
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.72f),
        )
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 直接拉起小米相册首页。 */
private fun openGalleryApp(context: android.content.Context) {
    val launch = android.content.Intent(android.content.Intent.ACTION_MAIN)
        .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        .setPackage("com.miui.gallery")
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(launch) }
        .onFailure {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("content://media"))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
}

/** 酷安直跳个人主页（uid 4112338），装不上就退网页。 */
private fun openCoolapk(context: android.content.Context) {
    val uid = SlimViewModel.COOLAPK_UID
    val urls = listOf(
        "coolapk://com.coolapk.market/user?uid=$uid",
        "https://www.coolapk.com/u/$uid",
    )
    for (u in urls) {
        if (runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            }.getOrDefault(false)
        ) return
    }
}

/** 直接指定一个能处理该类型的应用，避免弹“打开方式”选择框。 */
private fun openMedia(context: android.content.Context, row: GalleryOps.MediaRow, onError: (String) -> Unit) {
    val lower = row.path.lowercase()
    val isVideo = lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".mov") ||
        lower.endsWith(".webm") || lower.endsWith(".3gp") || lower.endsWith(".avi")
    val mime = if (isVideo) "video/*" else "image/*"
    try {
        val file = java.io.File(row.path)
        if (!file.exists()) {
            onError("文件已不存在：${row.path.substringAfterLast('/')}")
            return
        }
        val uri = FileProvider.getUriForFile(context, "com.handemu.slim.fileprovider", file)
        val base = android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)

        // 依次锁定具体应用：小米相册 → 小米视频 → 系统图库 → 任意一个（这时才会弹选择框）
        val targets = listOf("com.miui.gallery", "com.miui.videoplayer", "com.miui.player", "com.android.gallery3d")
        for (pkg in targets) {
            val intent = android.content.Intent(base).setPackage(pkg)
            if (context.packageManager.resolveActivity(intent, 0) != null) {
                context.startActivity(intent)
                return
            }
        }
        context.startActivity(base)
    } catch (t: Throwable) {
        onError(t.message ?: "打开失败")
    }
}

@Composable
private fun StatusCard(
    rootReady: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val visual = if (rootReady) RootReadyCard() else RootMissingCard()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = visual.background),
        onClick = onClick,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)) {
            Icon(
                imageVector = visual.icon,
                contentDescription = null,
                tint = visual.tint,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 27.dp, y = 31.dp)
                    .size(110.dp),
            )
            Column(
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 120.dp, bottom = 14.dp),
            ) {
                Text(text = visual.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(1.dp))
                Text(text = visual.summary, fontSize = 15.sp)
            }
        }
    }
}

private data class StatusVisual(
    val background: Color,
    val title: String,
    val summary: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
)

@Composable
private fun RootReadyCard(): StatusVisual = StatusVisual(
    background = if (isSystemInDarkTheme()) Color(0xFF1A3825) else Color(0xFFDFFAE4),
    title = "已获得 Root 权限",
    summary = "可以读写相册数据库了",
    icon = Icons.Rounded.CheckCircleOutline,
    tint = Color(0xFF36D167),
)

@Composable
private fun RootMissingCard(): StatusVisual = StatusVisual(
    background = if (isSystemInDarkTheme()) Color(0xFF3E2F1B) else Color(0xFFFFF0DB),
    title = "未获得 Root 权限",
    summary = "请到 KernelSU / Magisk 管理器里给「Demu轻册」打开 Root，再回来点这里重新检测",
    icon = Icons.Rounded.RemoveCircleOutline,
    tint = Color(0xFFF5A623),
)

@Composable
private fun InfoItem(title: String, value: String) {
    Column {
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Text(
            text = value,
            modifier = Modifier.padding(top = 2.dp),
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.68f),
        )
    }
}

@Composable
private fun StatsCard(
    videoCount: Int,
    videoBytes: Long,
    videoSyncedCount: Int,
    videoSynced: Long,
    photoCount: Int,
    photoBytes: Long,
    photoSyncedCount: Int,
    photoSynced: Long,
    includeVideos: Boolean,
    includePhotos: Boolean,
    pendingCount: Int,
    pendingBytes: Long,
    dbOk: Boolean,
    busy: Boolean,
    onScan: () -> Unit,
    onViewVideos: () -> Unit,
    onViewPhotos: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (includeVideos) {
                InfoItem(
                    title = "本地视频（正在占空间）",
                    value = if (dbOk) "$videoCount 个 · ${format(videoBytes)}" else "—",
                )
                InfoItem(
                    title = "其中可瘦身",
                    value = if (dbOk) {
                        if (videoSyncedCount > 0) "$videoSyncedCount 个 · ${format(videoSynced)}"
                        else "0 个（都不符合条件）"
                    } else "—",
                )
            }
            if (includePhotos) {
                InfoItem(
                    title = "本地图片（正在占空间）",
                    value = if (dbOk) "$photoCount 个 · ${format(photoBytes)}" else "—",
                )
                InfoItem(
                    title = "其中可瘦身",
                    value = if (dbOk) {
                        if (photoSyncedCount > 0) "$photoSyncedCount 个 · ${format(photoSynced)}"
                        else "0 个（都不符合条件）"
                    } else "—",
                )
            }
            if (!includeVideos && !includePhotos) {
                Text(
                    text = "还没有勾选处理类型，先在上面「处理范围」里勾上视频或图片",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                )
            }
            InfoItem(
                title = "暂存区（已移出的文件）",
                value = if (pendingCount > 0) "$pendingCount 个 · ${format(pendingBytes)}" else "空",
            )
            Text(
                text = "“可瘦身”= 云端已备份 + 早于时间门槛；两者缺一个都不会动。",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
            TextButton(
                text = if (busy) "处理中…" else "重新检查",
                enabled = !busy,
                onClick = onScan,
                modifier = Modifier.fillMaxWidth(),
            )
            if (includeVideos || includePhotos) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (includeVideos) {
                        TextButton(
                            text = "视频清单",
                            enabled = !busy,
                            onClick = onViewVideos,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (includePhotos) {
                        TextButton(
                            text = "图片清单",
                            enabled = !busy,
                            onClick = onViewPhotos,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private val AGE_OPTIONS = listOf(1, 3, 5, 7, 30, 0)

private fun ageLabel(days: Int) = if (days <= 0) "不限" else "$days 天前"

@Composable
private fun ScopeCard(
    days: Int,
    onPickAge: (Int) -> Unit,
    includeVideos: Boolean,
    includePhotos: Boolean,
    onVideos: (Boolean) -> Unit,
    onPhotos: (Boolean) -> Unit,
) {
    val index = AGE_OPTIONS.indexOf(days).let { if (it < 0) 1 else it }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                Text(text = "处理范围", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "只有勾选的类型、且拍摄于时间门槛之前的，才会被处理",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 2.dp),
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                )
            }
            OverlayDropdownPreference(
                items = AGE_OPTIONS.map { ageLabel(it) },
                selectedIndex = index,
                title = "只处理多久之前的",
                onSelectedIndexChange = { onPickAge(AGE_OPTIONS[it]) },
            )
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                Text(
                    text = "处理类型",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                )
            }
            CheckboxPreference(
                title = "视频",
                checked = includeVideos,
                onCheckedChange = onVideos,
                summary = "移走后播放需重新从云端下载",
            )
            CheckboxPreference(
                title = "图片",
                checked = includePhotos,
                onCheckedChange = onPhotos,
                summary = "多数已被官方优化过，一般不用再处理",
            )
        }
    }
}

private val APPEARANCE_OPTIONS = listOf("跟随系统", "浅色", "深色")

@Composable
private fun AppearanceCard(index: Int, onPick: (Int) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        OverlayDropdownPreference(
            items = APPEARANCE_OPTIONS,
            selectedIndex = index.coerceIn(0, 2),
            title = "外观",
            summary = "浅色 / 深色 / 跟随系统",
            onSelectedIndexChange = onPick,
        )
    }
}

@Composable
private fun DetailCard(
    title: String,
    rows: List<GalleryOps.MediaRow>,
    onOpen: (GalleryOps.MediaRow) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "点任意一行，直接用小米相册打开这个文件",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0B1220))
                    .padding(10.dp),
            ) {
                LazyColumn(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(rows) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpen(row) }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.path.substringAfterLast('/'),
                                    fontSize = 13.sp,
                                    color = Color(0xFFFFFFFF),
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${format(row.size)} · ${dateOf(row.dateTaken)} · ${when {
                                            row.eligible -> "可瘦身"
                                            !row.synced -> "云端没备份，不动"
                                            else -> "太新，跳过"
                                        }}",
                                    fontSize = 11.sp,
                                    color = when {
                                            row.eligible -> Color(0xFF5FD68A)
                                            !row.synced -> Color(0xFFFFC94D)
                                            else -> Color(0xFF8A8F98)
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun dateOf(ms: Long): String = if (ms <= 0) "未知时间" else
    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(java.util.Date(ms))

@Composable
private fun LogCard(
    lines: List<LogLine>,
    busy: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val last = lines.lastOrNull()
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "运行日志", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        if (busy) {
                            Text(
                                text = "  ·  进行中",
                                fontSize = 13.sp,
                                color = Color(0xFFF5A623),
                            )
                        }
                    }
                    Text(
                        text = last?.text ?: "还没有记录",
                        modifier = Modifier.padding(top = 3.dp),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
                Text(
                    text = if (expanded) "收起" else "展开",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                LogPanel(lines = lines, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LogPanel(lines: List<LogLine>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    Column(
        modifier = modifier
            .height(240.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0B1220))
            .padding(12.dp),
    ) {
        SelectionContainer {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp),
            ) {
                items(lines) { line ->
                    Text(
                        text = line.text,
                        color = Color(line.color),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

private fun format(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.2f GB", bytes.toDouble() / (1L shl 30))
    bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f MB", bytes.toDouble() / (1L shl 20))
    else -> "${bytes / 1024} KB"
}
