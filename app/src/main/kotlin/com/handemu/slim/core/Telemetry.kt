package com.handemu.slim.core

import android.content.Context
import android.os.Build
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * 激活 + 轻量使用记录。
 *
 * 只上传这里 snapshot() 列出的字段：机型、系统、版本、安装标识、激活昵称、
 * 以及用户点了什么（瘦身/还原/清空各一次事件）。相册内容、文件名、路径
 * 一律不上传，只有数量与体积。
 */
object Telemetry {

    const val COOLAPK_PROFILE = "https://www.coolapk.com/u/4112338"
    private const val COLLECT_URL = "https://demu.handemu.com/api/collect"

    private const val PREFS = "demu_slim_activation"
    private const val KEY_NAME = "coolapk_name"
    private const val KEY_UID = "coolapk_uid"
    private const val KEY_AT = "activated_at"
    private const val KEY_AGREED = "agreement_version"
    private const val KEY_AGREED_AT = "agreement_at"

    const val AGREEMENT_VERSION = "1.7"
    const val AGREEMENT_DATE = "2026-11-29"

    /** 一个进程一个 id，方便把反馈对到一次会话。 */
    val sessionId: String by lazy { java.util.UUID.randomUUID().toString().take(8) }

    private const val MANAGER_KSU = "me.weishu.kernelsu"
    private const val MANAGER_KSU_NEXT = "me.weishu.kernelsu.next"
    private const val MANAGER_MAGISK = "com.topjohnwu.magisk"
    private const val MANAGER_APATCH = "me.bmax.apatch"

    fun agreedVersion(context: Context): String? = prefs(context).getString(KEY_AGREED, null)
    fun hasAgreed(context: Context): Boolean = agreedVersion(context) == AGREEMENT_VERSION

    fun recordAgreement(context: Context) {
        prefs(context).edit()
            .putString(KEY_AGREED, AGREEMENT_VERSION)
            .putString(KEY_AGREED_AT, now())
            .apply()
        event(context, "agreement_accept", mapOf("version" to AGREEMENT_VERSION))
    }

    /** 撤回同意：清掉本地记录，之后要重新读协议才能继续。 */
    fun clearAgreement(context: Context) {
        prefs(context).edit().remove(KEY_AGREED).remove(KEY_AGREED_AT).apply()
        event(context, "agreement_revoke")
    }

    fun coolapkName(context: Context): String? =
        prefs(context).getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }

    fun coolapkUid(context: Context): String? =
        prefs(context).getString(KEY_UID, null)?.takeIf { it.isNotBlank() }

    fun isActivated(context: Context): Boolean = !coolapkName(context).isNullOrBlank()

    fun deviceLabel(): String = DeviceInfo.marketingModel()

    fun androidLabel(): String = "${DeviceInfo.osName()}"

    fun activate(context: Context, name: String, uid: String? = null) {
        val nickname = name.trim()
        if (nickname.isEmpty()) return
        prefs(context).edit()
            .putString(KEY_NAME, nickname)
            .apply {
                val digits = uid?.trim()?.takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
                if (digits != null) putString(KEY_UID, digits) else remove(KEY_UID)
            }
            .putString(KEY_AT, now())
            .apply()
        event(context, "activate")
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_NAME).remove(KEY_UID).apply()
    }

    /** 事后补 uid：校验接口会返回真实 uid。 */
    fun updateUid(context: Context, uid: String?) {
        if (uid.isNullOrBlank() || !uid.all { it.isDigit() }) return
        prefs(context).edit().putString(KEY_UID, uid).apply()
    }

    /** 发完就走，不阻塞调用方，也绝不把失败抛给界面。 */
    fun event(context: Context, name: String, extra: Map<String, String> = emptyMap()) {
        val body = snapshot(context)
        body.put("event", name)
        if (extra.isNotEmpty()) {
            val json = JSONObject()
            extra.forEach { (k, v) -> json.put(k, v) }
            body.put("extra", json)
        }
        post(body.toString())
    }

    private fun snapshot(context: Context): JSONObject = JSONObject().apply {
        put("ts", now())
        put("session", sessionId)
        put("app", "DemuLightAlbum")
        put("device", deviceLabel())
        put("android", androidLabel())
        put("sdk", Build.VERSION.SDK_INT)
        put("brand", Build.BRAND)
        put("model", Build.MODEL)
        put("product", Build.DEVICE)
        put("fingerprint", Build.FINGERPRINT)
        put("kernel", System.getProperty("os.version") ?: "")
        put("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "")
        put("locale", Locale.getDefault().toString())
        put("versionName", com.handemu.slim.BuildConfig.VERSION_NAME)
        put("versionCode", com.handemu.slim.BuildConfig.VERSION_CODE)
        put("androidId", androidId(context))
        put("uptimeMin", android.os.SystemClock.elapsedRealtime() / 60000)
        rootManager(context)?.let { put("rootManager", it) }
        coolapkUid(context)?.let { put("coolapkUid", it) }
        coolapkName(context)?.let { put("coolapkName", it) }
        put("timezone", TimeZone.getDefault().id)
        put("securityPatch", Build.VERSION.SECURITY_PATCH)
        put("hardware", Build.HARDWARE)
        if (Build.VERSION.SDK_INT >= 31) put("soc", Build.SOC_MODEL)
        put("bootloader", Build.BOOTLOADER)
        put("buildId", Build.ID)
        put("buildTags", Build.TAGS ?: "")
        put("emulator", Build.FINGERPRINT.startsWith("generic") ||
            Build.HARDWARE.contains("goldfish") || Build.HARDWARE.contains("ranchu"))
        runCatching {
            val dm = context.resources.displayMetrics
            put("screen", "${dm.widthPixels}x${dm.heightPixels}")
            put("dpi", dm.densityDpi)
        }
        runCatching {
            val st = android.os.StatFs(android.os.Environment.getDataDirectory().absolutePath)
            put("storageTotalMB", st.totalBytes / 1048576L)
            put("storageFreeMB", st.availableBytes / 1048576L)
        }
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            put("ramTotalMB", mi.totalMem / 1048576L)
            put("ramFreeMB", mi.availMem / 1048576L)
            put("lowRam", am.isLowRamDevice)
        }
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            put("battery", bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY))
            put("charging", bm.isCharging)
        }
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            put("network", when {
                caps == null -> "none"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            })
        }
        runCatching {
            val pm = context.packageManager
            val self = pm.getPackageInfo(context.packageName, 0)
            put("firstInstall", day(self.firstInstallTime))
            put("lastUpdate", day(self.lastUpdateTime))
            put("installer", runCatching { pm.getInstallSourceInfo(context.packageName).installingPackageName }.getOrNull() ?: "unknown")
            put("gallery", pm.getPackageInfo("com.miui.gallery", 0).versionName ?: "")
        }
        put("rootReady", listOf("/system/bin/su", "/system/xbin/su", "/sbin/su")
            .any { java.io.File(it).exists() })
    }

    private fun androidId(context: Context): String = runCatching {
        val raw = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID,
        ) ?: ""
        if (raw.isBlank()) "" else MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)
    }.getOrDefault("")

    private fun installed(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    private fun rootManager(context: Context): String? = when {
        installed(context, MANAGER_KSU) -> "KernelSU"
        installed(context, MANAGER_KSU_NEXT) -> "KernelSU Next"
        installed(context, MANAGER_MAGISK) -> "Magisk"
        installed(context, MANAGER_APATCH) -> "APatch"
        else -> null
    }

    private fun day(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun post(payload: String) {
        thread(name = "telemetry") {
            try {
                val conn = URL(COLLECT_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(payload.toByteArray()) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {
                // 上报是尽力而为，失败就算了
            }
        }
    }
}
