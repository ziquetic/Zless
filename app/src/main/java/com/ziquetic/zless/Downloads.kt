package com.ziquetic.zless

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.ziquetic.zless.filter.DownloadPolicy

/** Thin wrapper over Android's download service. It only lists files Zless itself saved. */
class Downloads(private val context: Context) {
    class Item(val id: Long, val name: String, val status: Int, val bytes: Long, val time: Long)

    private val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    /** [url] must already have passed the safety checks. */
    fun enqueue(url: String, file: DownloadPolicy.Choice, userAgent: String?, cookie: String?) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(file.name)
            .setMimeType(file.mimeType)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        userAgent?.let { request.addRequestHeader("User-Agent", it) }
        cookie?.let { request.addRequestHeader("Cookie", it) }
        if (Build.VERSION.SDK_INT >= 29) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Zless/${file.name}")
        } else {
            // Older Android would need a storage permission for the public folder.
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, file.name)
        }
        manager.enqueue(request)
    }

    fun list(): List<Item> {
        val items = ArrayList<Item>()
        manager.query(DownloadManager.Query())?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val title = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
            val status = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val bytes = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val time = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)
            while (cursor.moveToNext()) {
                items.add(Item(
                    cursor.getLong(id), cursor.getString(title).orEmpty(), cursor.getInt(status),
                    cursor.getLong(bytes), cursor.getLong(time)
                ))
            }
        }
        return items.sortedByDescending { it.time }
    }

    /** @return false if no app on the phone can open the file. */
    fun open(id: Long): Boolean {
        val uri = manager.getUriForDownloadedFile(id) ?: return false
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, manager.getMimeTypeForDownloadedFile(id))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Removes the entry and its file. */
    fun delete(id: Long) {
        manager.remove(id)
    }
}
