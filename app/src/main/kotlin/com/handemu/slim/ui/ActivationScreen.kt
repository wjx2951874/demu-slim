package com.handemu.slim.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.handemu.slim.core.FanVerify
import com.handemu.slim.core.FollowState
import com.handemu.slim.core.Telemetry
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 激活页：说明、关注作者、填昵称/UID、勾选协议、校验通过才放行。
 * 进来先发一条 activation_open，方便看出有多少人卡在这一步。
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
) {
    val context = LocalContext.current
    var nickname by remember { mutableStateOf(initialNickname) }
    var consent by remember { mutableStateOf(Telemetry.hasAgreed(context)) }
    var message by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var showUidHelp by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        Telemetry.event(context, "activation_open")
    }

    MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = "激活 Demu轻册") },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            ) {
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Card(
                        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Text(text = notice, modifier = Modifier.padding(16.dp), fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }

                Spacer(Modifier.height(6.dp))
                SmallTitle("为什么要求激活")
                Card {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "这个工具会用 root 直接改相册数据库，把已经同步到云端的视频从本地挪走。" +
                                "要求先激活，是想把工具交给看得懂风险、愿意为自己设备负责的人，也挡掉随手转发、批量搬运和拿去卖的人。",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        Text(
                            text = "激活即表示你已阅读并同意下方《用户协议与隐私政策》：操作风险由你自己承担，" +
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
                                .clickable { showAgreement = true },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                SmallTitle("作者")
                Card {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("翰德姆", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(
                                "酷安 UID 4112338 · 关注之后才能通过校验",
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        TextButton(
                            text = "去关注",
                            onClick = { uriHandler.openUri(Telemetry.COOLAPK_PROFILE) },
                            minWidth = 72.dp,
                            minHeight = 32.dp,
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SmallTitle("昵称或 UID")
                TextField(
                    value = nickname,
                    onValueChange = { nickname = it.trimStart().take(24) },
                    modifier = Modifier.fillMaxWidth(),
                    label = "推荐填 UID",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                Text(
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    text = "10 分钟内最多校验两次，超了等一会儿再试。",
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SmallTitle("授权与隐私")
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
                                consent = !consent
                                if (consent) Telemetry.recordAgreement(context)
                            },
                        )
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = buildAnnotatedString {
                                    append("我已阅读并同意")
                                    withStyle(SpanStyle(color = MiuixTheme.colorScheme.primary)) {
                                        append("《用户协议与隐私政策》")
                                    }
                                },
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.clickable { showAgreement = true },
                            )
                            Text(
                                text = if (consent) {
                                    "已同意 · v${Telemetry.AGREEMENT_VERSION}（${Telemetry.AGREEMENT_DATE}）"
                                } else {
                                    "点蓝色文字看全文，勾选后才能校验"
                                },
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                SmallTitle("本机信息")
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoRow("机型", device)
                        InfoRow("系统", android)
                        InfoRow("版本", "$versionName ($versionCode)")
                    }
                }

                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        if (!consent) {
                            message = "请先勾选同意《用户协议与隐私政策》"
                            return@Button
                        }
                        if (nickname.isBlank()) {
                            message = "先填酷安昵称或 UID"
                            return@Button
                        }
                        message = ""
                        verifying = true
                        scope.launch {
                            val id = nickname.trim()
                            Telemetry.event(context, "activation_submit", mapOf("key" to if (id.all { it.isDigit() }) "uid" else "name"))
                            val result = FanVerify.verify(id, fresh = true)
                            verifying = false
                            when (result.state) {
                                FollowState.FOLLOWING -> {
                                    val name = result.name ?: id
                                    onActivate(name, result.uid)
                                    Telemetry.updateUid(context, result.uid)
                                    Telemetry.event(context, "activation_ok")
                                }
                                FollowState.NOT_FOLLOWING -> {
                                    message = "没在粉丝列表里找到你。先去酷安关注 @翰德姆，过几分钟再点一次。"
                                    Telemetry.event(context, "activation_not_following")
                                }
                                FollowState.UNKNOWN -> {
                                    message = result.message ?: "暂时核对不了，检查网络后重试"
                                    Telemetry.event(context, "activation_unknown")
                                }
                            }
                        }
                    },
                    enabled = !verifying,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = if (verifying) "正在核对…" else "校验并激活", fontSize = 16.sp)
                }
                Text(
                    text = "激活只记录昵称、机型与操作次数；相册内容、文件名和路径不会上传。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp, end = 4.dp),
                )
            }
        }
    }

    if (showAgreement) {
        AgreementDialog(device = device, android = android, onDismiss = { showAgreement = false })
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.width(58.dp),
        )
        Text(text = value, fontSize = 13.5.sp)
    }
}

@Composable
private fun AgreementDialog(device: String, android: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "用户协议与隐私政策 v${Telemetry.AGREEMENT_VERSION}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = """
                        一、用途与风险
                        本应用通过 root 权限修改小米相册（com.miui.gallery）的数据库字段，把已同步到云端的视频从本地移走，并在本地暂存区保留原文件。所有操作由你自行发起，风险（包括数据异常、相册显示异常）由你自行承担，作者不对后果负责。请先自行备份重要数据。

                        二、激活与校验
                        激活需要填写你的酷安昵称或 UID，并与作者的粉丝列表比对。比对由作者的服务器完成，服务器只保存昵称、UID 与关注状态，用于确认你是真实的用户。

                        三、会收集哪些信息
                        激活与使用过程中，以下信息会上传到作者的服务器：机型、系统版本、Android API 级别、Build 指纹、内核版本、应用版本、安装标识（ANDROID_ID）、语言、root 管理器类型、酷安昵称与 UID，以及操作事件（例如提交激活、完成一次瘦身及其数量与体积、还原、清空暂存区）。

                        四、不会收集哪些信息
                        相册里的照片、视频内容，文件名、文件路径、缩略图，一并不会上传。瘦身事件里只有数量和总字节数，没有具体是哪个文件。

                        五、数据用途与保留
                        数据仅用于统计使用情况、排查问题、判断是否需要调整激活门槛，不做广告投放，不向第三方出售或共享。如需删除与你自己相关的记录，可通过酷安联系作者。

                        六、其他
                        本应用与小米公司无关，非官方产品。若你不同意上述条款，请不要激活，也不要继续使用。
                    """.trimIndent(),
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "本次信息：$device · $android",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(14.dp))
                TextButton(
                    text = "关闭",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
