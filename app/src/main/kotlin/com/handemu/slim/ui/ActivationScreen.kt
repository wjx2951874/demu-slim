package com.handemu.slim.ui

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
import com.handemu.slim.core.FanVerify
import com.handemu.slim.core.FollowState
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
    versionName: String,
    versionCode: Int,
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

                Spacer(Modifier.height(4.dp))
                SectionLabel("为什么要求激活")
                Card {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                        Text(
                            text = "这个工具会用 root 直接改小米相册的数据库，把已经同步到云端的视频从本地挪走、" +
                                "本地只留一条索引。它模拟的就是官方「优化储存空间」里「只保留云端、删除本地」的终态，" +
                                "只是官方目前一步只处理照片、视频不在范围，所以这里用改数据库字段的方式达到同样的状态。" +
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
                            text = "① 激活与您填写的酷安账号、这台设备绑定，仅限本人使用，不可转借、代激活或转卖。",
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = warnFg,
                        )
                        Text(
                            text = "② 请用本人的酷安账号激活。激活记录可以回溯到账号与设备，查实冒用后取消资格。",
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = warnFg,
                        )
                        Text(
                            text = "③ 关注是激活的前提，不是强求：以后不再关注时，例行核对会把账号移出名单，工具会退回到激活页；" +
                                "重新关注就能再次激活，设备和记录都还在。",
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
                                "酷安 UID 4112338 · 关注之后才能通过校验",
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        TextButton(
                            text = "去关注",
                            onClick = {
                                onReport("open_profile", emptyMap())
                                uriHandler.openUri(Telemetry.COOLAPK_PROFILE)
                            },
                            minWidth = 72.dp,
                            minHeight = 32.dp,
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("您的酷安昵称或 UID")
                TextField(
                    value = nickname,
                    onValueChange = { nickname = it.trimStart().take(24) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "推荐填 UID",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Text(
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    text = "10 分钟内最多校验两次，超限请等 10 分钟后再试。提交前请确认昵称或 UID 填写无误。",
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                Text(
                    modifier = Modifier
                        .padding(start = 4.dp, top = 10.dp)
                        .clickable { showUidHelp = !showUidHelp },
                    text = if (showUidHelp) "怎么找 UID？（点这里收起）" else "不知道 UID 在哪？点这里",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
                if (showUidHelp) {
                    Column(
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("1. 打开酷安，点右下角「我的」。", fontSize = 12.5.sp)
                        Text("2. 点自己的头像，进个人主页。", fontSize = 12.5.sp)
                        Text("3. 右上角「···」→「关于」或「资料」，里面写着 UID，7~8 位数字。", fontSize = 12.5.sp)
                        Text(
                            "另一种：分享自己的主页，链接 /u/ 后面那串数字就是 UID。",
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

                Spacer(Modifier.height(16.dp))
                SectionLabel("本机信息")
                Card {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoRow("机型", device)
                        InfoRow("系统", android)
                        InfoRow("版本", "$versionName ($versionCode)")
                    }
                }

                if (message.isNotEmpty()) {
                    Text(
                        modifier = Modifier.padding(vertical = 10.dp),
                        text = message,
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.error,
                    )
                }

                Box(Modifier.padding(vertical = 14.dp).fillMaxWidth()) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        onClick = {
                            if (verifying) return@Button
                            when {
                                nickname.trim().isEmpty() -> message = "昵称不能为空。"
                                !consent -> message = "请先阅读并同意《用户协议与隐私政策》。"
                                else -> {
                                    message = ""
                                    verifying = true
                                    val key = nickname.trim()
                                    onReport("activate_try", mapOf("key" to if (key.all { it.isDigit() }) "uid" else "name"))
                                    scope.launch {
                                        val result = FanVerify.verify(key, fresh = true)
                                        verifying = false
                                        when (result.state) {
                                            FollowState.FOLLOWING -> {
                                                val resolved = result.name ?: key
                                                onReport(
                                                    "activate_ok",
                                                    mapOf("name" to resolved, "uid" to (result.uid ?: "")),
                                                )
                                                onActivate(resolved, result.uid)
                                            }
                                            FollowState.NOT_FOLLOWING -> {
                                                onReport("activate_denied", mapOf("key" to key))
                                                message = "粉丝列表里暂时没有「$key」。刚关注可能要等十几秒，再点一次；" +
                                                    "如果还是没有，确认一下昵称有没有打错。"
                                            }
                                            FollowState.UNKNOWN -> {
                                                onReport("activate_offline", emptyMap())
                                                message = result.message ?: "暂时核对不了，检查网络后重试。"
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Text(text = if (verifying) "正在核对粉丝列表…" else "进入 Demu轻册", fontSize = 16.sp)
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
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 13.sp)
    }
}

/** 完整正式协议，按提权工具 1.6 版的结构与口径写。改文案要把 Telemetry.AGREEMENT_VERSION 一起升上去。 */
internal object AgreementText {
    val sections: List<Pair<String, String>> = listOf(
        "一、这是什么" to
            "Demu轻册（下面叫“本应用”）是一个本地工具：它读取小米相册（com.miui.gallery）的数据库，把已经同步到云端的视频从手机本地移走，" +
            "本地只留一条索引记录，原文件先放进手机上的暂存目录。" +
            "这个做法模仿的就是小米相册官方「优化储存空间」里「只保留云端、删除本地」的终态，" +
            "不是自创的清理方式，也不是脚本批量删文件——" +
            "官方现在只压照片，视频不在范围，所以这里用改数据库字段的方式把视频的本地副本摘掉。" +
            "它不改云端、不删云端、不做压缩转码，也不碰照片。首次打开要先激活，激活通过才能用；" +
            "这份协议说明激活时会做什么、会记录哪些信息，以及你需要知道的风险。" +
            "本应用与小米、金山、酷安均无隶属关系，非官方产品；小米、Redmi、HyperOS、MIUI 等名称与商标归各自权利人所有，此处仅用于说明适配对象。",
        "二、目前适配范围" to
            "现阶段只在小米 15（24129PN74C）上验证过，系统为 HyperOS 4（Android 17），需要 KernelSU、Magisk 或 APatch 提供的 root 权限，" +
            "没有 root 读不到相册数据库。其他机型、其他系统版本都没有验证过，很可能读不到数据库或行为不一致，请不要默认它能用。" +
            "后续支持新机型会单独发版本并同步更新本协议；没有写进支持列表的机型，一律视为未验证。",
        "三、为什么要求关注" to
            "本应用没有上架任何应用商店，所有下载、更新和问题反馈都通过我的酷安主页发布，适配与打包也由我这边维护。" +
            "要求先关注，是为了让使用者和发布渠道对得上：出问题时能确认你是从正规渠道装的最新版，我发新版本时也能通知到你，" +
            "同时减少被批量转发、重复领取和倒卖的情况。这不是要你的账号权限，我无法用你的账号发任何东西，也不会拿你的关注关系做别的事。",
        "四、怎么校验" to
            "填你的酷安昵称或数字 UID，我会核对它是否在关注列表里：在，就通过；不在，会提示你先去关注再来。" +
            "整个过程不要求你扫码、登录或提供密码，也不会读取你的私信、关注流或钱包。",
        "五、校验次数限制" to
            "为防止接口被恶意刷，同一个使用者 10 分钟内最多校验两次，超过就要等 10 分钟后再试。" +
            "所以提交前请确认昵称或 UID 没有打错——数字 UID 最稳，改昵称不影响。",
        "六、会记录什么" to
            "设备型号与品牌、系统版本与补丁、内核版本、CPU 架构、语言与时区、Android ID（只存哈希，用于分辨是不是同一台设备）、" +
            "应用版本、root 管理器类型（KernelSU / Magisk / APatch），以及每次打开、激活校验的时间与结果，还有你填的昵称或 UID。" +
            "使用过程中还会记录操作事件：开始瘦身、瘦身的类型、移走的文件条数与总体积、耗时、还原、清空暂存区、检查更新。" +
            "用途是判断兼容性、排查问题、统计使用情况和改进体验。",
        "七、设备标识" to
            "为了分清是不是同一台设备，会读取 Android ID 并只上传它的哈希摘要，不传明文，无法还原成设备。" +
            "本应用没有申请读取 IMEI，也不要求电话权限。",
        "八、不会碰的东西" to
            "相册里的照片和视频本身、文件名、文件路径、缩略图、EXIF 信息，一并不会上传——操作记录里只有条数和总字节数，看不出具体是哪个文件。" +
            "位置、通讯录、短信、通话记录、麦克风、摄像头、剪贴板、已安装应用清单、你的酷安私信和钱包，也都不会读取或上传。" +
            "酷安的关注凭据只在服务端用于核对关注关系，不下发到手机，也不写进日志。",
        "九、存在哪里、留多久" to
            "记录保存在 Cloudflare 的键值存储里。明细按月滚动覆盖，最多留 90 天；用于去重的设备摘要和激活状态会长期保留。传输走 HTTPS。",
        "十、你的权利" to
            "随时可以卸载本应用停止上报；清除应用数据会删掉本地记录和激活状态。" +
            "想查阅或删除跟设备相关的记录、或撤回同意，可以酷安私信找我，撤回后需要重新同意才能继续用。",
        "十一、风险提示" to
            "本应用会直接改动相册数据库，可能导致相册显示异常、云端与本地状态不一致、需要重新同步，极端情况下数据丢失，风险由你承担。" +
            "原文件会先移进 /sdcard/DemuSlim/moved/，清理那个目录或清除应用数据之后就无法恢复，使用前请自行备份重要数据。" +
            "不接受以上任何一条，请不要激活，直接卸载。",
        "十二、变更" to
            "协议改动会升版本号，届时需要重新阅读并同意；不同意就用不了相应功能。",
    )
}
