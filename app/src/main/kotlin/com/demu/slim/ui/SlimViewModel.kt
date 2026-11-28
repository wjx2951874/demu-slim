package com.demu.slim.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.demu.slim.core.DeviceInfo
import com.demu.slim.core.GalleryOps
import com.demu.slim.core.RootShell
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
    var updateUrl by mutableStateOf("")
        private set
    var updateChecking by mutableStateOf(false)
        private set
    /** 手动检查过才会提示“已是最新” */
    var updateChecked by mutableStateOf(false)
        private set

    val hasUpdate: Boolean get() = updateVersion.isNotBlank() && updateVersion != versionName

    private fun newerThan(remote: String, local: String): Boolean {
        val r = remote.trim().removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
        val l = local.trim().removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    fun dismissUpdate() {
        updateVersion = ""
        updateUrl = ""
    }

    fun checkUpdate(scope: CoroutineScope, manual: Boolean = false) {
        if (updateChecking) return
        updateChecking = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = java.net.URL(UPDATE_API).openConnection() as java.net.HttpURLConnection
                    conn.setRequestProperty("Accept", "application/vnd.github+json")
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1).orEmpty()
                    val apk = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"").find(body)
                        ?.groupValues?.get(1).orEmpty()
                    val page = Regex("\"html_url\"\\s*:\\s*\"([^\"]+)\"").find(body)
                        ?.groupValues?.get(1).orEmpty()
                    Triple(tag, apk.ifBlank { page }, page)
                }.getOrNull()
            }
            updateChecking = false
            updateChecked = true
            val tag = result?.first.orEmpty()
            val url = result?.second.orEmpty()
            if (tag.isBlank()) {
                if (manual) log("· 检查更新失败：连不上 GitHub", AMBER)
                return@launch
            }
            if (newerThan(tag, versionName)) {
                updateVersion = tag.removePrefix("v")
                updateUrl = url
                log("· 发现新版本 ${updateVersion}，可在最下方下载", GREEN)
            } else {
                updateVersion = ""
                updateUrl = ""
                if (manual) log("· 已是最新版本（$versionName）", GREEN)
            }
        }
    }

    companion object {
        private const val UPDATE_API = "https://api.github.com/repos/wjx2951874/demu-slim/releases/latest"
        const val COOLAPK_USER = "翰德姆"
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
                log("root 已就绪 (uid=0)", GREEN)
            } else {
                log("root 获取失败：${RootShell.lastError}", RED)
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

    fun slim(scope: CoroutineScope) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                GalleryOps.slim(context, includeVideos, includePhotos, minAgeDays) { line ->
                    log(line, pickColor(line))
                }
            }
            withContext(Dispatchers.IO) { stats = GalleryOps.scan(context, minAgeDays) }
            busy = false
            log(if (ok) "● 瘦身流程结束（可点“还原”回滚）" else "✗ 瘦身失败", if (ok) GREEN else RED)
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

    companion object {
        const val GREEN = 0xFF5FD68A.toInt()
        const val RED = 0xFFFF6B6B.toInt()
        const val AMBER = 0xFFFFC94D.toInt()
        const val BLUE = 0xFF60A5FA.toInt()
    }
}
