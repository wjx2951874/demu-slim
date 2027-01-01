package com.handemu.slim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handemu.slim.core.DemuLicense
import com.handemu.slim.core.FanClaim
import com.handemu.slim.core.Telemetry
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 激活门禁：说明、规则、作者、填昵称或 UID、勾协议、校验通过才进主界面。
 * 协议用系统弹窗样式，读完点「同意」才记到本地。
 */
@Composable
fun ActivationScreen(
    device: String,
    android: String,
    galleryVersion: String = "读取中…",
    rootReady: Boolean = false,
    initialNickname: String = "",
    notice: String = "",
    onActivate: (nickname: String, uid: String?) -> Unit,
    onReport: (String, Map<String, String>) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val warnBg = if (dark) Color(0xFF3B3117) else Color(0xFFFFF3D1)
    val warnFg = if (dark) Color(0xFFEAD9AB) else Color(0xFF5C4600)
    var nickname by remember { mutableStateOf(initialNickname) }
    var consent by remember { mutableStateOf(Telemetry.hasAgreed(context)) }
    var message by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    // 第一步查过粉丝后会拿到一个 10 分钟有效的待验证标记，非空即进入第二步
    var claim by remember { mutableStateOf<FanClaim.Started?>(null) }
    var showUidHelp by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        onReport("activation_open", emptyMap())
    }

    MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        val behavior = MiuixScrollBehavior()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = "激活",
                    largeTitle = "激活 Demu轻册",
                    scrollBehavior = behavior,
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(behavior.nestedScrollConnection)
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            ) {
                if (notice.isNotEmpty()) {
                    SectionLabel("提醒")
                    Card(colors = CardDefaults.defaultColors(color = warnBg)) {
                        Text(
                            modifier = Modifier.padding(16.dp),
                            text = notice,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = warnFg,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                SectionLabel("本机")
                DeviceSummary(
                    device = device,
                    android = android,
                    galleryVersion = galleryVersion,
                    rootReady = rootReady,
                )

                Spacer(Modifier.height(10.dp))
                SectionLabel("为什么要求激活")
                Card {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                        Text(
                            text = "这个工具会用 root 直接改小米相册的数据库。官方「优化储存空间」的处理对象是照片：" +
                                "已经备份到云端、并且超过 30 天没有打开过的照片，处理后本地只保留一张缩略图，" +
                                "原图留在云端、不再占本地空间；官方不处理视频，时间门槛也固定为 30 天。" +
                                "本应用按同一套思路实现，但时间门槛可以自己设定，比官方更早或更晚都能处理；" +
                                "处理对象也可以自己选：只处理视频、只处理照片，或者两类一起处理。" +
                                "处理后本地只留索引记录，原文件先移进暂存区，相册里照常看得到条目。" +
                                "要求先激活，是希望把工具交到看得懂风险、愿意为自己设备负责的人手里，" +
                                "同时挡掉那些不清楚后果、只想随手试一下，或者拿去批量转发、倒卖和滥用的人。",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        Text(
                            text = "激活即表示你已阅读并同意下方的《用户协议与隐私政策》：一切操作风险由你自行承担，" +
                                "作者不对使用后果负责。",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            text = "查看《用户协议与隐私政策》",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .clickable {
                                    onReport("open_agreement", emptyMap())
                                    showAgreement = true
                                },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                SectionLabel("激活规则（请务必看清）")
                Card(colors = CardDefaults.defaultColors(color = warnBg)) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "激活资格与账号、设备绑定",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = warnFg,
                        )
                        Text(
                            text = "① 激活与您填写的抖音账号、这台设备绑定，仅限本人使用，不可转借、代激活或转卖。",
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = warnFg,
                        )
                        Text(
                            text = "② 请用本人的抖音账号激活。激活记录可以回溯到账号与设备，查实冒用后取消资格。",
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = warnFg,
                        )
                        Text(
                            text = "③ 关注是激活的前提，不是可选项。以后取关时，例行核对会把账号移出名单，工具退回激活页，" +
                                "并把该账号或设备列入黑名单；黑名单对作者名下同样采用激活方案的应用一并生效，" +
                                "重新关注不保证恢复激活资格。",
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = warnFg,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                SectionLabel("作者")
                Card {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("翰德姆", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(
                                "抖音号 sport7374 · 关注之后才能通过校验",
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        TextButton(
                            text = "去关注",
                            onClick = {
                                onReport("open_profile", emptyMap())
                                uriHandler.openUri("snssdk1128://user/profile/2876799871883224")
                            },
                            minWidth = 72.dp,
                            minHeight = 32.dp,
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("你的抖音号或主页链接")
                TextField(
                    value = nickname,
                    onValueChange = { nickname = it.trimStart().take(24) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "抖音号或主页链接",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Text(
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    text = "填抖音号（如 sport7374）或直接粘贴主页链接都可以。核对通过后，需要你在作者的作品下留一句话来确认是本人在操作，10 分钟内有效。",
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                Text(
                    modifier = Modifier
                        .padding(start = 4.dp, top = 10.dp)
                        .clickable { showUidHelp = !showUidHelp },
                    text = if (showUidHelp) "怎么找抖音号？（点这里收起）" else "不知道抖音号在哪看？点这里",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
                if (showUidHelp) {
                    Column(
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("1. 如果记得抖音号，直接填，就在你主页昵称下面。", fontSize = 12.5.sp)
                        Text("2. 不记得的话：抖音「我」→ 右上角头像 → 主页，昵称下面那行就是。", fontSize = 12.5.sp)
                        Text("3. 或者点「分享主页 → 复制链接」，把整条链接粘进来也行。", fontSize = 12.5.sp)
                        Text(
                            "注意：填的必须是你自己的号，我们会核对这个号是不是关注了作者。",
                            fontSize = 12.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("授权与隐私")
                Card {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            state = if (consent) ToggleableState.On else ToggleableState.Off,
                            onClick = {
                                if (!consent) {
                                    showAgreement = true
                                } else {
                                    consent = false
                                    onReport("agreement_revoked", emptyMap())
                                }
                            },
                        )
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = buildAnnotatedString {
                                    append("您已阅读并同意")
                                    withStyle(SpanStyle(color = MiuixTheme.colorScheme.primary)) {
                                        append("《用户协议与隐私政策》")
                                    }
                                },
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.clickable {
                                    onReport("open_agreement", emptyMap())
                                    showAgreement = true
                                },
                            )
                            if (consent) {
                                Text(
                                    text = "已同意",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }

                if (message.isNotEmpty()) {
                    WindowDialog(
                        show = true,
                        title = "提示",
                        summary = message,
                        onDismissRequest = { message = "" },
                    ) {
                        Button(
                            onClick = { message = "" },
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

                Box(Modifier.padding(vertical = 14.dp).fillMaxWidth()) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        onClick = {
                            if (verifying) return@Button
                            val pending = claim
                            when {
                                nickname.trim().isEmpty() -> message = "抖音号或主页链接不能为空。"
                                !consent -> message = "请先阅读并同意《用户协议与隐私政策》。"
                                pending == null -> {
                                    // ---- 第一步：确认是不是粉丝，是才发放待验证标记 ----
                                    message = ""
                                    val key = FanClaim.extract(nickname)
                                    verifying = true
                                    onReport("activate_try", mapOf("key" to key))
                                    scope.launch {
                                        val result = FanClaim.verify(key)
                                        when (result.state) {
                                            FanClaim.State.FAN -> {
                                                val outcome = FanClaim.start(key)
                                                val started = outcome.started
                                                verifying = false
                                                if (started == null) {
                                                    message = outcome.message
                                                        ?: "确认你是粉丝了，但没能生成验证，再点一次试试。"
                                                } else {
                                                    claim = started
                                                    message = "已经确认你关注了作者。现在去下面那条视频" +
                                                        "随便留一句话，说什么都行，发完回来点「我发好了」。" +
                                                        "注意顺序：先点这次、再去留言，倒过来不算；" +
                                                        (started.ttlSeconds / 60) + " 分钟内有效。"
                                                    onReport(
                                                        "activate_fan_ok",
                                                        mapOf("name" to (result.nickname ?: key)),
                                                    )
                                                }
                                            }
                                            FanClaim.State.NOT_FAN -> {
                                                verifying = false
                                                onReport("activate_denied", mapOf("key" to key))
                                                message = "没查到「" + key + "」关注了作者。先去关注，" +
                                                    "刚关注可能要等十几秒再试一次；" +
                                                    "如果还不行，检查一下填的抖音号或主页链接有没有错。"
                                            }
                                            FanClaim.State.UNKNOWN -> {
                                                verifying = false
                                                onReport("activate_offline", emptyMap())
                                                message = result.message ?: "暂时核对不了，检查网络后重试。"
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    // ---- 第二步：核验他在评论区留下的新留言 ----
                                    message = ""
                                    verifying = true
                                    scope.launch {
                                        val check = FanClaim.check(
                                            pending.code,
                                            DemuLicense.deviceId(context),
                                        )
                                        verifying = false
                                        if (check.verified) {
                                            val name = check.nickname ?: nickname.trim()
                                            val license = check.license
                                            if (license.isNullOrBlank()) {
                                                // 没拿到凭证就不能放行，否则下次启动还得再走一遍
                                                message = "激活信息没能同步过来，再点一次验证试试。"
                                            } else {
                                                DemuLicense.store(context, license)
                                                onReport("activate_ok", mapOf("name" to name))
                                                onActivate(name, null)
                                            }
                                        } else {
                                            message = check.message ?: "暂时核对不了，稍后再试。"
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Text(
                            text = when {
                                verifying && claim == null -> "正在确认粉丝关系…"
                                verifying -> "正在核对你的留言…"
                                claim != null -> "我发好了，验证"
                                else -> "激活并进入"
                            },
                            fontSize = 16.sp,
                        )
                    }
                }
            }
        }

        WindowDialog(
            show = showAgreement,
            title = "用户协议与隐私政策",
            summary = "阅读后点同意，才算完成授权",
            onDismissRequest = { showAgreement = false },
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "共 ${AgreementText.sections.size} 节 · 上下滑动阅读全文",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                AgreementText.sections.forEach { (heading, body) ->
                    Text(
                        text = heading,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                    Text(
                        text = body,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        consent = false
                        Telemetry.clearAgreement(context)
                        showAgreement = false
                        onReport("agreement_declined", emptyMap())
                    },
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    minHeight = 46.dp,
                    cornerRadius = 23.dp,
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Text(
                        text = "不同意",
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = {
                        Telemetry.recordAgreement(context)
                        consent = true
                        showAgreement = false
                        onReport("agreement_accepted", mapOf("version" to Telemetry.AGREEMENT_VERSION))
                    },
                    modifier = Modifier.weight(1f),
                    minWidth = 0.dp,
                    minHeight = 46.dp,
                    cornerRadius = 23.dp,
                    insideMargin = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = "同意",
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
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun DeviceSummary(
    device: String,
    android: String,
    galleryVersion: String,
    rootReady: Boolean,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = device, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "$android · 相册 $galleryVersion",
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            val fg = if (rootReady) Color(0xFF2E7D32) else Color(0xFFB3261E)
            val bg = if (rootReady) Color(0x1F2E7D32) else Color(0x1FB3261E)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(if (rootReady) "Root 已就绪" else "未检测到 Root", fontSize = 12.sp, color = fg)
            }
        }
        Text(
            text = "需要 Root 或临时 Root 权限；没有 root，读不到小米相册的数据库。",
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.padding(top = 9.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 13.sp)
    }
}

/** 完整正式协议，按提权工具 1.6 版的结构与口径写。改文案要把 Telemetry.AGREEMENT_VERSION 一起升上去。 */
internal object AgreementText {
    /** 完整正式协议，按提权工具 1.6 版的结构与口径写。改文案要把 Telemetry.AGREEMENT_VERSION 一起升上去。 */
    val sections: List<Pair<String, String>> = listOf(
        "一、定义与协议主体" to """
            |1.1 本协议系用户与发布者之间就“Demu轻册”（以下简称“本应用”）的使用所订立的协议。
            |1.2 发布者：指在酷安平台发布本应用，并负责其机型适配、打包、分发与运营的自然人。
            |1.3 本应用：指发布者开发的 Android 应用程序，用于把已同步至小米云端的视频或照片从手机本地移走、数据库只留索引记录；处理的时间门槛可自行设定。
            |1.4 参考做法：小米相册官方「优化储存空间」的处理对象是照片，条件是已备份到云端且超过 30 天未被使用；处理后本地只保留缩略图，原图留在云端、不再占用本地空间，查看时从云端加载。该功能仅覆盖照片，不处理视频，时间门槛固定为 30 天。
            |1.5 本应用的差异：按同一套「本地只留预览、原件留在云端」的思路实现，并做了两项扩展——处理的时间门槛由用户自行设定，而不固定为 30 天；处理对象可选视频、照片或两者同时（其中视频属于官方未支持的类别）。处理后本地只留下索引记录，原文件移入暂存目录。本应用不是自创的清理方式，也不是脚本批量删文件。
            |1.5 服务端：指发布者用于承载激活核验、版本清单下发与运行统计的在线服务。
            |1.6 激活：指服务端核验用户酷安账号是否关注发布者，并在核验通过后向本应用开放相应功能的过程。
            |1.7 用户：指下载、安装并使用本应用的自然人。
            |1.8 本应用与小米、金山、酷安均无隶属关系，非官方产品；小米、Redmi、HyperOS、MIUI 等名称与商标归各自权利人所有。
        """.trimMargin(),
        "二、协议的接受与生效" to """
            |2.1 用户在激活页阅读本协议、勾选确认框并点击“同意”按钮后，本协议即时生效。
            |2.2 用户点击“不同意”的，本协议不生效，此前勾选的确认框同时自动撤销，本机不留同意记录。
            |2.3 协议生效后持续有效，直至用户撤回同意、卸载本应用，或协议修订后重新征求同意之时。
            |2.4 用户不同意本协议任何条款的，应停止使用并卸载本应用。
        """.trimMargin(),
        "三、适用范围与兼容性" to """
            |3.1 已通过实机验证的机型为 Xiaomi 15（型号 24129PN74C），系统为 HyperOS 4（Android 17），需要 KernelSU、Magisk 或 APatch 提供的 root 权限；无 root 无法读取相册数据库。
            |3.2 未列入第 3.1 条的机型与系统版本均属未验证范围，发布者不对其可用性、稳定性及使用后果承担责任。
            |3.3 发布者保留调整适配范围的权利，调整结果以服务端版本清单及本应用内提示为准。
        """.trimMargin(),
        "四、激活机制、账号绑定与核验时间" to """
            |4.1 用户须在激活页提交其酷安昵称或数字 UID，由服务端核验该账号是否处于发布者的关注列表。
            |4.2 核验过程不要求用户扫码、登录或提供密码，亦不读取用户的私信、关注流、钱包及登录凭据。
            |4.3 核验通过后，激活状态与激活时间记录于本机；核验未通过不写入任何激活状态。
            |4.4 此后每次启动本应用，均会发起一次例行核验，正常网络下通常在一至三秒内完成；若返回“未关注”，本应用会在本次启动内再复核一次，复核通常也在数秒内结束。核验未通过的，应用退回激活页。
            |4.5 用户取消关注后，下一次启动应用时的例行核验（启动后数秒内）即终止其激活资格并退回激活页；该账号或设备可能同时被列入黑名单。
            |4.6 黑名单对发布者采用同一激活方案的全部应用统一生效。被列入黑名单后，重新关注不保证恢复激活资格，是否解除由发布者判断。
            |4.7 取消关注不影响本机已生成的设备摘要与操作记录的留存，但留存本身不构成恢复激活的依据。
            |4.8 激活资格与用户酷安账号及设备摘要绑定，仅限本人使用，不得转让、出借、出售或代为激活。
            |4.9 用户不得使用他人账号激活，不得绕过或篡改激活校验，不得伪造回传数据。
            |4.10 因违反第 4.8 条、第 4.9 条导致无法使用的，后果由用户承担。
        """.trimMargin(),
        "五、核验频次与超时" to """
            |5.1 同一用户的激活核验受三重频次限制：十分钟内最多五次、一小时内最多十次、一天内最多二十次。任一限制触顶，服务端即拒绝响应并返回需等待的时长；三个计数分别自各自窗口内首次核验请求发出时起算。
            |5.2 单次核验的连接超时为八秒、读取超时为二十秒；超时按未通过处理，不计入激活成功，可稍后重试，但仍受第 5.1 条限制。
            |5.3 用户应保证其提交的昵称或 UID 准确无误；数字 UID 不因昵称变更而失效。
        """.trimMargin(),
        "六、使用规范" to """
            |6.1 用户仅可在其本人所有的设备上使用本应用。
            |6.2 用户不得将本应用用于他人设备，不得用于商业性代操作、批量激活或转售。
            |6.3 用户不得在公开渠道传播可能被滥用的操作细节。
            |6.4 用户不得将本应用用于任何违反中华人民共和国法律法规的用途。
        """.trimMargin(),
        "七、人工智能生成内容说明" to """
            |7.1 本应用的部分代码与文本由人工智能辅助生成，并经发布者在实机逐项验证后发布。
            |7.2 受机型与验证条件限制，发布者不对本应用的完备性作出保证，用户应自行评估后决定是否使用。
        """.trimMargin(),
        "八、信息收集范围与收集时点" to """
            |8.1 设备信息：设备品牌、市场名称与型号编号、设备代号、屏幕分辨率与像素密度、SoC 型号与硬件代号、系统版本、构建编号与标签、安全补丁级别、内核版本、CPU 架构、系统语言与时区、开机时长、内存总量与可用内存、存储总量与可用空间、电池电量与充电状态、是否运行于模拟器、是否检测到 root、Android ID、本应用版本号与版本代码、首次安装与最近更新时间、安装来源、小米相册版本号。
            |8.2 环境信息：设备是否安装 KernelSU、KernelSU Next、Magisk 或 APatch；仅上传“是否检测到”“检测到哪一种”的结果，不上传已安装应用清单。
            |8.3 使用信息：本应用启动、激活及核验的时间与结果，用户提交的酷安昵称或 UID，以及操作事件——开始瘦身、瘦身类型、移走的文件条数与总体积、耗时、还原、清空暂存区、检查更新。
            |8.4 网络信息：请求到达服务端时的 IP 地址、本机网络连接类型（无线局域网、移动数据、以太网或无网络）及请求时间，由服务端在接收请求时记录。
            |8.5 收集时点：激活核验时、每次启动核验时，以及每一次操作结束或失败时即时上报（通常为数秒内），本应用不在后台定时采集。
        """.trimMargin(),
        "九、个人信息处理规则" to """
            |9.1 处理目的：核验激活资格、判断设备兼容性、排查故障、统计使用情况、防止滥用。
            |9.2 处理方式：第 8.1 条至第 8.4 条所列信息于第 8.5 条所列时点经 HTTPS 上传至服务端，每次上报附带同一组设备摘要与本次事件。
            |9.3 保留期限：运行明细自最后一次使用起不超过两年；账号标识与设备摘要保留至用户撤回同意或请求删除之日；黑名单记录于名单存续期间保留，不因明细到期而删除。
            |9.4 存储地域与跨境传输：服务端位于中华人民共和国境外，信息上传即构成个人信息出境；用户不同意的，需联网核验的功能不可用。
            |9.5 安全措施：记录存储于境外云计算平台的键值存储与对象存储，传输全程采用 HTTPS；访问须持密钥，仅发布者本人及校验服务可读取。
            |9.6 对外提供：除为提供上述服务所必需的基础设施服务商外，发布者不向任何第三方提供用户个人信息。
        """.trimMargin(),
        "十、设备标识信息" to """
            |10.1 本应用不申请读取 IMEI，也不要求电话权限；为识别设备同一性，读取 Android ID 并仅上传其哈希摘要，无法还原为原始值。
            |10.2 相册数据库中的媒体标识（如 serverId、本地记录路径）仅在本机用于定位需要移走的视频，不上传。
        """.trimMargin(),
        "十一、不予收集的信息" to """
            |11.1 本应用不申请定位权限，不采集精确位置、Wi-Fi 名称或 BSSID。
            |11.2 本应用不采集通讯录、短信、通话记录、麦克风、摄像头及剪贴板内容。
            |11.3 本应用不上传相册内容本身——照片与视频文件、文件名、文件路径、缩略图、EXIF 信息均不外传，操作记录里只有条数与总字节数。
            |11.4 本应用仅在本机范围内读取已安装应用列表，用于识别 KernelSU、Magisk、APatch 等权限管理工具是否存在；该列表不上传。
            |11.5 本应用不读取用户的酷安私信、关注流及钱包；酷安关注凭据仅在服务端用于核验关注关系，不下发至终端，不写入日志。
        """.trimMargin(),
        "十二、用户权利" to """
            |12.1 用户可随时卸载本应用以停止信息上报；清除应用数据将删除本机记录与激活状态。
            |12.2 用户可通过酷安私信向发布者查阅、更正或删除与其账号、设备相关的记录，或撤回同意。
            |12.3 撤回同意后，需联网核验的功能不可用；用户可重新同意后恢复。
            |12.4 发布者应在收到上述请求后十五个工作日内答复。
        """.trimMargin(),
        "十三、未成年人保护" to """
            |13.1 未满十四周岁的未成年人不得使用本应用。
            |13.2 已满十四周岁未满十八周岁的未成年人，应在监护人同意及指导下使用。
        """.trimMargin(),
        "十四、知识产权与开源声明" to """
            |14.1 本应用参考小米相册官方「优化储存空间」对照片的处理思路实现，相关名称与商标归小米公司所有，本应用不使用其代码与资源。
            |14.2 本应用的适配、界面、激活校验、分发与运营相关权利归发布者所有。
            |14.3 用户不得移除或隐藏本应用中的权利声明与来源标识。
        """.trimMargin(),
        "十五、免责与责任限制" to """
            |15.1 本应用会直接改动相册数据库，可能导致相册显示异常、云端与本地状态不一致、需要重新同步，极端情况下数据丢失；上述风险由用户自行承担。
            |15.2 原文件会先移入 /sdcard/DemuSlim/moved/；清理该目录或清除应用数据后无法恢复，使用前请自行备份重要数据。
            |15.3 本应用按现状提供，发布者不对特定用途的适用性、无中断或无错误作出保证。
            |15.4 本应用免费提供，用户未支付任何费用；在法律允许的范围内，发布者的赔偿责任以用户实际支付的费用为限。因发布者故意或重大过失造成用户损失的，前款不适用。
        """.trimMargin(),
        "十六、协议变更、法律适用与争议解决" to """
            |16.1 发布者可修订本协议，修订后将在本应用内重新征求同意；用户不同意的，相应功能不可用。
            |16.2 本协议适用中华人民共和国法律（不含香港特别行政区、澳门特别行政区及台湾地区法律）。
            |16.3 因本协议产生的争议，双方应友好协商；协商不成的，任一方可向发布者经常居所地有管辖权的人民法院提起诉讼。
            |16.4 本协议部分条款无效，不影响其余条款的效力。
        """.trimMargin(),
    )
}
