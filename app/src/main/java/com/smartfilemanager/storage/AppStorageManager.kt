package com.smartfilemanager.storage

import android.content.Context
import java.io.File

class AppStorageManager(private val context: Context) {
    fun cacheSize(): Long = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf(File::length)
}
