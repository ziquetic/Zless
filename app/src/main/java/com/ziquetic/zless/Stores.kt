package com.ziquetic.zless

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Locale

/** One account, kept only on this phone. */
class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    val exists: Boolean get() = prefs.contains("hash")

    val email: String get() = prefs.getString("email", "").orEmpty()

    var loggedIn: Boolean
        get() = prefs.getBoolean("loggedIn", false)
        set(value) = prefs.edit().putBoolean("loggedIn", value).apply()

    /** Slow on purpose (password hashing): call off the UI thread. */
    fun create(email: String, password: String) {
        val salt = PasswordHash.newSalt()
        prefs.edit()
            .putString("email", normalize(email))
            .putString("salt", PasswordHash.toHex(salt))
            .putString("hash", PasswordHash.toHex(PasswordHash.hash(password, salt)))
            .apply()
    }

    /** Slow on purpose: call off the UI thread, and only after [verifyPassword]. */
    fun changePassword(newPassword: String) = create(email, newPassword)

    fun verify(email: String, password: String): Boolean =
        normalize(email) == prefs.getString("email", null) && verifyPassword(password)

    fun verifyPassword(password: String): Boolean {
        val salt = prefs.getString("salt", null) ?: return false
        val hash = prefs.getString("hash", null) ?: return false
        return PasswordHash.matches(password, PasswordHash.fromHex(salt), PasswordHash.fromHex(hash))
    }

    /** Seconds left before another password attempt is allowed. */
    fun lockSecondsLeft(): Long {
        val left = prefs.getLong("lockedUntil", 0L) - System.currentTimeMillis()
        return if (left > 0) left / 1000 + 1 else 0
    }

    fun recordAttempt(success: Boolean) {
        val failures = if (success) 0 else prefs.getInt("failures", 0) + 1
        val edit = prefs.edit()
        if (failures >= 5) {
            edit.putInt("failures", 0).putLong("lockedUntil", System.currentTimeMillis() + 60_000)
        } else {
            edit.putInt("failures", failures)
        }
        edit.apply()
    }

    private fun normalize(email: String) = email.trim().lowercase(Locale.ROOT)
}

data class HistoryEntry(val title: String, val value: String, val time: Long)

/** Browsing and search history in a private SQLite file on this phone. */
class HistoryStore(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, " +
                "title TEXT NOT NULL, value TEXT NOT NULL, time INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun addPage(url: String, title: String) = add(PAGE, title, url)

    fun addSearch(query: String) = add(SEARCH, query, query)

    fun updateTitle(url: String, title: String) {
        val values = ContentValues().apply { put("title", title) }
        writableDatabase.update("history", values, "kind = ? AND value = ?", arrayOf(PAGE, url))
    }

    fun pages() = list(PAGE)

    fun searches() = list(SEARCH)

    fun clear() {
        writableDatabase.delete("history", null, null)
    }

    private fun add(kind: String, title: String, value: String) {
        // Skip reloads and repeated callbacks for the same entry.
        if (list(kind, 1).firstOrNull()?.value == value) return
        val values = ContentValues().apply {
            put("kind", kind)
            put("title", title)
            put("value", value)
            put("time", System.currentTimeMillis())
        }
        writableDatabase.insert("history", null, values)
        writableDatabase.execSQL(
            "DELETE FROM history WHERE id <= (SELECT MAX(id) FROM history) - $MAX_ROWS"
        )
    }

    private fun list(kind: String, limit: Int = 200): List<HistoryEntry> {
        val result = ArrayList<HistoryEntry>()
        readableDatabase.query(
            "history", arrayOf("title", "value", "time"), "kind = ?", arrayOf(kind),
            null, null, "id DESC", limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(HistoryEntry(cursor.getString(0), cursor.getString(1), cursor.getLong(2)))
            }
        }
        return result
    }

    private companion object {
        const val PAGE = "page"
        const val SEARCH = "search"
        const val MAX_ROWS = 3000
    }
}
