package com.smartfilemanager.smart.dates

import java.text.DateFormat
import java.util.Date

object DateHelper { fun format(value: Long): String = if (value <= 0) "Unknown" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(value)) }
