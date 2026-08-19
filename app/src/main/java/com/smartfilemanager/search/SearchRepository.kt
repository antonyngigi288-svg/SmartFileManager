package com.smartfilemanager.search

import com.smartfilemanager.model.FileItem

class SearchRepository { private val filename = FilenameSearch(); fun search(items: List<FileItem>, q: String)=filename.search(items,q) }
