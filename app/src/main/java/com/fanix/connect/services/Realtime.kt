package com.fanix.connect.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioManager
import com.fanix.connect.core.Crypto
import com.fanix.connect.core.Journal
import com.fanix.connect.core.Notifier
import com.fanix.connect.core.Prefs
import com.fanix.connect.core.Sounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class CallPhase { IDLE, OUT, IN, ACTIVE }

data class CallState(
    val phase: CallPhase = CallPhase.IDLE,
    val peerId: String = "",
    val video: Boolean = false,
    val callId: String = "",
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val startedAt: Long = 0L,
)

/** Appels audio et vidéo, et talkie-walkie. */
class CallCenter(
    private val ctx: Context,
    private val cm: ConnectionManager,
    @Suppress("unused") private val prefs: Prefs,
) : PeerListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audio = AudioEngine(ctx)
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()
    private var timeoutJob: Job? = null

    private val _call = MutableStateFlow(CallState())
    val call: StateFlow<CallState> = _call.asStateFlow()

    private val _video = MutableStateFlow<Bitmap?>(null)
    val remoteVideo: StateFlow<Bitmap?> = _video.asStateFlow()

    private val _talking = MutableStateFlow(false)
    val talking: StateFlow<Boolean> = _talking.asStateFlow()

    private val _talker = MutableStateFlow<String?>(null)
    val talker: StateFlow<String?> = _talker.asStateFlow()
    @Volatile private var lastTalk = 0L

    init {
        scope.launch {
            while (true) {
                delay(400)
                if (_talker.value != null && System.currentTimeMillis() - lastTalk > 900) _talker.value = null
            }
        }
    }

    // ---------- Appels ----------

    fun startCall(peerId: String, video: Boolean): Boolean {
        var id = ""
        synchronized(lock) {
            if (_call.value.phase != CallPhase.IDLE) return false
            if (!cm.isConnected(peerId)) return false
            id = Crypto.randomHex(6)
            _call.value = CallState(CallPhase.OUT, peerId, video, id)
        }
        stopTalk()
        Journal.add("Appel ${if (video) "vidéo" else "audio"} vers ${cm.nameOf(peerId)}")
        scope.launch { cm.sendCtrl(peerId, "CALL|INVITE|$id|${if (video) 1 else 0}") }
        armTimeout(45_000)
        return true
    }

    fun accept() {
        val st = _call.value
        if (st.phase != CallPhase.IN) return
        scope.launch {
            cm.sendCtrl(st.peerId, "CALL|ACCEPT|${st.callId}")
            activate()
        }
    }

    fun reject() {
        val st = _call.value
        if (st.phase != CallPhase.IN) return
        scope.launch { cm.sendCtrl(st.peerId, "CALL|REJECT|${st.callId}") }
        endLocal("appel refusé")
    }

    fun hangup() {
        val st = _call.value
        if (st.phase == CallPhase.IDLE) return
        scope.launch { cm.sendCtrl(st.peerId, "CALL|END|${st.callId}") }
        endLocal("appel terminé")
    }

    fun toggleMute() {
        val s = _call.value
        _call.value = s.copy(muted = !s.muted)
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val s = _call.value
        val on = !s.speaker
        try { am.isSpeakerphoneOn = on } catch (_: Exception) {}
        _call.value = s.copy(speaker = on)
    }

    private fun armTimeout(ms: Long) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(ms)
            val s = _call.value
            if (s.phase == CallPhase.OUT || s.phase == CallPhase.IN) {
                if (s.phase == CallPhase.OUT) cm.sendCtrl(s.peerId, "CALL|END|${s.callId}")
                endLocal("pas de réponse")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun activate() {
        timeoutJob?.cancel()
        Sounds.stopRing(ctx)
        Notifier.cancel(ctx, Notifier.ID_CALL)
        val st = _call.value
        if (st.phase == CallPhase.IDLE) return
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isSpeakerphoneOn = st.video
        } catch (_: Exception) {}
        _call.value = st.copy(phase = CallPhase.ACTIVE, speaker = st.video, startedAt = System.currentTimeMillis())
        Journal.add("Appel en cours avec ${cm.nameOf(st.peerId)}")
        val started = audio.startCapture(true) { pcm ->
            val s = _call.value
            if (s.phase == CallPhase.ACTIVE && !s.muted) cm.send(s.peerId, T_AUDIO, byteArrayOf(0) + pcm)
        }
        if (!started) Journal.add("Micro indisponible : l'autre personne ne vous entendra pas")
    }

    @Suppress("DEPRECATION")
    private fun endLocal(reason: String) {
        timeoutJob?.cancel()
        Sounds.stopRing(ctx)
        Notifier.cancel(ctx, Notifier.ID_CALL)
        audio.stopCapture()
        audio.stopPlayback()
        try {
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
        _video.value = null
        _talking.value = false
        _call.value = CallState()
        Journal.add("Appel : $reason")
    }

    // ---------- Talkie-walkie ----------

    fun startTalk(): Boolean {
        if (_call.value.phase != CallPhase.IDLE) return false
        if (cm.connectedIds().isEmpty()) return false
        val ok = audio.startCapture(false) { pcm ->
            for (id in cm.connectedIds()) cm.send(id, T_AUDIO, byteArrayOf(1) + pcm)
        }
        _talking.value = ok
        return ok
    }

    fun stopTalk() {
        if (_talking.value) {
            _talking.value = false
            if (_call.value.phase == CallPhase.IDLE) audio.stopCapture()
        }
    }

    // ---------- Vidéo ----------

    fun sendVideoFrame(jpeg: ByteArray, rotation: Int) {
        val st = _call.value
        if (st.phase != CallPhase.ACTIVE || !st.video) return
        val head = byteArrayOf((rotation shr 8).toByte(), rotation.toByte())
        cm.send(st.peerId, T_VIDEO, head + jpeg)
    }

    // ---------- Réception ----------

    override fun onPeerDown(peerId: String) {
        val s = _call.value
        if (s.phase != CallPhase.IDLE && s.peerId == peerId) endLocal("liaison perdue")
    }

    override fun onFrame(peerId: String, type: Int, body: ByteArray) {
        when (type) {
            T_CTRL -> {
                val t = String(body, Charsets.UTF_8)
                if (!t.startsWith("CALL|")) return
                val p = t.split("|")
                if (p.size < 3) return
                handleCall(peerId, p)
            }
            T_AUDIO -> handleAudio(peerId, body)
            T_VIDEO -> handleVideo(peerId, body)
        }
    }

    private fun matches(peer: String, id: String): Boolean {
        val s = _call.value
        return s.phase != CallPhase.IDLE && s.peerId == peer && s.callId == id
    }

    private fun handleCall(peer: String, p: List<String>) {
        val id = p[2]
        when (p[1]) {
            "INVITE" -> {
                val video = p.getOrNull(3) == "1"
                var busy = false
                synchronized(lock) {
                    if (_call.value.phase != CallPhase.IDLE) busy = true
                    else _call.value = CallState(CallPhase.IN, peer, video, id)
                }
                if (busy) {
                    cm.sendCtrl(peer, "CALL|BUSY|$id")
                    return
                }
                stopTalk()
                Journal.add("Appel entrant de ${cm.nameOf(peer)}")
                Sounds.startRing(ctx)
                Notifier.incomingCall(ctx, cm.nameOf(peer), video)
                armTimeout(45_000)
            }
            "ACCEPT" -> {
                val s = _call.value
                if (s.phase == CallPhase.OUT && matches(peer, id)) activate()
            }
            "REJECT", "BUSY" -> if (matches(peer, id)) endLocal("l'autre téléphone a refusé ou est occupé")
            "END" -> if (matches(peer, id)) endLocal("terminé par l'autre téléphone")
        }
    }

    private fun handleAudio(peer: String, body: ByteArray) {
        if (body.size < 2) return
        val pcm = body.copyOfRange(1, body.size)
        when (body[0].toInt()) {
            0 -> {
                val st = _call.value
                if (st.phase == CallPhase.ACTIVE && st.peerId == peer) audio.play(pcm, true)
            }
            1 -> if (_call.value.phase == CallPhase.IDLE) {
                audio.play(pcm, false)
                lastTalk = System.currentTimeMillis()
                _talker.value = cm.nameOf(peer)
            }
        }
    }

    private fun handleVideo(peer: String, body: ByteArray) {
        val st = _call.value
        if (st.phase != CallPhase.ACTIVE || !st.video || st.peerId != peer || body.size < 3) return
        val rot = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
        val bmp = BitmapFactory.decodeByteArray(body, 2, body.size - 2) ?: return
        _video.value = if (rot != 0) {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        } else {
            bmp
        }
    }
}

data class AlertInfo(val id: String, val fromId: String, val fromName: String, val text: String, val ts: Long)

/** Alerte famille : fait sonner tous les téléphones connectés jusqu'à ce que quelqu'un confirme. */
class AlertCenter(
    private val ctx: Context,
    private val cm: ConnectionManager,
    @Suppress("unused") private val prefs: Prefs,
) : PeerListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoStop: Job? = null

    private val _incoming = MutableStateFlow<AlertInfo?>(null)
    val incoming: StateFlow<AlertInfo?> = _incoming.asStateFlow()

    private val _sentId = MutableStateFlow<String?>(null)
    val sentId: StateFlow<String?> = _sentId.asStateFlow()

    private val _acks = MutableStateFlow<List<String>>(emptyList())
    val acks: StateFlow<List<String>> = _acks.asStateFlow()

    private val _sentTo = MutableStateFlow(0)
    val sentTo: StateFlow<Int> = _sentTo.asStateFlow()

    /** @return le nombre de téléphones prévenus. */
    fun send(text: String): Int {
        val ids = cm.connectedIds()
        val id = Crypto.randomHex(6)
        _sentId.value = id
        _acks.value = emptyList()
        _sentTo.value = ids.size
        val clean = text.replace("|", " ").trim().ifEmpty { "Alerte !" }.take(80)
        Journal.add("Alerte famille envoyée à ${ids.size} téléphone(s)")
        scope.launch { ids.forEach { cm.sendCtrl(it, "ALRT|$id|$clean") } }
        return ids.size
    }

    fun dismiss() {
        val a = _incoming.value ?: return
        Sounds.stopAlarm(ctx)
        Notifier.cancel(ctx, Notifier.ID_ALERT)
        autoStop?.cancel()
        _incoming.value = null
        scope.launch { cm.sendCtrl(a.fromId, "ALRTACK|${a.id}") }
    }

    override fun onFrame(peerId: String, type: Int, body: ByteArray) {
        if (type != T_CTRL) return
        val t = String(body, Charsets.UTF_8)
        when {
            t.startsWith("ALRT|") -> {
                val p = t.split("|", limit = 3)
                if (p.size < 3) return
                val name = cm.nameOf(peerId)
                _incoming.value = AlertInfo(p[1], peerId, name, p[2], System.currentTimeMillis())
                Journal.add("ALERTE reçue de $name")
                Sounds.startAlarm(ctx)
                Notifier.alert(ctx, "🚨 ALERTE de $name", p[2])
                autoStop?.cancel()
                autoStop = scope.launch {
                    delay(120_000)
                    Sounds.stopAlarm(ctx)
                }
            }
            t.startsWith("ALRTACK|") -> {
                val id = t.substringAfter('|')
                if (id == _sentId.value) {
                    val n = cm.nameOf(peerId)
                    if (n !in _acks.value) _acks.value = _acks.value + n
                }
            }
        }
    }
}
