package com.handemu.slim.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 校验酷安关注状态：和提权工具那套一样，认昵称或 UID。 */
enum class FollowState { FOLLOWING, NOT_FOLLOWING, UNKNOWN }

data class VerifyResult(
    val state: FollowState,
    val uid: String? = null,
    val name: String? = null,
    val message: String? = null,
)

object FanVerify {

    private const val VERIFY_URL = "https://demu.handemu.com/api/verify"

    suspend fun verify(identifier: String, fresh: Boolean = true): VerifyResult =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val raw = identifier.trim()
                if (raw.isEmpty()) return@withContext VerifyResult(FollowState.UNKNOWN, message = "先填酷安昵称或 UID")
                val param = if (raw.all { it.isDigit() } && raw.length >= 5) {
                    "uid=$raw"
                } else {
                    "name=" + URLEncoder.encode(raw, "UTF-8")
                }
                val url = URL("$VERIFY_URL?$param&fresh=${if (fresh) 1 else 0}")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 20000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "DemuLightAlbum-activation")
                }
                when (val code = conn.responseCode) {
                    429 -> {
                        val body = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                        val msg = runCatching { JSONObject(body).optString("message") }.getOrNull()
                        return@withContext VerifyResult(
                            FollowState.UNKNOWN,
                            message = msg?.takeIf { it.isNotBlank() } ?: "10 分钟内最多校验两次，稍等一会儿再试",
                        )
                    }
                    200 -> Unit
                    else -> return@withContext VerifyResult(FollowState.UNKNOWN, message = "服务器返回 $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val note = json.optString("message").takeIf { it.isNotBlank() }
                if (!json.optBoolean("known", false)) {
                    return@withContext VerifyResult(FollowState.UNKNOWN, message = note ?: "服务端还没有你的关注记录，过几分钟再试")
                }
                val match = json.optJSONObject("match")
                val uid = match?.optString("uid")?.takeIf { it.isNotBlank() }
                val name = match?.optString("name")?.takeIf { it.isNotBlank() }
                val state = if (json.optBoolean("found", false)) FollowState.FOLLOWING else FollowState.NOT_FOLLOWING
                VerifyResult(state, uid, name, note)
            } catch (t: Throwable) {
                VerifyResult(FollowState.UNKNOWN, message = "连不上校验服务器，检查一下网络")
            } finally {
                conn?.disconnect()
            }
        }
}
