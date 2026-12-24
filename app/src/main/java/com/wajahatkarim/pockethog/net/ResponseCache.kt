package com.wajahatkarim.pockethog.net

import java.io.File
import java.security.MessageDigest

/**
 * Keeps raw API responses in the app's private cache folder, so opening a screen again costs PostHog nothing.
 * Files are named by a hash of host, project and request. Sign-out deletes them all.
 */
class ResponseCache(private val dir: File, private val maxBytes: Long = 25L * 1024 * 1024) {

    class Entry(val body: String, val savedAt: Long)

    fun get(key: String): Entry? {
        val file = file(key)
        val body = runCatching { if (file.exists()) file.readText() else null }.getOrNull() ?: return null
        return Entry(body, file.lastModified())
    }

    @Synchronized
    fun put(key: String, body: String) {
        runCatching {
            dir.mkdirs()
            val target = file(key)
            val temp = File.createTempFile("write", ".tmp", dir)
            temp.writeText(body)
            if (!temp.renameTo(target)) temp.delete()
            trim()
        }
    }

    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun trim() {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) return
            total -= file.length()
            file.delete()
        }
    }

    private fun file(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return File(dir, digest.joinToString("") { "%02x".format(it) })
    }
}
