package com.smartfilemanager.storage

import com.smartfilemanager.model.FileItem

class StorageScanner {
    fun totalBytes(items: List<FileItem>): Long = items.filterNot { it.isDirectory }.sumOf { it.size }
}
