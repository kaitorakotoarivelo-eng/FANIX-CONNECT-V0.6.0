package com.fanix.connect.services

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fanix.connect.FanixApp
import com.fanix.connect.core.ChatGroup
import com.fanix.connect.core.Crypto
import com.fanix.connect.core.Db
import com.fanix.connect.core.Journal
import com.fanix.connect.core.Msg
import com.fanix.connect.core.Notifier
import com.fanix.connect.core.Prefs
import com.fanix.connect.core.Sounds
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConvItem(
    val conv: String,
    val title: String,
    val last: String,
    val ts: Long,
    val unread: Int,
    val group: Boolean,
    val online: Boolean,
)

/** Messagerie : discussions privées et de groupe, fichiers, notes vocales, accusés de réception et de lecture. */
class MessageCenter(
    private val ctx: Context,
    private val cm: ConnectionManager,
    private val db: Db,
    private val prefs: Prefs,
    private val app: FanixApp,
) : PeerListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val me get() = prefs.deviceId

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    private class RxFile(val out: FileOutputStream, var got: Long, val size: Long, val peer: String)
    private val rx = ConcurrentHashMap<String, RxFile>()

    val mediaDir: File = File(ctx.filesDir, "media").apply { mkdirs() }

    private fun bump() { _version.update { it + 1 } }

    private fun setProgress(id: String, v: Float) {
        _progress.update { it + (id to v.coerceIn(0f, 1f)) }
    }

    private fun clearProgress(id: String) {
        _progress.update { it - id }
    }

    // ---------- Informations sur les discussions ----------

    fun convTitle(conv: String): String =
        if (conv.startsWith("G:")) (db.group(conv)?.name ?: "Groupe") else cm.nameOf(conv)

    private fun targetsOf(conv: String): List<String> =
        if (conv.startsWith("G:")) (db.group(conv)?.members ?: emptyList()).filter { it != me }
        else listOf(conv)

    fun overview(): List<ConvItem> {
        val rows = db.conversations().associateBy { it.conv }
        val out = ArrayList<ConvItem>()
        val seen = HashSet<String>()
        fun add(conv: String, group: Boolean) {
            val r = rows[conv]
            val last = when (r?.lastKind) {
                null -> ""
                "image" -> "📷 Photo"
                "video" -> "🎥 Vidéo"
                "voice" -> "🎤 Message vocal"
                "file" -> "📎 " + r.lastText
                else -> r.lastText
            }
            val online = if (group) {
                (db.group(conv)?.members ?: emptyList()).any { it != me && cm.isConnected(it) }
            } else {
                cm.isConnected(conv)
            }
            out.add(ConvItem(conv, convTitle(conv), last, r?.lastTs ?: 0L, r?.unread ?: 0, group, online))
            seen.add(conv)
        }
        cm.knownIds().forEach { add(it, false) }
        db.groups().forEach { add(it.id, true) }
        rows.keys.filter { it !in seen }.forEach { add(it, it.startsWith("G:")) }
        return out.sortedWith(compareByDescending<ConvItem> { it.ts }.thenBy { it.title.lowercase() })
    }

    // ---------- Envoi ----------

    fun sendText(conv: String, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val m = Msg(
            UUID.randomUUID().toString(), conv, me, System.currentTimeMillis(),
            "text", t, "", 0, 0, 0, true, false, true
        )
        db.insert(m)
        bump()
        scope.launch { deliver(m) }
    }

    fun sendFile(conv: String, uri: Uri, kind: String) {
        scope.launch {
            try {
                var name = "fichier"
                var size = 0L
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (ni >= 0) name = c.getString(ni) ?: name
                        if (si >= 0) size = c.getLong(si)
                    }
                }
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(60)
                val dir = File(mediaDir, "out").apply { mkdirs() }
                val f = File(dir, UUID.randomUUID().toString().take(8) + "_" + safe)
                ctx.contentResolver.openInputStream(uri)?.use { ins ->
                    FileOutputStream(f).use { outs -> ins.copyTo(outs) }
                } ?: return@launch
                sendLocalFile(conv, f, name, kind, 0L)
            } catch (e: Exception) {
                Journal.add("Envoi de fichier impossible : ${e.message}")
            }
        }
    }

    /** Envoie un fichier déjà présent sur le téléphone (ex. note vocale enregistrée). */
    fun sendLocalFile(conv: String, f: File, displayName: String, kind: String, durMs: Long) {
        scope.launch {
            val m = Msg(
                UUID.randomUUID().toString(), conv, me, System.currentTimeMillis(),
                kind, displayName.replace("|", " "), f.absolutePath, f.length(), durMs, 0, true, false, true
            )
            db.insert(m)
            bump()
            deliver(m)
        }
    }

    private fun deliver(m: Msg) {
        val targets = targetsOf(m.conv).filter { cm.isConnected(it) }
        var ok = false
        for (peer in targets) if (sendOne(peer, m)) ok = true
        if (ok) {
            db.setStatus(m.id, 1)
            bump()
        }
    }

    private fun sendGroupDef(peer: String, conv: String) {
        val g = db.group(conv) ?: return
        cm.sendCtrl(peer, "GRP|${g.id}|${g.members.joinToString(",")}|${g.name.replace("|", " ")}")
    }

    private fun sendOne(peer: String, m: Msg): Boolean {
        if (m.conv.startsWith("G:")) sendGroupDef(peer, m.conv)
        val c = if (m.conv.startsWith("G:")) m.conv else "P"
        return if (m.kind == "text") {
            cm.sendCtrl(peer, "MSG|${m.id}|$c|${m.ts}|text|${m.body}")
        } else {
            sendFileTo(peer, m, c)
        }
    }

    private fun sendFileTo(peer: String, m: Msg, c: String): Boolean {
        val f = File(m.path)
        if (!f.exists()) return false
        if (!cm.sendCtrl(peer, "FILE|${m.id}|$c|${m.ts}|${m.kind}|${f.length()}|${m.dur}|${m.body}")) return false
        val buf = ByteArray(32 * 1024)
        var sent = 0L
        val total = maxOf(1L, f.length())
        try {
            FileInputStream(f).use { ins ->
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    val bo = ByteArrayOutputStream(n + 48)
                    val d = DataOutputStream(bo)
                    d.writeUTF(m.id)
                    d.write(buf, 0, n)
                    d.flush()
                    if (!cm.send(peer, T_CHUNK, bo.toByteArray())) {
                        clearProgress(m.id)
                        return false
                    }
                    sent += n
                    setProgress(m.id, sent.toFloat() / total)
                }
            }
        } catch (e: Exception) {
            clearProgress(m.id)
            return false
        }
        clearProgress(m.id)
        return cm.sendCtrl(peer, "FILEEND|${m.id}")
    }

    // ---------- Groupes ----------

    fun createGroup(name: String, members: List<String>): String {
        val gid = "G:" + Crypto.randomHex(8)
        val all = (members + me).distinct()
        db.saveGroup(ChatGroup(gid, name.trim().ifEmpty { "Groupe" }.take(30), all))
        bump()
        scope.launch {
            for (p in all) if (p != me && cm.isConnected(p)) sendGroupDef(p, gid)
        }
        return gid
    }

    fun deleteConv(conv: String) {
        scope.launch {
            db.deleteConv(conv)
            bump()
        }
    }

    // ---------- Lecture ----------

    fun markRead(conv: String) {
        scope.launch {
            val list = db.markReadConv(conv)
            if (list.isNotEmpty()) {
                bump()
                list.groupBy({ it.second }, { it.first }).forEach { (sender, ids) ->
                    cm.sendCtrl(sender, "RCPT|R|" + ids.joinToString(","))
                }
            }
            Notifier.cancel(ctx, conv.hashCode())
        }
    }

    // ---------- Réception ----------

    override fun onPeerUp(peerId: String) {
        scope.launch {
            try {
                for (m in db.resendable()) {
                    val targets = targetsOf(m.conv)
                    if (peerId in targets && sendOne(peerId, m)) {
                        db.setStatus(m.id, 1)
                    }
                }
                bump()
            } catch (e: Exception) {
                Journal.add("Renvoi des messages en attente impossible : ${e.message}")
            }
        }
    }

    override fun onPeerDown(peerId: String) {
        val gone = rx.filter { it.value.peer == peerId }.keys
        for (id in gone) {
            rx.remove(id)?.let { try { it.out.close() } catch (_: Exception) {} }
            clearProgress(id)
        }
        bump()
    }

    override fun onFrame(peerId: String, type: Int, body: ByteArray) {
        try {
            when (type) {
                T_CTRL -> onCtrl(peerId, String(body, Charsets.UTF_8))
                T_CHUNK -> onChunk(body)
            }
        } catch (e: Exception) {
            Journal.add("Message illisible : ${e.message}")
        }
    }

    private fun onCtrl(peer: String, text: String) {
        when (text.substringBefore('|')) {
            "MSG" -> {
                val p = text.split("|", limit = 6)
                if (p.size < 6) return
                val conv = if (p[2] == "P") peer else p[2]
                val m = Msg(p[1], conv, peer, p[3].toLongOrNull() ?: System.currentTimeMillis(),
                    "text", p[5], "", 0, 0, 0, false, true, true)
                if (db.insert(m)) {
                    bump()
                    incoming(m)
                }
                cm.sendCtrl(peer, "RCPT|D|${p[1]}")
            }
            "GRP" -> {
                val p = text.split("|", limit = 4)
                if (p.size < 4) return
                val members = p[2].split(",").filter { it.length == 32 }
                if (p[1].startsWith("G:") && members.isNotEmpty()) {
                    db.saveGroup(ChatGroup(p[1], p[3].take(30), members))
                    bump()
                }
            }
            "FILE" -> {
                val p = text.split("|", limit = 8)
                if (p.size < 8) return
                val id = p[1]
                val conv = if (p[2] == "P") peer else p[2]
                val kind = p[4]
                val size = p[5].toLongOrNull() ?: 0L
                val dur = p[6].toLongOrNull() ?: 0L
                val name = p[7]
                val existing = db.get(id)
                if (existing != null && existing.done) {
                    cm.sendCtrl(peer, "RCPT|D|$id")
                    return
                }
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(60)
                val dir = File(mediaDir, "in").apply { mkdirs() }
                val f = File(dir, id.take(8) + "_" + safe)
                rx.remove(id)?.let { try { it.out.close() } catch (_: Exception) {} }
                rx[id] = RxFile(FileOutputStream(f), 0L, size, peer)
                if (existing == null) {
                    db.insert(Msg(id, conv, peer, p[3].toLongOrNull() ?: System.currentTimeMillis(),
                        kind, name, f.absolutePath, size, dur, 0, false, true, false))
                } else {
                    db.restartFile(id, f.absolutePath)
                }
                setProgress(id, 0f)
                bump()
            }
            "FILEEND" -> {
                val id = text.substringAfter('|')
                val r = rx.remove(id) ?: return
                try { r.out.close() } catch (_: Exception) {}
                clearProgress(id)
                db.setDone(id)
                bump()
                db.get(id)?.let { incoming(it) }
                cm.sendCtrl(peer, "RCPT|D|$id")
            }
            "RCPT" -> {
                val p = text.split("|", limit = 3)
                if (p.size < 3) return
                val st = if (p[1] == "R") 3 else 2
                p[2].split(",").forEach { if (it.isNotEmpty()) db.setStatus(it, st) }
                bump()
            }
        }
    }

    private fun onChunk(body: ByteArray) {
        val d = DataInputStream(ByteArrayInputStream(body))
        val id = d.readUTF()
        val r = rx[id] ?: return
        val data = d.readBytes()
        r.out.write(data)
        r.got += data.size
        setProgress(id, r.got.toFloat() / maxOf(1L, r.size))
    }

    private fun incoming(m: Msg) {
        if (prefs.sounds.value) Sounds.message()
        val viewing = app.uiVisible && app.activeConv.value == m.conv
        if (viewing) {
            markRead(m.conv)
            return
        }
        if (!prefs.notifications.value) return
        val who = cm.nameOf(m.sender)
        val title = if (m.conv.startsWith("G:")) convTitle(m.conv) + " · " + who else who
        val text = when (m.kind) {
            "text" -> m.body
            "image" -> "📷 Photo"
            "video" -> "🎥 Vidéo"
            "voice" -> "🎤 Message vocal"
            else -> "📎 " + m.body
        }
        Notifier.message(ctx, m.conv, title, text)
    }
}
