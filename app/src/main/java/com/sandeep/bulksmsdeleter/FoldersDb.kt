package com.sandeep.bulksmsdeleter

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Locale

data class SmsFolder(
    val id: Long,
    val name: String,
    val colorHex: String,
    val sortOrder: Int,
    val ruleKeywords: String // comma-separated sender/keyword auto-match rules
)

/**
 * Additive, non-destructive local SQLite database for Custom Folders & manual thread organization (#4).
 * Never alters Android's system Telephony.Sms table — existing SMS history stays 100% intact.
 */
class FoldersDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS folders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                color_hex TEXT NOT NULL DEFAULT '#7DD3FC',
                sort_order INTEGER NOT NULL DEFAULT 0,
                rule_keywords TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thread_folder_map (
                sender_key TEXT NOT NULL,
                folder_id INTEGER NOT NULL,
                PRIMARY KEY (sender_key, folder_id),
                FOREIGN KEY (folder_id) REFERENCES folders(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        // Seed default "Work" folder for Work Profile Separation (#6)
        db.insertWithOnConflict(
            "folders",
            null,
            ContentValues().apply {
                put("name", WORK_FOLDER_NAME)
                put("color_hex", "#34D399")
                put("sort_order", 0)
                put("rule_keywords", "slack,jira,office,hr,payroll,meeting,teams,zoom")
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive future migrations only — never drop user folder tables
        onCreate(db)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun getAllFolders(): List<SmsFolder> {
        val list = mutableListOf<SmsFolder>()
        readableDatabase.query(
            "folders",
            arrayOf("id", "name", "color_hex", "sort_order", "rule_keywords"),
            null, null, null, null,
            "sort_order ASC, id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SmsFolder(
                        id = c.getLong(0),
                        name = c.getString(1),
                        colorHex = c.getString(2),
                        sortOrder = c.getInt(3),
                        ruleKeywords = c.getString(4)
                    )
                )
            }
        }
        return list
    }

    fun createFolder(name: String, colorHex: String = "#7DD3FC", rules: String = ""): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        val nextOrder = getAllFolders().maxOfOrNull { it.sortOrder + 1 } ?: 0
        return writableDatabase.insertWithOnConflict(
            "folders",
            null,
            ContentValues().apply {
                put("name", clean)
                put("color_hex", colorHex)
                put("sort_order", nextOrder)
                put("rule_keywords", rules.trim())
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    fun renameFolder(id: Long, newName: String, newColor: String? = null, newRules: String? = null) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val cv = ContentValues().apply {
            put("name", clean)
            if (newColor != null) put("color_hex", newColor)
            if (newRules != null) put("rule_keywords", newRules.trim())
        }
        writableDatabase.update("folders", cv, "id = ?", arrayOf(id.toString()))
    }

    fun moveFolder(id: Long, delta: Int) {
        val all = getAllFolders().toMutableList()
        val idx = all.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in all.indices) return
        val tmp = all[idx]
        all[idx] = all[target]
        all[target] = tmp
        val db = writableDatabase
        db.beginTransaction()
        try {
            all.forEachIndexed { order, f ->
                db.update(
                    "folders",
                    ContentValues().apply { put("sort_order", order) },
                    "id = ?",
                    arrayOf(f.id.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteFolder(id: Long) {
        writableDatabase.delete("folders", "id = ?", arrayOf(id.toString()))
    }

    fun assignThread(senderKey: String, folderId: Long, assigned: Boolean) {
        if (assigned) {
            writableDatabase.insertWithOnConflict(
                "thread_folder_map",
                null,
                ContentValues().apply {
                    put("sender_key", senderKey)
                    put("folder_id", folderId)
                },
                SQLiteDatabase.CONFLICT_IGNORE
            )
        } else {
            writableDatabase.delete(
                "thread_folder_map",
                "sender_key = ? AND folder_id = ?",
                arrayOf(senderKey, folderId.toString())
            )
        }
    }

    fun getFolderIdsForThread(senderKey: String): Set<Long> {
        val out = mutableSetOf<Long>()
        readableDatabase.query(
            "thread_folder_map",
            arrayOf("folder_id"),
            "sender_key = ?",
            arrayOf(senderKey),
            null, null, null
        ).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0))
        }
        return out
    }

    fun getSenderKeysInFolder(folderId: Long): Set<String> {
        val out = mutableSetOf<String>()
        readableDatabase.query(
            "thread_folder_map",
            arrayOf("sender_key"),
            "folder_id = ?",
            arrayOf(folderId.toString()),
            null, null, null
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun itemMatchesFolder(item: SmsItem, folder: SmsFolder, explicitKeys: Set<String>): Boolean {
        val key = SmsClassifier.normalizeSenderKey(item.address)
        if (explicitKeys.contains(key)) return true
        val rules = folder.ruleKeywords.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        if (rules.isEmpty()) return false
        val hay = "${item.address} ${item.displayName} ${item.body}".lowercase(Locale.ROOT)
        return rules.any { hay.contains(it) }
    }

    fun isWorkSender(senderAddress: String, body: String): Boolean {
        val work = getAllFolders().firstOrNull { it.name.equals(WORK_FOLDER_NAME, ignoreCase = true) } ?: return false
        val key = SmsClassifier.normalizeSenderKey(senderAddress)
        if (getSenderKeysInFolder(work.id).contains(key)) return true
        val rules = work.ruleKeywords.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        val hay = "$senderAddress $body".lowercase(Locale.ROOT)
        return rules.any { hay.contains(it) }
    }

    companion object {
        const val DB_NAME = "sms_folders.db"
        const val DB_VERSION = 1
        const val WORK_FOLDER_NAME = "Work"

        @Volatile
        private var instance: FoldersDb? = null

        fun get(context: Context): FoldersDb =
            instance ?: synchronized(this) {
                instance ?: FoldersDb(context).also { instance = it }
            }
    }
}
