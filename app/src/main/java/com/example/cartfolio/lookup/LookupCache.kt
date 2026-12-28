package com.example.cartfolio.lookup

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Remembers what the product databases answered, so looking up the same thing again
 * doesn't use up the daily limit. It holds text only, including links to pictures but never the
 * pictures themselves, and it has nothing to do with the collection: emptying it is always safe.
 */
internal class LookupCache(
    private val dir: File,
    private val maxEntries: Int = 300,
    private val maxBytes: Long = 5_000_000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** [fresh] is false once an answer is old enough to be worth asking for again. */
    class Entry(val body: String, val fresh: Boolean)

    @Synchronized
    fun get(key: String): Entry? {
        val file = fileFor(key)
        val saved = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return null
        val age = now() - saved.optLong("savedAt")
        val keepFor = if (saved.optBoolean("empty")) EMPTY_FRESH_MS else FRESH_MS
        // The file's date records when it was last used, which decides what gets cleared first
        file.setLastModified(now())
        return Entry(saved.optString("body"), fresh = age in 0..keepFor)
    }

    @Synchronized
    fun put(key: String, body: String, empty: Boolean) {
        runCatching {
            dir.mkdirs()
            val file = fileFor(key)
            // Written beside the real file first, so a half-written answer is never read back
            val temp = File(dir, "${file.name}.tmp")
            temp.writeText(JSONObject().put("savedAt", now()).put("empty", empty).put("body", body).toString())
            if (!temp.renameTo(file)) temp.delete()
            file.setLastModified(now())
            trim()
        }
    }

    private fun trim() {
        val files = dir.listFiles().orEmpty().sortedByDescending(File::lastModified)
        var bytes = 0L
        files.forEachIndexed { i, file ->
            bytes += file.length()
            if (i >= maxEntries || bytes > maxBytes) file.delete()
        }
    }

    private fun fileFor(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return File(dir, hash.joinToString("") { "%02x".format(it) })
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val FRESH_MS = 60 * DAY_MS
        /** Something that wasn't listed may be added soon, so ask again sooner. */
        const val EMPTY_FRESH_MS = 3 * DAY_MS
    }
}
