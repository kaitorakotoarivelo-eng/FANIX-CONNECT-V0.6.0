package com.fanix.connect.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanix.connect.FanixApp
import com.fanix.connect.services.CallPhase
import com.fanix.connect.services.CallState
import com.fanix.connect.services.AlertInfo
import kotlinx.coroutines.delay

@Composable
private fun RoundBtn(label: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier.size(70.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
    ) { Text(label, fontSize = 26.sp) }
}

/** Écran d'appel (sortant, entrant ou en cours), audio ou vidéo. */
@Composable
fun CallOverlay(app: FanixApp, st: CallState) {
    val ctx = LocalContext.current
    val name = app.manager.nameOf(st.peerId)
    val askMic = rememberPerm(Manifest.permission.RECORD_AUDIO)
    val askCam = rememberPerm(Manifest.permission.CAMERA)
    val rv by app.calls.remoteVideo.collectAsState()
    var secs by remember { mutableIntStateOf(0) }

    LaunchedEffect(st.phase, st.startedAt) {
        while (st.phase == CallPhase.ACTIVE) {
            secs = ((System.currentTimeMillis() - st.startedAt) / 1000).toInt()
            delay(1000)
        }
    }
    BackHandler { }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1A33), Color(0xFF05080F))))) {
        if (st.phase == CallPhase.ACTIVE && st.video) {
            val b = rv
            if (b != null) {
                Image(b.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            if (hasPerm(ctx, Manifest.permission.CAMERA)) {
                LocalCamera(
                    Modifier.align(Alignment.TopEnd).padding(16.dp).size(110.dp, 150.dp).clip(RoundedCornerShape(14.dp))
                ) { jpeg, rot -> app.calls.sendVideoFrame(jpeg, rot) }
            }
        }

        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                when (st.phase) {
                    CallPhase.OUT -> tr("Appel en cours…")
                    CallPhase.IN -> if (st.video) tr("Appel vidéo entrant") else tr("Appel audio entrant")
                    else -> String.format("%d:%02d", secs / 60, secs % 60)
                },
                color = Color(0xFFB8C7E0), fontSize = 16.sp
            )
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 56.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (st.phase) {
                CallPhase.IN -> {
                    RoundBtn("✖", Red) { app.calls.reject() }
                    RoundBtn("📞", Green) {
                        askMic { if (st.video) askCam { app.calls.accept() } else app.calls.accept() }
                    }
                }
                CallPhase.OUT -> RoundBtn("✖", Red) { app.calls.hangup() }
                else -> {
                    RoundBtn(if (st.muted) "🔇" else "🎤", if (st.muted) Orange else Color(0xFF334155)) { app.calls.toggleMute() }
                    RoundBtn("✖", Red) { app.calls.hangup() }
                    RoundBtn(if (st.speaker) "🔊" else "🔈", if (st.speaker) Cyan else Color(0xFF334155)) { app.calls.toggleSpeaker() }
                }
            }
        }
    }
}

/** Alerte famille reçue : plein écran, alarme sonore jusqu'à confirmation. */
@Composable
fun AlertOverlay(app: FanixApp, a: AlertInfo) {
    BackHandler { }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFB91C1C), Color(0xFF450A0A)))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🚨", fontSize = 72.sp)
            Spacer(Modifier.height(12.dp))
            Text(tr("ALERTE FAMILLE"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(tr("de") + " " + a.fromName, color = Color(0xFFFECACA), fontSize = 18.sp)
            Spacer(Modifier.height(16.dp))
            Text(a.text, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(40.dp))
            Button(
                onClick = { app.alerts.dismiss() },
                modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF7F1D1D))
            ) { Text(tr("J'ai vu · arrêter l'alarme"), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
