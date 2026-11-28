package com.handemu.slim.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 自动更新：清单与 APK 都在 Cloudflare R2（dl.handemu.com），
 * 不用 GitHub，CDN 直下，装包走 FileProvider。
 *
 * update.json 格式（相对本文件的路径解析）：
 * {
 *   "versionCode": 25,
 *   "versionName": "1.0.24",
 *   "apk": "1.0.24/云相册瘦身-1.0.24-release.apk",
 *   "size": 8388608,
 *   "sha256": "…",
 *   "changelog": ["修复…", "新增…"]
 * }
 */
object UpdateChecker {

    const val MANIFEST_URL = "https://dl.handemu.com/demuslim/update.json"

    private const val PREF_NAME = "demu_slim"
    private const val PREF_SKIP_CODE = "update_skip_code"
    private const val PREF_LAST_CHECK = "update_last_check"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    data class Info(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val mirrors: List<String>,
        val size: Long,
        val sha256: String,
        val changelog: List<String>,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun currentVersionCode(context: Context): Int = try {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
    } catch (t: Throwable) { 0 }

    fun shouldCheck(context: Context, force: Boolean): Boolean {
        if (force) return true
        val last = prefs(context).getLong(PREF_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last > CHECK_INTERVAL_MS
    }

    private fun markChecked(context: Context) {
        prefs(context).edit().putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    fun skipVersion(context: Context, code: Int) {
        prefs(context).edit().putInt(PREF_SKIP_CODE, code).apply()
    }

    private fun skippedCode(context: Context): Int = prefs(context).getInt(PREF_SKIP_CODE, 0)

    /** 拉清单。返回 null = 已是最新 / 拉取失败 / 该版本已被「不再提醒」。 */
    fun check(context: Context, force: Boolean): Info? = try {
        val conn = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val code = json.optInt("versionCode", 0)
        val name = json.optString("versionName", "")
        val apk = json.optString("apk", "")
        if (code <= 0 || code <= currentVersionCode(context) || apk.isBlank()) {
            markChecked(context)
            return null
        }
        if (!force && code <= skippedCode(context)) return null
        markChecked(context)
        val mirrors = buildList {
            json.optJSONArray("mirrors")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.startsWith("http") }?.let { add(it) }
                }
            }
        }
        val primary = if (apk.startsWith("http")) apk
        else MANIFEST_URL.substringBeforeLast('/') + "/" + apk.trimStart('/')
        Info(
            versionCode = code,
            versionName = name,
            apkUrl = primary,
            mirrors = mirrors.filter { it != primary },
            size = json.optLong("size", 0L),
            sha256 = json.optString("sha256", ""),
            changelog = buildList {
                json.optJSONArray("changelog")?.let { arr ->
                    for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            },
        )
    } catch (t: Throwable) {
        null
    }

    /** 手动检查且失败时，用来区分「已是最新」和「连不上」。 */
    fun ping(context: Context): Boolean = try {
        val conn = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }
        conn.responseCode in 200..299
    } catch (t: Throwable) { false }

    fun canInstall(context: Context): Boolean = try {
        context.packageManager.canRequestPackageInstalls()
    } catch (t: Throwable) { true }

    fun openInstallPermission(context: Context) {
        try {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (t: Throwable) { }
    }

    private fun apkFile(context: Context): File {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        return File(dir, "DemuSlim-${System.currentTimeMillis()}.apk")
    }

    /** 直下 + 校验 sha256，返回可直接安装的文件；失败抛异常。多源逐个尝试。 */
    fun download(context: Context, info: Info, onProgress: (Int) -> Unit): File {
        val candidates = (info.mirrors + info.apkUrl).distinct()
        var lastError: Throwable? = null
        for (url in candidates) {
            try {
                return downloadFrom(context, url, info, onProgress)
            } catch (t: Throwable) {
                lastError = t
                onProgress(0)
            }
        }
        throw lastError ?: IllegalStateException("下载失败")
    }

    private fun downloadFrom(context: Context, url: String, info: Info, onProgress: (Int) -> Unit): File {
        val target = apkFile(context)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.size
        var done = 0L
        conn.inputStream.use { input ->
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var lastPercent = -1
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    val p = if (total > 0) ((done * 100) / total).toInt() else 0
                    if (p != lastPercent) {
                        lastPercent = p
                        onProgress(p.coerceIn(0, 100))
                    }
                }
            }
        }
        conn.disconnect()
        if (info.sha256.isNotBlank()) {
            val actual = sha256(target)
            if (!actual.equals(info.sha256, ignoreCase = true)) {
                target.delete()
                throw IllegalStateException("安装包校验失败（sha256 不一致）")
            }
        }
        return target
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}
