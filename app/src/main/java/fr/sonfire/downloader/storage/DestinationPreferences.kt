package fr.sonfire.downloader.storage

import android.content.Context
import android.net.Uri

class DestinationPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("storage", Context.MODE_PRIVATE)

    fun selectedTree(): Uri? = preferences.getString(KEY_TREE, null)?.let(Uri::parse)
    fun saveTree(uri: Uri?) {
        preferences.edit().apply {
            if (uri == null) remove(KEY_TREE) else putString(KEY_TREE, uri.toString())
        }.apply()
    }

    companion object { private const val KEY_TREE = "destination_tree" }
}
