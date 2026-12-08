package com.ziquetic.zless.filter

import java.net.MalformedURLException
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

/** Only ordinary study and media files may be saved. Apps and web pages never. */
object DownloadPolicy {
    data class Choice(val name: String, val mimeType: String)

    private const val OFFICE = "application/vnd.openxmlformats-officedocument"

    private val safeTypes = linkedMapOf(
        "pdf" to "application/pdf",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "doc" to "application/msword",
        "docx" to "$OFFICE.wordprocessingml.document",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "$OFFICE.presentationml.presentation",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "$OFFICE.spreadsheetml.sheet",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "wav" to "audio/wav",
        "mp4" to "video/mp4"
    )

    private val neverNames = setOf(
        "apk", "apks", "apkm", "xapk", "aab", "dex", "jar", "exe", "msi", "bat", "sh", "js",
        "html", "htm", "svg", "zip", "rar", "7z"
    )

    private const val APK_TYPE = "application/vnd.android.package-archive"

    /** @return what to save the file as, or null if it must not be downloaded. */
    fun choose(url: String, contentDisposition: String?, contentType: String?): Choice? {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (type == APK_TYPE) return null
        var name = clean(nameFromHeader(contentDisposition) ?: nameFromUrl(url) ?: "download")
        var extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension in neverNames) return null
        if (extension !in safeTypes) {
            // "get.php" or a name with no ending: trust the server's type only if it is safe.
            extension = safeTypes.entries.firstOrNull { it.value == type }?.key ?: return null
            name = "$name.$extension"
        }
        return Choice(name, safeTypes.getValue(extension))
    }

    private fun nameFromHeader(header: String?): String? {
        if (header == null) return null
        val encoded = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.get(1)
        if (encoded != null) return decode(encoded.trim())
        val plain = Regex("filename\\s*=\\s*(\"([^\"]*)\"|[^;]+)", RegexOption.IGNORE_CASE)
            .find(header) ?: return null
        val quoted = plain.groups[2]?.value
        return (quoted ?: plain.groupValues[1].trim()).ifBlank { null }
    }

    private fun nameFromUrl(url: String): String? = try {
        decode(URL(url).path.substringAfterLast('/')).ifBlank { null }
    } catch (_: MalformedURLException) {
        null
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun clean(raw: String): String {
        val name = raw.substringAfterLast('/').substringAfterLast('\\')
            .filter {
                // FORMAT characters include the right-to-left override used to disguise names.
                !it.isISOControl() && it.category != CharCategory.FORMAT && it !in ":*?\"<>|"
            }
            .trim(' ', '.')
        if (name.isEmpty()) return "download"
        if (name.length <= 80) return name
        val extension = name.substringAfterLast('.', "").take(10)
        return if (extension.isEmpty()) name.take(80) else name.take(70) + "." + extension
    }
}
