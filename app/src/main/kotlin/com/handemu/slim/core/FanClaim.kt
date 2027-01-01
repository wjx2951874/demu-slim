package com.handemu.slim.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 粉丝激活客户端（对接 bypass.handemu.com 粉丝闸门）。
 *
 * 两步验证：
 *   ① [verify]  查这个号是不是作者的粉丝
 *   ② [start]   是粉丝才发一个待验证标记（10 分钟有效）
 *   ③ [check]   让用户去作者视频下面**随便留一句话**，回来点验证；
 *               服务端认「这个 uid 在发码之后、10 分钟之内发的新评论」，
 *               跟评论内容无关，所以用户不用抄任何东西。
 *
 * 三态原则沿用：只有明确 false 才提示"不是粉丝"，通道异常一律 UNKNOWN 要求重试。
 */
object FanClaim {

    const val DEFAULT_BASE = "https://bypass.handemu.com"

    /** 抖音：要用户去评论的那条作品（作者自己的作品） */
    const val DOUYIN_AWEME_ID = "7629988705315097777"

    enum class State { FAN, NOT_FAN, UNKNOWN }

    data class VerifyResult(
        val state: State,
        val uid: String? = null,
        val nickname: String? = null,
        val relation: String? = null,
        val message: String? = null,
    )

    data class Started(val code: String, val expiresAt: Long, val ttlSeconds: Int, val hint: String)

    /** 发码结果：失败时带上服务端给的原因（例如试太频繁被限流） */
    data class StartResult(val started: Started? = null, val message: String? = null)

    data class CheckResult(
        val verified: Boolean,
        val status: String? = null,
        val nickname: String? = null,
        val matched: String? = null,
        val message: String? = null,
        /** 通过时服务端同时签发的设备凭证，存下来下次启动用它证明身份 */
        val license: String? = null,
    )

    /** 从用户输入里抽出可查询的标识：主页链接 / sec_uid / 抖音号 / 纯数字 uid */
    fun extract(input: String): String {
        val v = input.trim()
        Regex("""sec_uid=([A-Za-z0-9_-]+)""").find(v)?.let { return it.groupValues[1] }
        Regex("""/user/([A-Za-z0-9_-]{20,})""").find(v)?.let { return it.groupValues[1] }
        Regex("""douyin\.com/([A-Za-z0-9_.-]+)""").find(v)?.let { return it.groupValues[1] }
        return v
    }

    suspend fun verify(
        input: String,
        baseUrl: String = DEFAULT_BASE,
    ): VerifyResult = withContext(Dispatchers.IO) {
        val id = extract(input)
        if (id.isEmpty()) return@withContext VerifyResult(State.UNKNOWN, message = "先填抖音号或主页链接")

        val url = "$baseUrl/api/verify?uid=" + URLEncoder.encode(id, "UTF-8")
        val body = runCatching { get(url) }.getOrElse {
            return@withContext VerifyResult(State.UNKNOWN, message = "连不上核对服务，检查网络后重试")
        }
        if (body == null) return@withContext VerifyResult(State.UNKNOWN, message = "核对服务暂时不可用，稍后再试")

        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext VerifyResult(State.UNKNOWN, message = "服务返回异常，稍后再试")
        if (json.optString("status") == "unavailable" || !json.optBoolean("ok", false)) {
            return@withContext VerifyResult(State.UNKNOWN, message = "抖音通道暂时不可用，稍后再试")
        }
        VerifyResult(
            state = if (json.optBoolean("is_fan", false)) State.FAN else State.NOT_FAN,
            nickname = json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
            relation = json.optString("relation").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    suspend fun start(
        uid: String,
        awemeId: String = DOUYIN_AWEME_ID,
        platform: String = "douyin",
        baseUrl: String = DEFAULT_BASE,
    ): StartResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("platform", platform)
            .put("uid", uid)
            .put("oid", awemeId)
        val body = runCatching { post("$baseUrl/api/claim/start", payload.toString()) }.getOrNull()
            ?: return@withContext StartResult(message = "连不上核对服务，检查网络后重试")
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext StartResult(message = "服务返回异常，稍后再试")
        if (!json.optBoolean("ok", false)) {
            val serverMsg = json.optString("message").takeIf { it.isNotBlank() && it != "null" }
            return@withContext StartResult(
                message = serverMsg ?: "没能生成验证，稍后再试",
            )
        }
        StartResult(
            started = Started(
                code = json.optString("code"),
                expiresAt = json.optLong("expires") * 1000L,
                ttlSeconds = json.optInt("ttl", 600),
                hint = json.optString("hint"),
            ),
        )
    }

    suspend fun check(
        code: String,
        device: String,
        platform: String = "douyin",
        baseUrl: String = DEFAULT_BASE,
    ): CheckResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("platform", platform).put("code", code)
        // 带上设备指纹，服务端会把凭证锁死在这台机器上
        if (device.isNotBlank()) payload.put("device", device)
        val body = runCatching { post("$baseUrl/api/claim/check", payload.toString()) }.getOrNull()
            ?: return@withContext CheckResult(false, "unavailable", message = "连不上核对服务，稍后再试")
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext CheckResult(false, "unavailable", message = "服务返回异常，稍后再试")

        if (json.optBoolean("ok", false) && json.optBoolean("verified", false)) {
            return@withContext CheckResult(
                verified = true,
                nickname = json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
                matched = json.optString("matched").takeIf { it.isNotBlank() && it != "null" },
                license = json.optString("license").takeIf { it.isNotBlank() && it != "null" },
            )
        }
        val status = json.optString("status").ifBlank { "unknown" }
        val msg = when (status) {
            "code_not_found" -> "还没在评论区找到你的新留言。发完等几秒再点一次，记住要在 10 分钟内。"
            "already_used" -> "这次验证已经用掉了，重新点一次「激活」拿新的验证机会。"
            "expired" -> "超过 10 分钟了，重新点一次「激活」再走一遍。"
            "uid_mismatch" -> "评论区找到了，但留言的不是你填的这个账号。"
            "unavailable" -> json.optString("message").ifBlank { "读评论区暂时失败，稍后再试。" }
            "rate_limited" -> json.optString("message").ifBlank { "点太多次了，等几分钟再试。" }
            else -> json.optString("message").ifBlank { "暂时核对不了，稍后再试。" }
        }
        CheckResult(false, status, message = msg)
    }

    private fun get(url: String): String? = request(url, null)

    private fun post(url: String, body: String): String? = request(url, body)

    private fun request(url: String, body: String?): String? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 25_000
                requestMethod = if (body == null) "GET" else "POST"
                setRequestProperty("User-Agent", "DemuLightAlbum-fanclaim")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toByteArray()) }
                }
            }
            if (conn.responseCode == 200) {
                return conn.inputStream.bufferedReader().use { it.readText() }
            }
            // 401/500 也把响应体交给上层判断，避免丢掉 status:unavailable 这类语义
            return conn.errorStream?.bufferedReader()?.use { it.readText() }
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
