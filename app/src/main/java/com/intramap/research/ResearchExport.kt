package com.intramap.research

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

private fun researchDir(context: Context) = File(context.applicationContext.filesDir, "research")

/** Number of saved research files (session logs and sensor CSVs). */
fun researchFileCount(context: Context): Int =
    researchDir(context).listFiles { f -> f.isFile && f.length() > 0 }?.size ?: 0

/**
 * Opens the share sheet with the most recent research files (up to 'limit' files, newest first)
 * so they can be sent to a computer. Returns false when there is nothing to share.
 */
fun exportResearchFiles(context: Context, limit: Int = 12): Boolean {
    val files = researchDir(context).listFiles { f -> f.isFile && f.length() > 0 }
        ?.sortedByDescending { it.lastModified() }
        ?.take(limit)
        .orEmpty()
    if (files.isEmpty()) return false
    val authority = "${context.packageName}.researchfiles"
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, authority, it) })
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        putExtra(Intent.EXTRA_SUBJECT, "IntraMap research files")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, "Export research files").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(chooser)
    return true
}
