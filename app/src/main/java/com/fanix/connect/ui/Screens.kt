package com.fanix.connect.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanix.connect.FanixApp
import com.fanix.connect.core.Journal
import com.fanix.connect.core.NetState
import com.fanix.connect.services.CallPhase
import com.fanix.connect.services.Device
import com.fanix.connect.services.FanixService
import com.fanix.connect.services.LinkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val BtnText = Color(0xFF00222A)

@Composable
private fun cyanButtons() = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = BtnText)

// ───────────────────────── Racine : 5 zones ─────────────────────────

@Composable
fun FanixRoot(app: FanixApp) {
    val fx = LocalFx.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openConv by rememberSaveable { mutableStateOf<String?>(null) }
    val devices by app.manager.devices.collectAsState()
    val net by app.manager.net.collectAsState()
    val scanning by app.manager.scanning.collectAsState()
    val call by app.calls.call.collectAsState()
    val alert by app.alerts.incoming.collectAsState()
    val req by app.openRequest.collectAsState()
    val version by app.messages.version.collectAsState()
    val unread by produceState(0, version) {
        value = withContext(Dispatchers.IO) { app.db.unreadTotal() }
    }

    LaunchedEffect(req) {
        val r = req
        if (r != null) {
            tab = 1
            openConv = r
            app.openRequest.value = null
        }
    }

    val labels = listOf(tr("Accueil"), tr("Discussions"), tr("Appareils"), tr("Réseau"), tr("Réglages"))
    val icons = listOf(Icons.Filled.Home, Icons.Filled.Email, Icons.Filled.Phone, Icons.Filled.Info, Icons.Filled.Refresh)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(fx.bgTop, fx.bgBottom)))) {
        val conv = openConv
        if (conv != null) {
            ChatScreen(app, conv) { openConv = null }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = fx.card) {
                        labels.forEachIndexed { i, label ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = {
                                    if (i == 4) {
                                        Text("⚙", fontSize = 22.sp, color = if (tab == i) Cyan else fx.sub)
                                    } else if (i == 1 && unread > 0) {
                                        BadgedBox(badge = { Badge { Text(unread.toString()) } }) {
                                            Icon(icons[i], contentDescription = label)
                                        }
                                    } else {
                                        Icon(icons[i], contentDescription = label)
                                    }
                                },
                                label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Cyan, selectedTextColor = Cyan,
                                    indicatorColor = Cyan.copy(alpha = 0.16f),
                                    unselectedIconColor = fx.sub, unselectedTextColor = fx.sub,
                                )
                            )
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    Crossfade(targetState = tab, label = "tab") { t ->
                        when (t) {
                            0 -> Dashboard(app, devices, net, scanning)
                            1 -> ChatsScreen(app) { openConv = it }
                            2 -> DevicesScreen(app, devices, scanning) { openConv = it; }
                            3 -> NetworkScreen(app, devices, net, scanning)
                            else -> SettingsScreen(app)
                        }
                    }
                }
            }
        }
        if (call.phase != CallPhase.IDLE) CallOverlay(app, call)
        alert?.let { AlertOverlay(app, it) }
    }
}

// ───────────────────────── A. Tableau de bord ─────────────────────────

@Composable
private fun Dashboard(app: FanixApp, devices: List<Device>, net: NetState, scanning: Boolean) {
    val fx = LocalFx.current
    val ctx = LocalContext.current
    val connected = devices.count { it.state == LinkState.CONNECTED }
    val detected = devices.count { it.visible || it.state == LinkState.CONNECTED }
    val talking by app.calls.talking.collectAsState()
    val talker by app.calls.talker.collectAsState()
    val acks by app.alerts.acks.collectAsState()
    val sentId by app.alerts.sentId.collectAsState()
    val sentTo by app.alerts.sentTo.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var alertText by remember { mutableStateOf("") }
    var micOk by remember { mutableStateOf(hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) }
    val askMic = rememberPerm(Manifest.permission.RECORD_AUDIO)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FanixLogo(54.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("FANIX CONNECT", color = fx.text, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(tr("Connexion locale entre téléphones"), color = fx.sub, fontSize = 13.sp)
            }
        }

        FxCard {
            val (col, title, sub) = when {
                connected > 0 -> Triple(Green, tr("%d appareil(s) connecté(s)").format(connected), tr("Liaison vérifiée en temps réel"))
                scanning -> Triple(Cyan, tr("Recherche en cours…"), tr("À l'écoute des autres téléphones"))
                else -> Triple(Red, tr("Aucun appareil connecté"), tr("Ouvrez FANIX CONNECT sur un autre téléphone"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlowDot(col, pulse = connected == 0 && scanning, dot = 14.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, color = fx.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(sub, color = fx.sub, fontSize = 13.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(tr("Wi-Fi"), if (net.wifi) tr("Connecté") else tr("Hors ligne"), if (net.wifi) Green else Red, Modifier.weight(1f))
            StatTile(tr("Réseau local"), if (net.localOk) tr("Prêt") else tr("Indisponible"), if (net.localOk) Green else Red, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(tr("Téléphones détectés"), detected.toString(), Cyan, Modifier.weight(1f))
            StatTile(tr("Téléphones connectés"), connected.toString(), if (connected > 0) Green else Red, Modifier.weight(1f))
        }

        FxCard {
            Text(tr("Alerte famille"), color = fx.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("Fait sonner tous les téléphones connectés"), color = fx.sub, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { confirm = true },
                enabled = connected > 0,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White)
            ) { Text("🚨  " + tr("Envoyer l'alerte"), fontWeight = FontWeight.Bold) }
            if (sentId != null) {
                Spacer(Modifier.height(8.dp))
                Text(tr("Alerte envoyée à %d téléphone(s)").format(sentTo), color = fx.sub, fontSize = 12.sp)
                if (acks.isNotEmpty()) Text(tr("Vu par :") + " " + acks.joinToString(", "), color = Green, fontSize = 12.sp)
            }
        }

        FxCard {
            Text(tr("Talkie-walkie"), color = fx.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("Maintenez le bouton et parlez : tous les téléphones connectés vous entendent"), color = fx.sub, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            if (!micOk) {
                Button(
                    onClick = { askMic { micOk = hasPerm(ctx, Manifest.permission.RECORD_AUDIO) } },
                    colors = cyanButtons()
                ) { Text(tr("Autoriser le micro")) }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (talking) Green else Cyan.copy(alpha = 0.18f))
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                app.calls.startTalk()
                                tryAwaitRelease()
                                app.calls.stopTalk()
                            })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (talking) "🎙  " + tr("Vous parlez…") else "🎙  " + tr("Maintenez pour parler"),
                        color = if (talking) Color.White else Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            talker?.let {
                Spacer(Modifier.height(8.dp))
                Text("🔊 " + it + " " + tr("parle…"), color = Green, fontWeight = FontWeight.SemiBold)
            }
        }

        FxCard {
            Text(
                if (net.internet) tr("Internet est disponible, mais FANIX CONNECT n'en a pas besoin.")
                else tr("Pas d'Internet sur ce Wi-Fi : FANIX CONNECT fonctionne quand même."),
                color = fx.sub, fontSize = 13.sp
            )
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("Envoyer l'alerte famille ?")) },
            text = {
                Column {
                    Text(tr("Tous les téléphones connectés sonneront très fort jusqu'à ce que quelqu'un confirme."))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = alertText, onValueChange = { alertText = it.take(80) },
                        placeholder = { Text(tr("Besoin d'aide !")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.alerts.send(alertText.ifBlank { "Besoin d'aide !" })
                    alertText = ""
                    confirm = false
                }) { Text(tr("Envoyer"), color = Red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Annuler")) } }
        )
    }
}

// ───────────────────────── B + C. Appareils et recherche ─────────────────────────

@Composable
private fun DevicesScreen(app: FanixApp, devices: List<Device>, scanning: Boolean, onChat: (String) -> Unit) {
    val fx = LocalFx.current
    val scanBusy by app.manager.scanBusy.collectAsState()
    val found = devices.filter { it.visible || it.state == LinkState.CONNECTED }
    val askMic = rememberPerm(Manifest.permission.RECORD_AUDIO)
    val askCam = rememberPerm(Manifest.permission.CAMERA)
    val askDirect = rememberPerm(
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.NEARBY_WIFI_DEVICES
        else Manifest.permission.ACCESS_FINE_LOCATION
    )
    var showIp by remember { mutableStateOf(false) }
    var showDirect by remember { mutableStateOf(false) }
    val inf = rememberInfiniteTransition(label = "txt")
    val a by inf.animateFloat(
        initialValue = 0.45f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a"
    )

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Appareils"), color = fx.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Radar(scanning || scanBusy, found.map { it.id }, Modifier.size(190.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    if (scanning || scanBusy) tr("Recherche automatique…") else tr("Recherche en pause"),
                    color = if (scanning || scanBusy) Cyan.copy(alpha = a) else fx.sub,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (found.isEmpty()) tr("Aucun appareil trouvé pour l'instant") else tr("%d appareil(s) trouvé(s)").format(found.size),
                    color = fx.sub, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { app.manager.refresh() }, modifier = Modifier.weight(1f), colors = cyanButtons()) {
                        Text(tr("Actualiser"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    OutlinedButton(onClick = { app.manager.scanSubnet() }, enabled = !scanBusy, modifier = Modifier.weight(1f)) {
                        Text(if (scanBusy) tr("Scan…") else tr("Scanner le réseau"), color = Cyan, fontSize = 13.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showIp = true }, modifier = Modifier.weight(1f)) {
                        Text(tr("Ajouter par IP"), color = Cyan, fontSize = 13.sp)
                    }
                    OutlinedButton(onClick = { askDirect { showDirect = true } }, modifier = Modifier.weight(1f)) {
                        Text(tr("Wi-Fi Direct"), color = Cyan, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (devices.isEmpty()) {
            item {
                FxCard {
                    Text(tr("Aucun téléphone détecté"), color = fx.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("Vérifiez que l'autre téléphone est sur le même Wi-Fi, que FANIX CONNECT est ouvert et que le code famille est identique. Sans routeur : activez le partage de connexion d'un téléphone et connectez l'autre dessus, ou utilisez Wi-Fi Direct."),
                        color = fx.sub, fontSize = 13.sp
                    )
                }
            }
        } else {
            items(devices, key = { it.id }) { d ->
                DeviceCard(
                    d,
                    onConnect = { app.manager.connect(d.id) },
                    onReconnect = { app.manager.reconnect(d.id) },
                    onChat = { onChat(d.id) },
                    onCall = { video ->
                        askMic { if (video) askCam { app.calls.startCall(d.id, true) } else app.calls.startCall(d.id, false) }
                    }
                )
            }
        }
    }

    if (showIp) {
        var ip by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showIp = false },
            title = { Text(tr("Ajouter par adresse IP")) },
            text = {
                Column {
                    Text(tr("Saisissez l'adresse IP de l'autre téléphone (visible dans son onglet Réseau)."), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ip, onValueChange = { ip = it.filter { c -> c.isDigit() || c == '.' || c == ':' }.take(21) },
                        label = { Text("192.168.1.20") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = ip.length >= 7, onClick = { app.manager.connectManual(ip); showIp = false }) {
                    Text(tr("Connecter"))
                }
            },
            dismissButton = { TextButton(onClick = { showIp = false }) { Text(tr("Annuler")) } }
        )
    }

    if (showDirect) DirectDialog(app) { showDirect = false }
}

@Composable
private fun DirectDialog(app: FanixApp, onClose: () -> Unit) {
    val peers by app.direct.peers.collectAsState()
    val status by app.direct.status.collectAsState()
    DisposableEffect(Unit) {
        app.direct.start()
        app.direct.discover()
        onDispose { app.direct.stop() }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Wi-Fi Direct") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Relie deux téléphones sans routeur. Ouvrez cet écran sur les deux téléphones, choisissez l'autre téléphone puis acceptez l'invitation."), fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (status.isNotEmpty()) Text(status, color = Cyan, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (peers.isEmpty()) Text(tr("Aucun téléphone à proximité pour l'instant."), fontSize = 13.sp)
                peers.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.deviceName.ifBlank { p.deviceAddress }, modifier = Modifier.weight(1f))
                        TextButton(onClick = { app.direct.connect(p) }) { Text(tr("Connecter")) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { app.direct.discover() }) { Text(tr("Rechercher")) }
                    OutlinedButton(onClick = { app.direct.disconnect() }) { Text(tr("Fermer le groupe")) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Fermer")) } }
    )
}

@Composable
private fun DeviceCard(
    d: Device,
    onConnect: () -> Unit,
    onReconnect: () -> Unit,
    onChat: () -> Unit,
    onCall: (Boolean) -> Unit,
) {
    val fx = LocalFx.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 2 } + expandVertically(tween(450))
    ) {
        FxCard(Modifier.padding(bottom = 12.dp)) {
            val col = when (d.state) {
                LinkState.CONNECTED -> Green
                LinkState.CONNECTING -> Orange
                LinkState.DISCONNECTED -> Red
            }
            val status = when (d.state) {
                LinkState.CONNECTED -> tr("Connecté") + (d.latencyMs?.let { " · $it ms" } ?: "")
                LinkState.CONNECTING -> tr("Connexion en cours…")
                LinkState.DISCONNECTED -> if (d.visible) tr("Détecté · pas encore connecté") else tr("Absent du réseau")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlowDot(col, pulse = d.state == LinkState.CONNECTING, dot = 11.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, color = fx.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        (d.host ?: tr("adresse inconnue")) + if (d.port > 0) ":${d.port}" else "",
                        color = fx.sub, fontSize = 12.sp
                    )
                    Text(status, color = col, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                when (d.state) {
                    LinkState.DISCONNECTED -> Button(
                        onClick = onConnect,
                        enabled = d.visible && d.host != null && d.port > 0,
                        colors = cyanButtons()
                    ) { Text(tr("Connecter")) }
                    LinkState.CONNECTED -> OutlinedButton(onClick = onReconnect) { Text(tr("Reconnecter"), color = Cyan) }
                    LinkState.CONNECTING -> {}
                }
            }
            if (d.state == LinkState.CONNECTING) {
                LinearProgressIndicator(
                    color = Orange, trackColor = Orange.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(50))
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onChat) { Text("💬 " + tr("Discuter"), color = Cyan, fontSize = 13.sp) }
                TextButton(onClick = { onCall(false) }, enabled = d.state == LinkState.CONNECTED) {
                    Text("📞 " + tr("Appel"), color = Cyan, fontSize = 13.sp)
                }
                TextButton(onClick = { onCall(true) }, enabled = d.state == LinkState.CONNECTED) {
                    Text("🎥 " + tr("Vidéo"), color = Cyan, fontSize = 13.sp)
                }
            }
        }
    }
}

// ───────────────────────── D. Réseau, diagnostic, journal ─────────────────────────

@Composable
private fun Diag(ok: Boolean, label: String, advice: String) {
    val fx = LocalFx.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        GlowDot(if (ok) Green else Red, dot = 5.dp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = fx.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!ok) Text(advice, color = Orange, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NetworkScreen(app: FanixApp, devices: List<Device>, net: NetState, scanning: Boolean) {
    val fx = LocalFx.current
    val ctx = LocalContext.current
    val port by app.manager.port.collectAsState()
    val rejected by app.manager.rejected.collectAsState()
    val registered by app.manager.registered.collectAsState()
    val lines by Journal.lines.collectAsState()
    val connected = devices.count { it.state == LinkState.CONNECTED }
    val detected = devices.count { it.visible || it.state == LinkState.CONNECTED }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenTitle(tr("Réseau"), tr("Informations de ce téléphone"))
        FxCard {
            InfoRow(tr("Réseau Wi-Fi"), net.ssid ?: if (net.wifi) tr("Nom masqué par Android") else tr("Non connecté"), if (net.wifi) Green else Red)
            InfoRow(tr("Adresse IP locale"), net.ip ?: "—")
            InfoRow(tr("Port utilisé"), if (port > 0) port.toString() else "—")
            InfoRow(tr("Réseau local"), if (net.localOk) tr("Prêt") else tr("Indisponible"), if (net.localOk) Green else Red)
            InfoRow(tr("Internet"), if (net.internet) tr("Disponible") else tr("Coupé (sans importance)"), if (net.internet) Green else Orange)
            InfoRow(tr("Connexions refusées"), rejected.toString())
            InfoRow(tr("Identifiant"), app.prefs.deviceId.take(8).uppercase())
        }

        FxCard {
            Text(tr("Diagnostic"), color = fx.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Diag(net.wifi, tr("Wi-Fi connecté"), tr("Connectez-vous à un Wi-Fi, ou activez le partage de connexion sur un des téléphones."))
            Diag(net.localOk, tr("Adresse IP locale obtenue"), tr("Pas d'adresse sur le réseau local : reconnectez-vous au Wi-Fi."))
            Diag(port > 0, tr("Serveur FANIX démarré"), tr("Fermez complètement l'appli (Réglages) puis rouvrez-la."))
            Diag(registered, tr("Annonce sur le réseau (NSD)"), tr("Certains routeurs ou téléphones bloquent la découverte : utilisez Scanner le réseau ou Ajouter par IP."))
            Diag(scanning, tr("Recherche active"), tr("Activez la découverte automatique dans Réglages, ou touchez Actualiser."))
            Diag(detected > 0, tr("Au moins un autre téléphone détecté"), tr("Même Wi-Fi ? FANIX CONNECT ouvert sur l'autre téléphone ? Désactivez « isolation des clients » dans le routeur. Essayez Scanner le réseau."))
            Diag(rejected == 0, tr("Aucune connexion refusée"), tr("Un téléphone a été refusé : son code famille est probablement différent."))
            Diag(connected > 0, tr("Au moins un téléphone connecté"), tr("Touchez Connecter dans l'onglet Appareils."))
        }

        FxCard {
            Text(tr("Journal"), color = fx.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("Utile pour comprendre ce qui a coincé : copiez-le et envoyez-le à votre aide."), color = fx.sub, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            if (lines.isEmpty()) {
                Text(tr("Journal vide"), color = fx.sub, fontSize = 12.sp)
            } else {
                lines.takeLast(40).reversed().forEach {
                    Text(it, color = fx.sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("FANIX journal", Journal.text()))
                    Toast.makeText(ctx, "Journal copié", Toast.LENGTH_SHORT).show()
                }) { Text(tr("Copier"), color = Cyan, fontSize = 13.sp) }
                OutlinedButton(onClick = {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Journal.text())
                    ctx.startActivity(Intent.createChooser(i, "FANIX CONNECT").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(tr("Partager"), color = Cyan, fontSize = 13.sp) }
                OutlinedButton(onClick = { Journal.clear() }) { Text(tr("Effacer"), color = Red, fontSize = 13.sp) }
            }
        }
    }
}

// ───────────────────────── E. Paramètres ─────────────────────────

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val fx = LocalFx.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = fx.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = fx.sub, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Cyan, checkedThumbColor = Color.White)
        )
    }
}

@Composable
private fun SettingsScreen(app: FanixApp) {
    val fx = LocalFx.current
    val ctx = LocalContext.current
    val name by app.prefs.name.collectAsState()
    val auto by app.prefs.autoDiscovery.collectAsState()
    val notif by app.prefs.notifications.collectAsState()
    val dark by app.prefs.darkMode.collectAsState()
    val sounds by app.prefs.sounds.collectAsState()
    val lang by app.prefs.language.collectAsState()
    var nameField by remember(name) { mutableStateOf(name) }
    var pinField by remember { mutableStateOf("") }
    var pinMsg by remember { mutableStateOf<String?>(null) }
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val ignoring = pm.isIgnoringBatteryOptimizations(ctx.packageName)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenTitle(tr("Réglages"), tr("Personnalisez FANIX CONNECT"))

        FxCard {
            Text(tr("Nom de ce téléphone"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = nameField, onValueChange = { nameField = it.take(24) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    app.prefs.setName(nameField)
                    app.manager.reregister()
                },
                colors = cyanButtons()
            ) { Text(tr("Enregistrer")) }
        }

        FxCard {
            SwitchRow(tr("Découverte automatique"), tr("Recherche et reconnexion automatiques"), auto) { app.prefs.setAuto(it) }
            SwitchRow(tr("Notifications"), tr("Messages, connexions et déconnexions"), notif) { app.prefs.setNotifications(it) }
            SwitchRow(tr("Sons"), tr("Bips de connexion et de message"), sounds) { app.prefs.setSounds(it) }
            SwitchRow(tr("Mode sombre"), tr("Thème de l'interface"), dark) { app.prefs.setDark(it) }
        }

        FxCard {
            Text(tr("Langue"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("fr" to "Français", "en" to "English", "mg" to "Malagasy").forEach { (code, label) ->
                    if (lang == code) {
                        Button(onClick = {}, modifier = Modifier.weight(1f), colors = cyanButtons()) {
                            Text(label, fontSize = 12.sp, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(onClick = { app.prefs.setLanguage(code) }, modifier = Modifier.weight(1f)) {
                            Text(label, color = Cyan, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        FxCard {
            Text(tr("Fonctionnement en arrière-plan"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (ignoring) tr("Optimisation de batterie désactivée : parfait.")
                else tr("Android peut mettre l'appli en veille et couper les connexions. Autorisez-la à rester active."),
                color = fx.sub, fontSize = 12.sp
            )
            if (!ignoring) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        try {
                            ctx.startActivity(
                                Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + ctx.packageName)
                                )
                            )
                        } catch (_: Exception) {
                            ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                    colors = cyanButtons()
                ) { Text(tr("Autoriser en arrière-plan")) }
            }
        }

        FxCard {
            Text(tr("Code famille"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                tr("Il protège et chiffre les échanges. Si vous le changez ici, changez-le aussi sur tous les autres téléphones."),
                color = fx.sub, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pinField, onValueChange = { pinField = it.filter(Char::isDigit).take(8) },
                label = { Text(tr("Nouveau code (4 à 8 chiffres)")) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = pinField.length >= 4,
                onClick = {
                    app.prefs.setPin(pinField)
                    app.manager.restart()
                    pinField = ""
                    pinMsg = "OK"
                },
                colors = cyanButtons()
            ) { Text(tr("Changer le code")) }
            pinMsg?.let {
                Text(tr("Code modifié. Les connexions sont relancées."), color = Cyan, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }

        FxCard {
            Text(tr("Widget et tuile rapide"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Text(
                tr("Ajoutez le widget « FANIX CONNECT » à l'écran d'accueil, et la tuile « FANIX » au panneau rapide d'Android, pour voir qui est connecté."),
                color = fx.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        FxCard {
            Text(tr("À propos"), color = fx.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("FANIX CONNECT · 0.6.0", color = fx.sub, fontSize = 13.sp)
            Text(
                tr("Connexion directe entre téléphones sur le même Wi-Fi, sans Internet, sans compte, sans publicité. Aucune donnée ne quitte votre réseau local."),
                color = fx.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        OutlinedButton(
            onClick = {
                ctx.stopService(Intent(ctx, FanixService::class.java))
                app.manager.stop()
                (ctx as? Activity)?.finishAffinity()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(tr("Quitter complètement"), color = Red) }
        Spacer(Modifier.height(8.dp))
    }
}

// ───────────────────────── Premier lancement : code famille ─────────────────────────

@Composable
fun PinSetup(onDone: (String) -> Unit) {
    val fx = LocalFx.current
    var pin by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(fx.bgTop, fx.bgBottom))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FanixLogo(96.dp)
            Spacer(Modifier.height(16.dp))
            Text("FANIX CONNECT", color = fx.text, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                tr("Choisissez un code famille de 4 à 8 chiffres.\nTous vos téléphones doivent utiliser exactement le même code : il protège et chiffre leurs échanges."),
                color = fx.sub, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                label = { Text(tr("Code famille")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onDone(pin) },
                enabled = pin.length >= 4,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = cyanButtons()
            ) { Text(tr("Activer FANIX CONNECT"), fontWeight = FontWeight.Bold) }
        }
    }
}
