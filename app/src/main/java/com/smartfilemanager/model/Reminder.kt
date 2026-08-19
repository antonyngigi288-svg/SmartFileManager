package com.smartfilemanager.model

data class Reminder(val id: Long, val fileUri: String, val title: String, val timeMillis: Long)
