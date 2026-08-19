package com.smartfilemanager.smart.duplicates

import com.smartfilemanager.model.FileItem

object DuplicateDetector {
    fun groups(items: List<FileItem>): List<List<FileItem>> = items.filterNot { it.isDirectory }
        .groupBy { it.name.lowercase() to it.size }.values.filter { it.size > 1 }
}
