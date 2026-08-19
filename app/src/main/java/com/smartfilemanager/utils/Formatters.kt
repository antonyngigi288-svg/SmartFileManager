package com.smartfilemanager.utils

import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object Formatters {
    fun bytes(value: Long): String {
        if (value < 1024) return "$value B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        val exp = (ln(value.toDouble()) / ln(1024.0)).toInt().coerceIn(1, 4)
        return String.format(Locale.getDefault(), "%.1f %s", value / 1024.0.pow(exp.toDouble()), units[exp - 1])
    }
}
