package com.smartfilemanager.model

data class FileNote(val fileUri: String, val note: String, val updatedAt: Long = System.currentTimeMillis())
