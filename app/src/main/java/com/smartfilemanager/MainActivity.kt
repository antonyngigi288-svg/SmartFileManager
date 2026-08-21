package com.smartfilemanager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.smartfilemanager.fileengine.FileOperations
import com.smartfilemanager.model.FileItem
import com.smartfilemanager.search.FilenameSearch
import com.smartfilemanager.smart.duplicates.DuplicateDetector
import com.smartfilemanager.storage.SafStorageManager
import com.smartfilemanager.utils.Formatters
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val allItems = mutableListOf<FileItem>()
    private var visibleItems = mutableListOf<FileItem>()
    private var treeUri: Uri? = null
    private var currentFolder: Uri? = null
    private val folderStack = ArrayDeque<Uri>()
    private val storage by lazy { SafStorageManager(this) }
    private val ops by lazy { FileOperations(this) }
    private val prefs by lazy { getSharedPreferences("smartfm", MODE_PRIVATE) }

    private val bg = Color.rgb(7, 12, 18)
    private val surface = Color.rgb(16, 24, 33)
    private val surface2 = Color.rgb(22, 33, 45)
    private val primary = Color.rgb(35, 139, 255)
    private val accent = Color.rgb(255, 183, 38)
    private val textColor = Color.rgb(239, 246, 255)
    private val muted = Color.rgb(145, 163, 181)
    private val good = Color.rgb(47, 201, 129)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        treeUri = prefs.getString("tree_uri", null)?.let(Uri::parse)
        buildShell()
        showHome()
        treeUri?.let { scanAll(it) }
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(12)) }
        val logo = TextView(this).apply { text = "📁✦"; textSize = 25f; gravity = Gravity.CENTER; background = rounded(surface2, 16f) }
        header.addView(logo, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(12) })
        val headWords = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headWords.addView(TextView(this).apply { text = "SmartFileManager"; textSize = 24f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD) })
        status = TextView(this).apply { text = "On-device • Ready"; textSize = 12f; setTextColor(muted); setPadding(0, dp(3), 0, 0) }
        headWords.addView(status)
        header.addView(headWords, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)

        val navScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), 0, dp(12), dp(10)) }
        listOf("⌂ Home" to ::showHome, "▣ Files" to ::showFiles, "⌕ Search" to ::showSearch, "★ Recent" to ::showRecent, "▦ Categories" to ::showCategories, "✦ Cleaner" to ::showCleaner).forEach { (label, action) ->
            nav.addView(button(label) { action() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)).apply { marginEnd = dp(8) })
        }
        navScroll.addView(nav); root.addView(navScroll)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(30)) }
        scroll.addView(content); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun showHome() {
        clear("Storage overview", "Your files, automatically organized")
        if (treeUri == null) {
            addHero("Connect your storage", "Choose Internal Storage or another folder once. SmartFileManager will recursively scan everything Android allows inside it.", "SELECT STORAGE") { chooseFolder() }
            return
        }
        val files = allItems.filterNot { it.isDirectory }
        val total = files.sumOf { it.size }
        addHero("Smart scan", if (allItems.isEmpty()) "Scanning your selected storage…" else "${files.size} files indexed across ${allItems.count { it.isDirectory }} folders.", "RESCAN") { treeUri?.let(::scanAll) }
        addMetric("Indexed", files.size.toString(), "Visible size", Formatters.bytes(total))
        addMetric("Folders", allItems.count { it.isDirectory }.toString(), "Duplicates", DuplicateDetector.groups(allItems).sumOf { it.size - 1 }.toString())
        section("Quick categories")
        categoryCard("🖼", "Images", category("images"))
        categoryCard("▶", "Videos", category("videos"))
        categoryCard("♫", "Audio", category("audio"))
        categoryCard("▤", "Documents", category("documents"))
        categoryCard("🤖", "APKs", category("apks"))
        categoryCard("▰", "Archives", category("archives"))
        categoryCard("↓", "Downloads", category("downloads"))
        categoryCard("◉", "Large files", category("large"))
    }

    private fun showFiles() {
        clear("Files", "Browse folders and files")
        val root = treeUri ?: run { addHero("Storage not connected", "Select storage first.", "SELECT STORAGE") { chooseFolder() }; return }
        if (currentFolder == null) currentFolder = storage.rootDocumentUri(root)
        addSmallAction(if (folderStack.isEmpty()) "↻ Refresh folder" else "← Back") {
            if (folderStack.isNotEmpty()) { currentFolder = folderStack.removeLast(); loadFolder() } else loadFolder()
        }
        loadFolder()
    }

    private fun loadFolder() {
        val tree = treeUri ?: return
        val folder = currentFolder ?: storage.rootDocumentUri(tree)
        status.text = "Opening folder…"
        thread {
            val found = runCatching { storage.listChildren(tree, folder) }
            runOnUiThread {
                found.onSuccess { list ->
                    visibleItems = list.toMutableList(); status.text = "${list.size} items • Storage connected"
                    val old = content.childCount
                    while (content.childCount > 3) content.removeViewAt(content.childCount - 1)
                    if (list.isEmpty()) addCard("Empty folder", "No accessible items here.") else list.forEach(::addFileRow)
                }.onFailure { status.text = "Unable to open folder"; Toast.makeText(this, it.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun showSearch() {
        clear("Search", "Search the complete scanned index")
        val input = EditText(this).apply { hint = "Search all filenames…"; setHintTextColor(muted); setTextColor(textColor); setSingleLine(); background = rounded(surface, 18f); setPadding(dp(16), 0, dp(16), 0) }
        content.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(10) })
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(button("SEARCH") { renderSearch(results, input.text.toString()) })
        content.addView(results)
        input.setOnEditorActionListener { _, _, _ -> renderSearch(results, input.text.toString()); true }
    }

    private fun renderSearch(box: LinearLayout, query: String) {
        box.removeAllViews(); val matches = FilenameSearch().search(allItems, query)
        if (matches.isEmpty()) box.addView(body("No matches found.")) else matches.take(300).forEach { box.addView(fileRowView(it)) }
    }

    private fun showRecent() {
        clear("Recent", "Recently modified files")
        val recent = allItems.filterNot { it.isDirectory }.sortedByDescending { it.modified }.take(100)
        if (recent.isEmpty()) addCard("Nothing indexed yet", "Run a storage scan first.") else recent.forEach(::addFileRow)
    }

    private fun showCategories() {
        clear("Categories", "Automatic organization across your storage")
        listOf("Images" to "images", "Videos" to "videos", "Audio" to "audio", "Documents" to "documents", "APKs" to "apks", "Archives" to "archives", "Downloads" to "downloads", "Large files" to "large", "Other files" to "other").forEach { (name, key) -> categoryCard("◆", name, category(key)) }
    }

    private fun category(key: String): List<FileItem> {
        val files = allItems.filterNot { it.isDirectory }
        fun ext(i: FileItem) = i.name.substringAfterLast('.', "").lowercase()
        return when (key) {
            "images" -> files.filter { it.mimeType?.startsWith("image/") == true }
            "videos" -> files.filter { it.mimeType?.startsWith("video/") == true }
            "audio" -> files.filter { it.mimeType?.startsWith("audio/") == true }
            "documents" -> files.filter { it.mimeType?.startsWith("text/") == true || ext(it) in setOf("pdf","doc","docx","xls","xlsx","ppt","pptx","txt","csv","rtf","odt") }
            "apks" -> files.filter { ext(it) == "apk" || it.mimeType == "application/vnd.android.package-archive" }
            "archives" -> files.filter { ext(it) in setOf("zip","rar","7z","tar","gz","bz2","xz") }
            "downloads" -> files.filter { it.uri.toString().contains("Download", true) }
            "large" -> files.filter { it.size >= 100L * 1024 * 1024 }.sortedByDescending { it.size }
            "other" -> files.filter { f -> listOf("images","videos","audio","documents","apks","archives").all { f !in category(it) } }
            else -> emptyList()
        }
    }

    private fun categoryCard(icon: String, name: String, data: List<FileItem>) {
        val msg = "${data.size} files • ${Formatters.bytes(data.sumOf { it.size })}"
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = rounded(surface, 18f) }
        box.addView(TextView(this).apply { text = icon; textSize = 23f; setTextColor(primary); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(TextView(this@MainActivity).apply { text = name; textSize = 16f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD) }); addView(TextView(this@MainActivity).apply { text = msg; textSize = 12f; setTextColor(muted) }) }
        box.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); box.addView(TextView(this).apply { text = "›"; textSize = 28f; setTextColor(muted) })
        box.setOnClickListener { showCategory(name, data) }
        content.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(9) })
    }

    private fun showCategory(name: String, data: List<FileItem>) {
        clear(name, "${data.size} automatically grouped files")
        if (data.isEmpty()) addCard("Nothing here yet", "No matching files were found in the current scan.") else data.take(1000).forEach(::addFileRow)
    }

    private fun showCleaner() {
        clear("Cleaner", "Review space before removing anything")
        val duplicates = DuplicateDetector.groups(allItems)
        val wasted = duplicates.sumOf { g -> g.drop(1).sumOf { it.size } }
        val large = category("large")
        addMetric("Duplicate groups", duplicates.size.toString(), "Potential savings", Formatters.bytes(wasted))
        addMetric("Large files", large.size.toString(), "Large file size", Formatters.bytes(large.sumOf { it.size }))
        addCard("Safe by design", "SmartFileManager never automatically deletes your files. Long-press a file to review actions.")
        duplicates.take(30).forEach { group -> addCard("Possible duplicate", "${group.first().name}\n${group.size} matching candidates • ${Formatters.bytes(group.first().size)} each") }
    }

    private fun scanAll(uri: Uri) {
        status.text = "Smart scan running…"
        thread {
            val found = runCatching { storage.scanRecursive(uri) }
            runOnUiThread {
                found.onSuccess { list -> allItems.clear(); allItems.addAll(list); status.text = "${list.count { !it.isDirectory }} files indexed"; showHome() }
                    .onFailure { status.text = "Storage access needs attention"; Toast.makeText(this, it.message ?: "Scan failed", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun chooseFolder() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION) }, 41)
    }

    @Deprecated("Deprecated in Android API; retained for minSdk compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) data?.data?.let { uri ->
            runCatching { storage.persistTreePermission(uri, data.flags) }
            treeUri = uri; currentFolder = storage.rootDocumentUri(uri); folderStack.clear(); prefs.edit().putString("tree_uri", uri.toString()).apply(); scanAll(uri)
        }
    }

    private fun addFileRow(item: FileItem) = content.addView(fileRowView(item))
    private fun fileRowView(item: FileItem): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(12), dp(10), dp(12)); background = rounded(surface, 17f) }
        val iconText = when { item.isDirectory -> "📁"; item.mimeType?.startsWith("image/") == true -> "▧"; item.mimeType?.startsWith("video/") == true -> "▶"; item.mimeType?.startsWith("audio/") == true -> "♫"; item.name.endsWith(".apk", true) -> "🤖"; else -> "▤" }
        row.addView(TextView(this).apply { text = iconText; textSize = 23f; setTextColor(if (item.isDirectory) accent else primary); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        words.addView(TextView(this).apply { text = item.name; textSize = 14f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD); maxLines = 1 })
        words.addView(TextView(this).apply { text = if (item.isDirectory) "Folder" else Formatters.bytes(item.size); textSize = 12f; setTextColor(muted) })
        row.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(this).apply { text = if (item.isDirectory) "›" else "⋮"; textSize = 24f; setTextColor(muted); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(36), dp(44)))
        row.setOnClickListener {
            if (item.isDirectory && treeUri != null) { currentFolder?.let { folderStack.addLast(it) }; currentFolder = item.uri; showFiles() }
            else if (!item.isDirectory) ops.share(item.uri, item.mimeType)
        }
        row.setOnLongClickListener { fileMenu(item); true }
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }) }
    }

    private fun fileMenu(item: FileItem) {
        val options = if (item.isDirectory) arrayOf("Rename", "Delete") else arrayOf("Share", "Rename", "Delete")
        AlertDialog.Builder(this).setTitle(item.name).setItems(options) { _, which -> when (options[which]) {
            "Share" -> ops.share(item.uri, item.mimeType)
            "Rename" -> renameDialog(item)
            "Delete" -> AlertDialog.Builder(this).setTitle("Delete?").setMessage("This cannot be undone.").setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ -> if (ops.delete(item.uri)) treeUri?.let(::scanAll) }.show()
        }}.show()
    }

    private fun renameDialog(item: FileItem) {
        val input = EditText(this).apply { setText(item.name); selectAll() }
        AlertDialog.Builder(this).setTitle("Rename").setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
            val value = input.text.toString().trim(); if (value.isNotEmpty() && ops.rename(item.uri, value) != null) treeUri?.let(::scanAll)
        }.show()
    }

    private fun clear(title: String, subtitle: String) { content.removeAllViews(); content.addView(TextView(this).apply { text = title; textSize = 23f; setTypeface(typeface, Typeface.BOLD); setTextColor(textColor) }); content.addView(TextView(this).apply { text = subtitle; textSize = 13f; setTextColor(muted); setPadding(0, dp(4), 0, dp(16)) }) }
    private fun section(title: String) = content.addView(TextView(this).apply { text = title; textSize = 17f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(7), 0, dp(10)) })
    private fun addHero(title: String, message: String, action: String, onClick: () -> Unit) { val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(18)); background = rounded(surface2, 22f) }; box.addView(TextView(this).apply { text = "✦  $title"; textSize = 19f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD) }); box.addView(TextView(this).apply { text = message; textSize = 13f; setTextColor(muted); setPadding(0, dp(8), 0, dp(14)) }); box.addView(button(action) { onClick() }); content.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }) }
    private fun addCard(title: String, message: String) { val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(17), dp(15), dp(17), dp(15)); background = rounded(surface, 18f) }; box.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(textColor); setTypeface(typeface, Typeface.BOLD) }); box.addView(TextView(this).apply { text = message; textSize = 12f; setTextColor(muted); setPadding(0, dp(5), 0, 0) }); content.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(9) }) }
    private fun addSmallAction(label: String, onClick: () -> Unit) = content.addView(button(label, onClick), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply { bottomMargin = dp(10) })
    private fun addMetric(a: String, av: String, b: String, bv: String) { val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; row.addView(metric(a, av), LinearLayout.LayoutParams(0, dp(100), 1f).apply { marginEnd = dp(5) }); row.addView(metric(b, bv), LinearLayout.LayoutParams(0, dp(100), 1f).apply { marginStart = dp(5) }); content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100)).apply { bottomMargin = dp(10) }) }
    private fun metric(label: String, value: String) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(15), 0, dp(15), 0); background = rounded(surface, 18f); addView(TextView(this@MainActivity).apply { text = value; textSize = 21f; setTextColor(good); setTypeface(typeface, Typeface.BOLD) }); addView(TextView(this@MainActivity).apply { text = label; textSize = 11f; setTextColor(muted) }) }
    private fun body(s: String) = TextView(this).apply { text = s; textSize = 14f; setTextColor(muted); setPadding(0, dp(12), 0, dp(12)) }
    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply { text = label; gravity = Gravity.CENTER; setTextColor(textColor); textSize = 12f; setTypeface(typeface, Typeface.BOLD); setPadding(dp(15), 0, dp(15), 0); background = rounded(primary, 14f); setOnClickListener { onClick() } }
    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(color); cornerRadius = dp(radius.toInt()).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
