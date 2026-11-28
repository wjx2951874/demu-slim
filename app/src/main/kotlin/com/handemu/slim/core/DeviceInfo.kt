package com.handemu.slim.core

import android.os.Build

/**
 * 机型/系统名称解析。
 * 小米国行 ROM 的 Build.MODEL 常常是代号（dada）或型号编号（24129PN74C），
 * 真实市场名在 ro.product.marketname 里。
 */
object DeviceInfo {

    private fun prop(key: String): String = runCatching {
        val p = ProcessBuilder("/system/bin/getprop", key)
            .redirectErrorStream(true)
            .start()
        val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
        p.waitFor()
        out
    }.getOrDefault("")

    /** 代号（dada）、纯小写短串、空值 都不可用 */
    private fun usable(value: String, codename: String): Boolean {
        if (value.isBlank()) return false
        if (value.equals(codename, ignoreCase = true)) return false
        if (value.length <= 8 && value.all { it.isLowerCase() || it == '_' || it == '-' || it.isDigit() }) return false
        return true
    }

    /** 是否已经带品牌前缀，避免拼成 “Xiaomi 小米15” */
    private fun hasBrand(value: String): Boolean {
        val brands = listOf("xiaomi", "redmi", "poco", "小米", "红米")
        return brands.any { value.contains(it, ignoreCase = true) }
    }

    fun marketingModel(): String {
        val codename = prop("ro.product.device").ifBlank { Build.DEVICE }
        val candidates = listOf(
            prop("ro.product.marketname"),
            prop("ro.product.vendor.marketname"),
            prop("ro.product.odm.marketname"),
            prop("ro.product.model"),
            prop("ro.product.vendor.model"),
            Build.MODEL,
        )
        val picked = candidates.firstOrNull { usable(it, codename) } ?: Build.MODEL
        val brand = Build.MANUFACTURER.trim().replaceFirstChar { it.uppercase() }
        return if (brand.isBlank() || hasBrand(picked)) picked else "$brand $picked"
    }

    /** 例如 “HyperOS 4 · Android 17 (API 37)” */
    fun osName(): String {
        val android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val code = prop("ro.mi.os.version.code")
        val name = prop("ro.mi.os.version.name")
        val miui = prop("ro.miui.ui.version.name")
        val version = when {
            code.isNotBlank() -> code
            name.isNotBlank() -> name.removePrefix("OS").substringBefore('.')
            miui.isNotBlank() -> miui.removePrefix("V").substringBefore('.')
            else -> ""
        }
        val isMiui = code.isNotBlank() || name.isNotBlank()
        if (version.isBlank()) return android
        val prefix = if (isMiui) "HyperOS" else "MIUI"
        return "$prefix $version · $android"
    }

    /** 诊断用：原始值，方便判断读错了是哪一层的问题 */
    fun raw(): String =
        "model=${Build.MODEL}, device=${Build.DEVICE}, " +
            "marketname=${prop("ro.product.marketname")}, " +
            "os=${prop("ro.mi.os.version.name")}"
}
