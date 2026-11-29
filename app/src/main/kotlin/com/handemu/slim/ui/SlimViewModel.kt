package com.handemu.slim.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.handemu.slim.core.DeviceInfo
import com.handemu.slim.core.GalleryOps
import com.handemu.slim.core.RootShell
import com.handemu.slim.core.Telemetry
import com.handemu.slim.core.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogLine(val text: String, val color: Int)

class SlimViewModel(private val context: Context) {

    private val prefs = context.getSharedPreferences("demu_slim", Context.MODE_PRIVATE)

    var rootReady by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var stats by mutableStateOf(GalleryOps.Stats())
        private set
    var logs by mutableStateOf<List<LogLine>>(emptyList())
        private set
    var includeVideos by mutableStateOf(prefs.getBoolean("include_videos", true))
        private set
    var includePhotos by mutableStateOf(prefs.getBoolean("include_photos", false))
        private set

    fun updateIncludeVideos(value: Boolean) {
        includeVideos = value
        prefs.edit().putBoolean("include_videos", value).apply()
    }

    fun updateIncludePhotos(value: Boolean) {
        includePhotos = value
        prefs.edit().putBoolean("include_photos", value).apply()
    }

    /** 功能介绍卡是否展开，收起状态会记住。 */
    var introVisible by mutableStateOf(!prefs.getBoolean("intro_hidden", false))
        private set

    /** 外观：0 跟随系统 / 1 浅色 / 2 深色 */
    var appearance by mutableStateOf(prefs.getInt("appearance", 0).coerceIn(0, 2))
        private set

    fun pickAppearance(index: Int) {
        appearance = index.coerceIn(0, 2)
        prefs.edit().putInt("appearance", appearance).apply()
    }

    fun hideIntro() {
        introVisible = false
        prefs.edit().putBoolean("intro_hidden", true).apply()
    }

    fun showIntro() {
        introVisible = true
        prefs.edit().putBoolean("intro_hidden", false).apply()
    }

    /** 只处理这么多天之前的媒体；0 表示不限。会记住上次的选择。 */
    var minAgeDays by mutableStateOf(prefs.getInt("min_age_days", 3))
        private set

    fun pickAgeDays(days: Int) {
        minAgeDays = days
        prefs.edit().putInt("min_age_days", days).apply()
        log(if (days <= 0) "· 时间门槛改为：不限" else "· 时间门槛改为：${days} 天前", BLUE)
    }

    val versionName: String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"

    var updateVersion by mutableStateOf("")
        private set
    var updateCode by mutableStateOf(0)
        private set
    var updateChangelog by mutableStateOf<List<String>>(emptyList())
        private set
    var updateSizeText by mutableStateOf("")
        private set
    var updateChecking by mutableStateOf(false)
        private set
    var updateDownloading by mutableStateOf(false)
        private set
    var updateProgress by mutableStateOf(-1)
        private set
    var updateError by mutableStateOf("")
        private set
    /** 手动检查的结果提示：已是最新 / 连不上，用弹窗给出反馈。 */
    var updateNotice by mutableStateOf("")
        private set

    private var updateInfo: UpdateChecker.Info? = null

    val hasUpdate: Boolean get() = updateVersion.isNotBlank()

    /** 拉清单：24 小时节流，手动检查时强制拉。 */
    fun checkUpdate(scope: CoroutineScope, manual: Boolean = false) {
        if (updateChecking) return
        if (!UpdateChecker.shouldCheck(context, manual)) return
        updateChecking = true
        scope.launch {
            val info = withContext(Dispatchers.IO) { UpdateChecker.check(context, manual) }
            updateChecking = false
            if (info != null) {
                updateInfo = info
                updateVersion = info.versionName
                updateCode = info.versionCode
                updateChangelog = info.changelog
                updateSizeText = mb(info.size)
                log("· 发现新版本 ${info.versionName}（${mb(info.size)}）", GREEN)
            } else if (manual) {
                val reachable = withContext(Dispatchers.IO) { UpdateChecker.ping(context) }
                if (reachable) {
                    updateNotice = "当前已是最新版本（$versionName）"
                    log("· 已是最新版本（$versionName）", GREEN)
                } else {
                    updateNotice = "检查更新失败：连不上更新服务器，稍后再试"
                    log("· 检查更新失败：连不上更新服务器", AMBER)
                }
            }
        }
    }

    fun clearUpdateNotice() {
        updateNotice = ""
    }

    fun dismissUpdate() {
        updateInfo = null
        updateVersion = ""
        updateChangelog = emptyList()
        updateProgress = -1
        updateError = ""
    }

    fun skipUpdate() {
        updateInfo?.let { UpdateChecker.skipVersion(context, it.versionCode) }
        dismissUpdate()
        log("· 已忽略这个版本", BLUE)
    }

    /** 下载并拉起安装器。 */
    fun startUpdate(scope: CoroutineScope) {
        val info = updateInfo ?: return
        if (updateDownloading) return
        if (!UpdateChecker.canInstall(context)) {
            log("✗ 需要先允许「安装未知应用」", RED)
            UpdateChecker.openInstallPermission(context)
            return
        }
        updateDownloading = true
        updateProgress = -1
        updateError = ""
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    UpdateChecker.download(context, info) { p ->
                        updateProgress = p
                    }
                }
                updateDownloading = false
                updateProgress = -1
                dismissUpdate()
                UpdateChecker.install(context, file)
                log("● 安装包已下载，接系统安装器", GREEN)
            } catch (t: Throwable) {
                updateDownloading = false
                updateProgress = -1
                updateError = t.message ?: "下载失败"
                log("✗ ${updateError}", RED)
            }
        }
    }

    companion object {
        const val COOLAPK_USER = "翰德姆"
        const val COOLAPK_UID = "4112338"
        const val GREEN = 0xFF5FD68A.toInt()
        const val RED = 0xFFD97706.toInt()
        const val AMBER = 0xFFFFC94D.toInt()
        const val BLUE = 0xFF60A5FA.toInt()
    }

    val deviceModel: String = DeviceInfo.marketingModel()
    val androidVersion: String = DeviceInfo.osName()
    var galleryVersion by mutableStateOf("读取中…")
        private set

    var details by mutableStateOf<List<GalleryOps.MediaRow>>(emptyList())
        private set
    var detailsTitle by mutableStateOf("")
        private set
    var playing by mutableStateOf<GalleryOps.MediaRow?>(null)
        private set

    /** 包可见性可能被限制，读不到就退回 dumpsys 查 versionName。 */
    private fun resolveGalleryVersion(): String {
        runCatching {
            val info = context.packageManager.getPackageInfo("com.miui.gallery", 0)
            val name = info.versionName ?: "?"
            return "$name (${info.longVersionCode})"
        }
        val out = RootShell.run(
            "dumpsys package com.miui.gallery | grep -m1 versionName",
            20,
        ).out.trim()
        return if (out.isBlank()) "未安装 / 无法读取" else out.removePrefix("versionName=")
    }

    private val stamp = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    fun log(text: String, color: Int = BLUE) {
        val line = LogLine("[${stamp.format(Date())}] $text", color)
        logs = logs + line
    }

    fun clearLog() {
        logs = emptyList()
    }

    fun refreshRoot(scope: CoroutineScope) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { RootShell.hasRoot() }
            rootReady = ok
            galleryVersion = withContext(Dispatchers.IO) { resolveGalleryVersion() }
            if (ok) {
                log("已获得 root 权限", GREEN)
            } else {
                log("未获得 root 权限", RED)
            }
        }
    }

    fun scan(scope: CoroutineScope) {
        if (busy) return
        busy = true
        scope.launch {
            log("开始体检…")
            val result = withContext(Dispatchers.IO) {
                if (!rootReady) {
                    rootReady = RootShell.hasRoot()
                }
                if (rootReady) GalleryOps.scan(context, minAgeDays) else GalleryOps.Stats(dbOk = false)
            }
            stats = result
            busy = false
            if (result.dbOk) {
                log(
                    "体检完成：本地视频 ${result.videoLocalCount} 个 " +
                        "${mb(result.videoLocalBytes)}，本地照片 ${result.photoLocalCount} 个 ${mb(result.photoLocalBytes)}",
                    GREEN,
                )
            } else {
                log("✗ 读不到 gallery.db：${GalleryOps.lastError}", RED)
            }
        }
    }

    fun play(row: GalleryOps.MediaRow) {
        playing = row
    }

    fun stopPlay() {
        playing = null
    }

    fun loadDetails(scope: CoroutineScope, video: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            log("读取${if (video) "视频" else "照片"}明细…")
            val rows = withContext(Dispatchers.IO) { GalleryOps.mediaRows(context, video, minAgeDays) }
            details = rows
            detailsTitle = "本地${if (video) "视频" else "照片"}明细（${rows.size} 项）"
            busy = false
            log(
                if (rows.isEmpty()) "· 没有占本地的条目" else "· ${rows.count { it.synced }} 项已同步、可瘦身",
                if (rows.isEmpty()) AMBER else GREEN,
            )
        }
    }

    var slimDoneNotice by mutableStateOf("")
        private set

    fun clearSlimDone() {
        slimDoneNotice = ""
    }

    fun slim(scope: CoroutineScope) {
        if (busy) {
            log("· 上一轮还没结束，稍等一下", AMBER)
            return
        }
        if (!rootReady) {
            log("✗ 还没有 root 权限，先到 KernelSU / Magisk 里授权，再点一次重新检测", RED)
            return
        }
        busy = true
        val beforeFiles = stats.pendingFiles
        val beforeBytes = stats.pendingBytes
        log(
            "开始瘦身：${if (includeVideos) "视频 " else ""}${if (includePhotos) "照片 " else ""}｜" +
                (if (minAgeDays <= 0) "时间不限" else "${minAgeDays} 天前"),
            BLUE,
        )
        val start = System.currentTimeMillis()
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                GalleryOps.slim(context, includeVideos, includePhotos, minAgeDays) { line ->
                    log(line, pickColor(line))
                }
            }
            withContext(Dispatchers.IO) { stats = GalleryOps.scan(context, minAgeDays) }
            busy = false
            log(if (ok) "● 瘦身流程结束（可点“还原”回滚）" else "✗ 瘦身失败", if (ok) GREEN else RED)
            val movedFiles = (stats.pendingFiles - beforeFiles).coerceAtLeast(0)
            val movedBytes = (stats.pendingBytes - beforeBytes).coerceAtLeast(0)
            slimDoneNotice = if (!ok) {
                "这次没有处理完，看下面的运行日志找原因；已经移走的文件可以先点还原放回去。"
            } else if (movedFiles > 0) {
                "已移走 $movedFiles 个文件，${mb(movedBytes)} 放进了暂存区。现在打开小米相册检查一遍：" +
                    "条目还在、点开能播放、没有丢东西；确认没问题再继续瘦身或清空暂存区，有问题就点还原。"
            } else {
                "这次没有移走任何文件。可能是时间门槛内没有已同步的条目，或者这批还没备份到云端；" +
                    "可以调整时间门槛或处理范围后再试。"
            }
            Telemetry.event(
                context, if (ok) "slim_done" else "slim_failed",
                mapOf(
                    "videos" to includeVideos.toString(),
                    "photos" to includePhotos.toString(),
                    "days" to minAgeDays.toString(),
                    "pendingFiles" to stats.pendingFiles.toString(),
                    "pendingMB" to mb(stats.pendingBytes),
                    "sec" to ((System.currentTimeMillis() - start) / 1000).toString(),
                ),
            )
        }
    }

    fun restore(scope: CoroutineScope) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                GalleryOps.restore(context) { line -> log(line, pickColor(line)) }
            }
            withContext(Dispatchers.IO) { stats = GalleryOps.scan(context, minAgeDays) }
            busy = false
            log(if (ok) "● 已还原" else "✗ 还原失败", if (ok) GREEN else RED)
            Telemetry.event(context, if (ok) "restore_done" else "restore_failed", mapOf("pendingFiles" to stats.pendingFiles.toString()))
        }
    }

    fun purge(scope: CoroutineScope) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                GalleryOps.purge { line -> log(line, pickColor(line)) }
            }
            withContext(Dispatchers.IO) { stats = GalleryOps.scan(context, minAgeDays) }
            busy = false
            log(if (ok) "● 暂存区已清空" else "✗ 清理失败", if (ok) GREEN else RED)
            Telemetry.event(context, if (ok) "purge_done" else "purge_failed")
        }
    }

    private fun pickColor(line: String): Int = when {
        line.startsWith("✗") -> RED
        line.startsWith("●") -> GREEN
        line.startsWith("·") -> BLUE
        else -> AMBER
    }

    private fun mb(bytes: Long): String {
        return when {
            bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.2f GB", bytes.toDouble() / (1L shl 30))
            bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f MB", bytes.toDouble() / (1L shl 20))
            else -> "${bytes / 1024} KB"
        }
    }

}
