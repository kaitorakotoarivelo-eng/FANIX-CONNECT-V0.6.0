package com.fanix.connect.core

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Msg(
    val id: String,
    val conv: String,
    val sender: String,
    val ts: Long,
    val kind: String,      // text, image, video, voice, file
    val body: String,      // texte, ou nom du fichier
    val path: String,
    val size: Long,
    val dur: Long,
    val status: Int,       // 0 en attente, 1 envoyé, 2 reçu, 3 lu (messages envoyés)
    val mine: Boolean,
    val unread: Boolean,
    val done: Boolean,     // fichier entièrement reçu
)

data class ChatGroup(val id: String, val name: String, val members: List<String>)
data class ConvRow(val conv: String, val lastTs: Long, val lastText: String, val lastKind: String, val unread: Int)

/** Historique local : SQLite, uniquement sur ce téléphone. */
class Db(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "fanix.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (id TEXT PRIMARY KEY, conv TEXT NOT NULL, sender TEXT NOT NULL, " +
                "ts INTEGER NOT NULL, kind TEXT NOT NULL, body TEXT NOT NULL, path TEXT NOT NULL, " +
                "size INTEGER NOT NULL, dur INTEGER NOT NULL, status INTEGER NOT NULL, mine INTEGER NOT NULL, " +
                "unread INTEGER NOT NULL, done INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_conv ON messages(conv, ts)")
        db.execSQL("CREATE TABLE chat_groups (id TEXT PRIMARY KEY, name TEXT NOT NULL, members TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun Cursor.toMsg() = Msg(
        id = getString(0), conv = getString(1), sender = getString(2), ts = getLong(3),
        kind = getString(4), body = getString(5), path = getString(6), size = getLong(7),
        dur = getLong(8), status = getInt(9), mine = getInt(10) == 1, unread = getInt(11) == 1,
        done = getInt(12) == 1
    )

    private val cols = "id, conv, sender, ts, kind, body, path, size, dur, status, mine, unread, done"

    /** @return false si le message existe déjà. */
    fun insert(m: Msg): Boolean {
        val cv = ContentValues().apply {
            put("id", m.id); put("conv", m.conv); put("sender", m.sender); put("ts", m.ts)
            put("kind", m.kind); put("body", m.body); put("path", m.path); put("size", m.size)
            put("dur", m.dur); put("status", m.status); put("mine", if (m.mine) 1 else 0)
            put("unread", if (m.unread) 1 else 0); put("done", if (m.done) 1 else 0)
        }
        return writableDatabase.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun get(id: String): Msg? =
        readableDatabase.rawQuery("SELECT $cols FROM messages WHERE id=?", arrayOf(id)).use {
            if (it.moveToFirst()) it.toMsg() else null
        }

    fun messages(conv: String): List<Msg> {
        val list = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT $cols FROM messages WHERE conv=? ORDER BY ts DESC LIMIT 400", arrayOf(conv)
        ).use { while (it.moveToNext()) list.add(it.toMsg()) }
        list.reverse()
        return list
    }

    fun setStatus(id: String, status: Int) {
        writableDatabase.execSQL(
            "UPDATE messages SET status=? WHERE id=? AND mine=1 AND status<?",
            arrayOf<Any>(status, id, status)
        )
    }

    fun setDone(id: String) {
        writableDatabase.execSQL("UPDATE messages SET done=1 WHERE id=?", arrayOf<Any>(id))
    }

    fun restartFile(id: String, path: String) {
        writableDatabase.execSQL("UPDATE messages SET done=0, path=? WHERE id=?", arrayOf<Any>(path, id))
    }

    /** Marque la discussion comme lue. @return les (id, expéditeur) des messages qui étaient non lus. */
    fun markReadConv(conv: String): List<Pair<String, String>> {
        val res = ArrayList<Pair<String, String>>()
        readableDatabase.rawQuery(
            "SELECT id, sender FROM messages WHERE conv=? AND mine=0 AND unread=1", arrayOf(conv)
        ).use { while (it.moveToNext()) res.add(it.getString(0) to it.getString(1)) }
        if (res.isNotEmpty()) {
            writableDatabase.execSQL("UPDATE messages SET unread=0 WHERE conv=? AND mine=0", arrayOf<Any>(conv))
        }
        return res
    }

    fun unreadTotal(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages WHERE mine=0 AND unread=1", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }

    fun conversations(): List<ConvRow> {
        val res = ArrayList<ConvRow>()
        readableDatabase.rawQuery(
            "SELECT conv, MAX(ts), SUM(unread) FROM messages GROUP BY conv", null
        ).use { c ->
            while (c.moveToNext()) {
                val conv = c.getString(0)
                var kind = "text"
                var body = ""
                readableDatabase.rawQuery(
                    "SELECT kind, body FROM messages WHERE conv=? ORDER BY ts DESC LIMIT 1", arrayOf(conv)
                ).use { c2 -> if (c2.moveToFirst()) { kind = c2.getString(0); body = c2.getString(1) } }
                res.add(ConvRow(conv, c.getLong(1), body, kind, c.getInt(2)))
            }
        }
        return res
    }

    /** Messages envoyés par moi, pas encore reçus (statut 0 ou 1), à renvoyer à la reconnexion. */
    fun resendable(): List<Msg> {
        val list = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT $cols FROM messages WHERE mine=1 AND status<2 ORDER BY ts ASC LIMIT 200", null
        ).use { while (it.moveToNext()) list.add(it.toMsg()) }
        return list
    }

    fun deleteConv(conv: String) {
        writableDatabase.execSQL("DELETE FROM messages WHERE conv=?", arrayOf<Any>(conv))
        if (conv.startsWith("G:")) writableDatabase.execSQL("DELETE FROM chat_groups WHERE id=?", arrayOf<Any>(conv))
    }

    fun saveGroup(g: ChatGroup) {
        val cv = ContentValues().apply {
            put("id", g.id); put("name", g.name); put("members", g.members.joinToString(","))
        }
        writableDatabase.insertWithOnConflict("chat_groups", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun group(id: String): ChatGroup? =
        readableDatabase.rawQuery("SELECT id, name, members FROM chat_groups WHERE id=?", arrayOf(id)).use {
            if (it.moveToFirst()) ChatGroup(it.getString(0), it.getString(1), it.getString(2).split(",").filter { s -> s.isNotEmpty() })
            else null
        }

    fun groups(): List<ChatGroup> {
        val list = ArrayList<ChatGroup>()
        readableDatabase.rawQuery("SELECT id, name, members FROM chat_groups", null).use {
            while (it.moveToNext()) {
                list.add(ChatGroup(it.getString(0), it.getString(1), it.getString(2).split(",").filter { s -> s.isNotEmpty() }))
            }
        }
        return list
    }
}
