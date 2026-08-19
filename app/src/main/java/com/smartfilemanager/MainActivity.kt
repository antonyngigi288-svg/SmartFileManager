package com.smartfilemanager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.smartfilemanager.fileengine.FileOperations
import com.smartfilemanager.model.FileItem
import com.smartfilemanager.search.FilenameSearch
import com.smartfilemanager.search.SearchFilters
import com.smartfilemanager.smart.duplicates.DuplicateDetector
import com.smartfilemanager.storage.SafStorageManager
import com.smartfilemanager.utils.Formatters

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val items = mutableListOf<FileItem>()
    private var treeUri: Uri? = null
    private val storage by lazy { SafStorageManager(this) }
    private val ops by lazy { FileOperations(this) }
    private val prefs by lazy { getSharedPreferences("smartfm", MODE_PRIVATE) }
    private val green = Color.rgb(23,107,91)
    private val bg = Color.rgb(244,247,246)
    private val text = Color.rgb(21,32,30)
    private val muted = Color.rgb(99,112,109)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        treeUri = prefs.getString("tree_uri", null)?.let(Uri::parse)
        buildShell()
        showHome()
        treeUri?.let { load(it) }
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(14)) }
        header.addView(TextView(this).apply { text = "Smart File Manager"; textSize = 27f; setTextColor(this@MainActivity.text); setTypeface(typeface, Typeface.BOLD) })
        status = TextView(this).apply { text = "Private • On-device • Ready"; textSize = 13f; setTextColor(muted); setPadding(0, dp(4), 0, 0) }
        header.addView(status)
        root.addView(header)

        val navScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), 0, dp(12), dp(10)) }
        listOf("Home" to ::showHome, "Files" to ::showFiles, "Search" to ::showSearch, "Important" to ::showImportant, "Categories" to ::showCategories, "Cleaner" to ::showCleaner).forEach { (label, action) ->
            nav.addView(button(label) { action() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)).apply { marginEnd = dp(8) })
        }
        navScroll.addView(nav); root.addView(navScroll)

        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(28)) }
        scroll.addView(content); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun showHome() {
        clear("Home", "Fast access to your storage")
        addCard("Storage access", if (treeUri == null) "Choose a folder to start managing files." else "Storage folder connected and permission saved.", "Choose folder") { chooseFolder() }
        val total = items.filterNot { it.isDirectory }.sumOf { it.size }
        addMetric("Files discovered", items.count { !it.isDirectory }.toString(), "Folders", items.count { it.isDirectory }.toString())
        addMetric("Visible size", Formatters.bytes(total), "Duplicates", DuplicateDetector.groups(items).sumOf { it.size - 1 }.toString())
        addCard("Privacy first", "Smart File Manager works locally. File browsing uses Android's Storage Access Framework so you explicitly choose what the app may access.")
    }

    private fun showFiles() {
        clear("Files", "Browse the selected storage folder")
        if (treeUri == null) { addCard("No folder selected", "Tap below and choose the folder you want Smart File Manager to access.", "Choose folder") { chooseFolder() }; return }
        if (items.isEmpty()) addCard("This folder is empty", "No accessible files were returned by Android.") else items.forEach(::addFileRow)
    }

    private fun showSearch() {
        clear("Search", "Find files instantly by filename")
        val input = EditText(this).apply { hint = "Search filenames…"; setSingleLine(); background = rounded(Color.WHITE, 18f); setPadding(dp(16),0,dp(16),0) }
        content.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(12) })
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(results)
        input.setOnEditorActionListener { _,_,_ -> renderSearch(results, input.text.toString()); true }
        content.addView(button("Search") { renderSearch(results, input.text.toString()) })
    }

    private fun renderSearch(box: LinearLayout, query: String) {
        box.removeAllViews(); FilenameSearch().search(items, query).forEach { box.addView(fileRowView(it)) }
        if (box.childCount == 0) box.addView(body("No matches found."))
    }

    private fun showImportant() {
        clear("Important", "Quick access to recently modified files")
        val recent = items.filterNot { it.isDirectory }.sortedByDescending { it.modified }.take(12)
        if (recent.isEmpty()) addCard("Nothing yet", "Your recently modified files will appear here.") else recent.forEach(::addFileRow)
    }

    private fun showCategories() {
        clear("Categories", "Automatic organization by file type")
        val groups = listOf("Images" to SearchFilters.images(items), "Videos" to SearchFilters.videos(items), "Audio" to SearchFilters.audio(items), "Documents" to SearchFilters.documents(items))
        groups.forEach { (name, data) -> addCard(name, "${data.size} items • ${Formatters.bytes(data.sumOf { it.size })}") }
    }

    private fun showCleaner() {
        clear("Cleaner", "Review possible space savings")
        val duplicates = DuplicateDetector.groups(items)
        val wasted = duplicates.sumOf { g -> g.drop(1).sumOf { it.size } }
        addMetric("Duplicate groups", duplicates.size.toString(), "Potential savings", Formatters.bytes(wasted))
        addCard("Safe cleaner", "Nothing is deleted automatically. Review duplicate candidates before removing anything.")
        duplicates.take(20).forEach { group -> addCard("Possible duplicate", "${group.first().name}\n${group.size} copies • ${Formatters.bytes(group.first().size)} each") }
    }

    private fun chooseFolder() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }, 41)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) data?.let { intent ->
            intent.data?.let { uri ->
                runCatching { storage.persistTreePermission(uri, intent.flags) }
                treeUri = uri; prefs.edit().putString("tree_uri", uri.toString()).apply(); load(uri); showFiles()
            }
        }
    }

    private fun load(uri: Uri) {
        status.text = "Scanning selected folder…"
        runCatching { storage.listChildren(uri) }.onSuccess { found -> items.clear(); items.addAll(found); status.text = "${found.size} items • Storage connected" }
            .onFailure { status.text = "Storage access needs attention"; Toast.makeText(this, it.message ?: "Unable to read folder", Toast.LENGTH_LONG).show() }
    }

    private fun addFileRow(item: FileItem) = content.addView(fileRowView(item))
    private fun fileRowView(item: FileItem): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(12), dp(10), dp(12)); background = rounded(Color.WHITE, 18f) }
        val icon = TextView(this).apply { text = if(item.isDirectory) "📁" else when { item.mimeType?.startsWith("image/")==true -> "🖼️"; item.mimeType?.startsWith("video/")==true -> "🎬"; item.mimeType?.startsWith("audio/")==true -> "🎵"; else -> "📄" }; textSize=26f }
        row.addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        words.addView(TextView(this).apply { text=item.name; textSize=15f; setTextColor(this@MainActivity.text); setTypeface(typeface,Typeface.BOLD); maxLines=1 })
        words.addView(TextView(this).apply { text=if(item.isDirectory) "Folder" else Formatters.bytes(item.size); textSize=12f; setTextColor(muted) })
        row.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT,1f))
        row.setOnClickListener { if (!item.isDirectory) ops.share(item.uri,item.mimeType) else Toast.makeText(this,"Folder navigation is planned for v2; choose it as the root for now.",Toast.LENGTH_SHORT).show() }
        row.setOnLongClickListener { fileMenu(item); true }
        return LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin=dp(10) }) }
    }

    private fun fileMenu(item: FileItem) {
        val options = if (item.isDirectory) arrayOf("Rename", "Delete") else arrayOf("Share", "Rename", "Delete")
        AlertDialog.Builder(this).setTitle(item.name).setItems(options) { _, which ->
            when(options[which]) {
                "Share" -> ops.share(item.uri,item.mimeType)
                "Rename" -> renameDialog(item)
                "Delete" -> AlertDialog.Builder(this).setTitle("Delete file?").setMessage("This action cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete") { _,_-> if(ops.delete(item.uri)){ items.remove(item); showFiles() } }.show()
            }
        }.show()
    }

    private fun renameDialog(item: FileItem) {
        val input=EditText(this).apply { setText(item.name); selectAll() }
        AlertDialog.Builder(this).setTitle("Rename").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_->
            val value=input.text.toString().trim(); if(value.isNotEmpty() && ops.rename(item.uri,value)!=null) treeUri?.let { load(it); showFiles() }
        }.show()
    }

    private fun clear(title: String, subtitle: String) { content.removeAllViews(); content.addView(TextView(this).apply { text=title; textSize=22f; setTypeface(typeface,Typeface.BOLD); setTextColor(this@MainActivity.text) }); content.addView(TextView(this).apply { text=subtitle; textSize=13f; setTextColor(muted); setPadding(0,dp(4),0,dp(16)) }) }
    private fun addCard(title: String, message: String, action: String?=null, onClick:(()->Unit)?=null) {
        val box=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(16),dp(18),dp(16)); background=rounded(Color.WHITE,20f) }
        box.addView(TextView(this).apply { text=title; textSize=17f; setTextColor(this@MainActivity.text); setTypeface(typeface,Typeface.BOLD) })
        box.addView(TextView(this).apply { text=message; textSize=13f; setTextColor(muted); setPadding(0,dp(6),0,if(action==null) 0 else dp(12)) })
        if(action!=null && onClick!=null) box.addView(button(action){onClick()})
        content.addView(box,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin=dp(12) })
    }
    private fun addMetric(a:String,av:String,b:String,bv:String) {
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        row.addView(metric(a,av),LinearLayout.LayoutParams(0,dp(104),1f).apply{marginEnd=dp(6)})
        row.addView(metric(b,bv),LinearLayout.LayoutParams(0,dp(104),1f).apply{marginStart=dp(6)})
        content.addView(row,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(104)).apply{bottomMargin=dp(12)})
    }
    private fun metric(label:String,value:String)=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(16),0,dp(16),0); background=rounded(Color.WHITE,20f); addView(TextView(this@MainActivity).apply{text=value;textSize=23f;setTextColor(green);setTypeface(typeface,Typeface.BOLD)});addView(TextView(this@MainActivity).apply{text=label;textSize=12f;setTextColor(muted)}) }
    private fun body(s:String)=TextView(this).apply{text=s;textSize=14f;setTextColor(muted);setPadding(0,dp(8),0,dp(12))}
    private fun button(label:String,onClick:()->Unit)=TextView(this).apply { text=label; gravity=Gravity.CENTER; setTextColor(Color.WHITE); textSize=13f; setTypeface(typeface,Typeface.BOLD); setPadding(dp(16),0,dp(16),0); background=rounded(green,16f); setOnClickListener{onClick()} }
    private fun rounded(color:Int,radius:Float)=GradientDrawable().apply{shape=GradientDrawable.RECTANGLE;setColor(color);cornerRadius=dp(radius.toInt()).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
