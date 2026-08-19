package com.smartfilemanager.search

import com.smartfilemanager.model.FileItem

class FilenameSearch {
    fun search(items: List<FileItem>, query: String): List<FileItem> =
        if (query.isBlank()) items else items.filter { it.name.contains(query, ignoreCase = true) }
}
