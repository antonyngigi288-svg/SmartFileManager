package com.smartfilemanager.smart.filenames

object FilenameAdvisor { fun clean(name: String) = name.trim().replace(Regex("\\s+"), " ") }
