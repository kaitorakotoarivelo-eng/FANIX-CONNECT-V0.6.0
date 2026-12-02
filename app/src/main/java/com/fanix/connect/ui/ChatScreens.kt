package com.fanix.connect.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanix.connect.FanixApp
import com.fanix.connect.core.Msg
import com.fanix.connect.services.ConvItem
import com.fanix.connect.services.LinkState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ───────────────────────── Liste des discussions ─────────────────────────

@Composable
fun ChatsScreen(app: FanixApp, onOpen: (String) -> Unit) {
    val fx = LocalFx.current
    val version by app.messages.version.collectAsState()
    val devices by app.manager.devices.collectAsState()
    val rows by produceState(emptyList<ConvItem>(), version, devices) {
        value = withContext(Dispatchers.IO) { app.messages.overview() }
    }
    var showNew by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Discussions"), color = fx.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(tr("Privées et de groupe, sans Internet"), color = fx.sub, fontSize = 13.sp)
            }
            Button(
                onClick = { showNew = true },
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF00222A))
            ) { Text(tr("+ Groupe")) }
        }
        Spacer(Modifier.height(12.dp))
        if (rows.isEmpty()) {
            FxCard {
                Text(tr("Aucune discussion"), color = fx.text, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    tr("Les téléphones détectés apparaîtront ici. Touchez-en un pour écrire."),
                    color = fx.sub, fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows, key = { it.conv }) { r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(fx.card)
                            .clickable { onOpen(r.conv) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Cyan.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (r.group) "👥" else r.title.take(1).uppercase(),
                                color = Cyan, fontWeight = FontWeight.Bold, fontSize = 18.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlowDot(if (r.online) Green else Red, dot = 4.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(r.title, color = fx.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            }
                            Text(
                                if (r.last.isEmpty()) tr("Aucun message") else r.last,
                                color = fx.sub, fontSize = 13.sp, maxLines = 1
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (r.ts > 0) Text(timeFmt.format(Date(r.ts)), color = fx.sub, fontSize = 11.sp)
                            if (r.unread > 0) {
                                Box(
                                    Modifier.padding(top = 4.dp).clip(CircleShape).background(Cyan)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) { Text(r.unread.toString(), color = Color(0xFF00222A), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        val known = remember(devices) { devices }
        val chosen = remember { mutableStateListOf<String>() }
        var gname by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text(tr("Nouveau groupe")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = gname, onValueChange = { gname = it.take(30) },
                        label = { Text(tr("Nom du groupe")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (known.isEmpty()) Text(tr("Aucun téléphone connu pour l'instant."), fontSize = 13.sp)
                    known.forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = d.id in chosen,
                                onCheckedChange = { on -> if (on) chosen.add(d.id) else chosen.remove(d.id) }
                            )
                            Text(d.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = gname.isNotBlank() && chosen.isNotEmpty(),
                    onClick = {
                        val gid = app.messages.createGroup(gname, chosen.toList())
                        showNew = false
                        onOpen(gid)
                    }
                ) { Text(tr("Créer")) }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text(tr("Annuler")) } }
        )
    }
}

// ───────────────────────── Une discussion ─────────────────────────

@Composable
fun ChatScreen(app: FanixApp, conv: String, onBack: () -> Unit) {
    val fx = LocalFx.current
    val ctx = LocalContext.current
    val version by app.messages.version.collectAsState()
    val progress by app.messages.progress.collectAsState()
    val devices by app.manager.devices.collectAsState()
    val msgs by produceState(emptyList<Msg>(), version, conv) {
        value = withContext(Dispatchers.IO) { app.db.messages(conv) }
    }
    val isGroup = conv.startsWith("G:")
    val title = remember(conv, devices, version) { app.messages.convTitle(conv) }
    val online = if (isGroup) true else devices.any { it.id == conv && it.state == LinkState.CONNECTED }
    val listState = rememberLazyListState()
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var attach by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val rec = remember { VoiceRecorder(ctx) }
    val askMic = rememberPerm(Manifest.permission.RECORD_AUDIO)
    val askCam = rememberPerm(Manifest.permission.CAMERA)

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) app.messages.sendFile(conv, uri, "image")
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) app.messages.sendFile(conv, uri, "video")
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) app.messages.sendFile(conv, uri, "file")
    }

    BackHandler { onBack() }
    DisposableEffect(conv) {
        app.activeConv.value = conv
        onDispose { if (app.activeConv.value == conv) app.activeConv.value = null }
    }
    LaunchedEffect(msgs.size, conv) {
        app.messages.markRead(conv)
        if (msgs.isNotEmpty()) listState.scrollToItem(msgs.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(fx.card).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("←", color = Cyan, fontSize = 22.sp) }
            Column(Modifier.weight(1f)) {
                Text(title, color = fx.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlowDot(if (online) Green else Red, dot = 4.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isGroup) tr("Groupe") else if (online) tr("Connecté") else tr("Hors ligne · les messages partiront à la reconnexion"),
                        color = fx.sub, fontSize = 11.sp, maxLines = 1
                    )
                }
            }
            if (!isGroup) {
                TextButton(enabled = online, onClick = {
                    askMic { app.calls.startCall(conv, false) }
                }) { Text("📞", fontSize = 20.sp) }
                TextButton(enabled = online, onClick = {
                    askMic { askCam { app.calls.startCall(conv, true) } }
                }) { Text("🎥", fontSize = 20.sp) }
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = fx.text, fontSize = 22.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Effacer la discussion")) },
                        onClick = {
                            menu = false
                            app.messages.deleteConv(conv)
                            if (isGroup) onBack()
                        }
                    )
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(msgs, key = { it.id }) { m -> Bubble(app, m, progress[m.id]) }
        }

        Row(
            Modifier.fillMaxWidth().background(fx.card).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                TextButton(onClick = { attach = true }) { Text("📎", fontSize = 22.sp) }
                DropdownMenu(expanded = attach, onDismissRequest = { attach = false }) {
                    DropdownMenuItem(text = { Text("📷  " + tr("Photo")) }, onClick = { attach = false; pickImage.launch("image/*") })
                    DropdownMenuItem(text = { Text("🎥  " + tr("Vidéo")) }, onClick = { attach = false; pickVideo.launch("video/*") })
                    DropdownMenuItem(text = { Text("📄  " + tr("Fichier")) }, onClick = { attach = false; pickFile.launch("*/*") })
                }
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                placeholder = { Text(if (recording) tr("Enregistrement… relâchez pour envoyer") else tr("Message")) },
                maxLines = 4, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            if (text.isNotBlank()) {
                IconButton(onClick = {
                    app.messages.sendText(conv, text)
                    text = ""
                }) { Icon(Icons.Filled.Send, contentDescription = tr("Envoyer"), tint = Cyan) }
            } else {
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (recording) Red else Cyan.copy(alpha = 0.2f))
                        .pointerInput(conv) {
                            detectTapGestures(onPress = {
                                if (!hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) {
                                    askMic { }
                                } else if (rec.start()) {
                                    recording = true
                                    tryAwaitRelease()
                                    recording = false
                                    val r = rec.stop()
                                    if (r != null) app.messages.sendLocalFile(conv, r.first, "Message vocal", "voice", r.second)
                                }
                            })
                        },
                    contentAlignment = Alignment.Center
                ) { Text("🎤", fontSize = 22.sp) }
            }
        }
    }
}

private val bubbleTime = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
private fun Bubble(app: FanixApp, m: Msg, progress: Float?) {
    val fx = LocalFx.current
    val ctx = LocalContext.current
    val mine = m.mine
    val bg = if (mine) Color(0xFF0E7490) else fx.card
    val tc = if (mine) Color.White else fx.text
    val sub = if (mine) Color(0xFFBFEFFB) else fx.sub
    val canOpen = mine || m.done

    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(16.dp)).background(bg).padding(10.dp)
        ) {
            if (!mine && m.conv.startsWith("G:")) {
                Text(app.manager.nameOf(m.sender), color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            when (m.kind) {
                "text" -> Text(m.body, color = tc, fontSize = 15.sp)
                "image" -> {
                    val bmp by produceState<ImageBitmap?>(null, m.path, m.done) {
                        value = if (canOpen) withContext(Dispatchers.IO) { decodeSampled(m.path, 640)?.asImageBitmap() } else null
                    }
                    val b = bmp
                    if (b != null) {
                        Image(
                            bitmap = b, contentDescription = null, contentScale = ContentScale.FillWidth,
                            modifier = Modifier.width(220.dp).clip(RoundedCornerShape(10.dp)).clickable { openFile(ctx, m.path) }
                        )
                    } else {
                        Text("📷 " + m.body, color = tc, fontSize = 14.sp)
                    }
                }
                "voice" -> {
                    val playing by VoicePlayer.playing.collectAsState()
                    val on = playing == m.id
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                                .clickable(enabled = canOpen) { VoicePlayer.toggle(m.id, m.path) },
                            contentAlignment = Alignment.Center
                        ) { Text(if (on) "⏹" else "▶", color = tc, fontSize = 16.sp) }
                        Spacer(Modifier.width(10.dp))
                        Text(tr("Message vocal") + " · " + fmtDur(m.dur), color = tc, fontSize = 14.sp)
                    }
                }
                else -> {
                    Row(
                        Modifier.clickable(enabled = canOpen) { openFile(ctx, m.path) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (m.kind == "video") "🎥" else "📄", fontSize = 26.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(m.body, color = tc, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                            Text(fmtSize(m.size), color = sub, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
            } else if (!mine && !m.done) {
                Text(tr("Transfert interrompu"), color = Orange, fontSize = 11.sp)
            }
            Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(bubbleTime.format(Date(m.ts)), color = sub, fontSize = 10.sp)
                if (mine) {
                    val tick = when (m.status) {
                        0 -> "  🕓"
                        1 -> "  ✓"
                        else -> "  ✓✓"
                    }
                    Text(tick, color = if (m.status >= 3) Color(0xFF7CF3FF) else sub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
