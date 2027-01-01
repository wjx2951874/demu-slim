package com.handemu.slim.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * 安装包自检：正式版的签名指纹必须和内置值一致。
 *
 * 改包（反编译改代码再重新打包）一定要换一张证书重新签名，指纹随之改变，
 * 所以这一步能直接发现。debug 构建跳过，避免开发时装不上。
 *
 * 老实讲这段代码本身也能被删掉。它的价值在于：现在绕过要同时动三处
 * （入口判断、启动校验、这里），漏一处就进不去或者直接崩，
 * 成本比原来"删一个 if 就完事"高得多，顺手的改包者到这就停了。
 */
object ApkIntegrity {

    /** demu-release.jks / alias=demuslim 的证书 SHA-256 */
    private const val EXPECTED = "8094F5903A4E198BDDEF79A84636E7F371795CB6ECFF43C00EF9C3277DB71AD7"

    fun signatureDigests(context: Context): List<String> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(
            context.packageName,
            if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            },
        )
        @Suppress("DEPRECATION")
        val signers: Array<android.content.pm.Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            info.signatures
        }
        return (signers ?: emptyArray()).map { sig ->
            MessageDigest.getInstance("SHA-256")
                .digest(sig.toByteArray())
                .joinToString("") { "%02X".format(it.toInt() and 0xff) }
        }
    }

    fun isRepackaged(context: Context): Boolean {
        val debuggable =
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) return false
        return EXPECTED !in signatureDigests(context)
    }
}
