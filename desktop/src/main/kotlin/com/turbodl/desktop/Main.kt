package com.turbodl.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.turbodl.model.St
import com.turbodl.model.Task
import com.turbodl.util.Kit
import com.turbodl.util.Otp
import com.turbodl.util.Secrets
import java.io.File

/**
 * TurboDL 5.2 para escritorio (KMP F5 + navegador F0-F2). Mismo núcleo que
 * Android: descargas (HTTP/FTP/HLS/DASH), notas, bóveda con OTP, historial
 * y DESDE 5.2 NAVEGADOR embebido (CEF/Chromium) con descargas capturadas
 * por el propio navegador y cookies persistentes (login con Google incluido).
 */
fun main() = application {
    val dataDir = File(System.getProperty("user.home"), ".turbodl").apply { mkdirs() }
    val engine = remember { DesktopEngine(dataDir) }
    // 5.2: navegador de escritorio — modelo puro + motor JCEF
    val browserModel = remember { com.turbodl.browser.BrowserModel() }
    val jcef = remember { com.turbodl.browser.JcefEngine(engine, browserModel) }
    val host = remember { com.turbodl.browser.BrowserHost(jcef, browserModel) }
    // iniciar CEF en background: la app abre al instante; la pestaña
    // Navegador muestra el progreso y se habilita cuando está listo
    LaunchedEffect(Unit) {
        jcef.hostRef = host
        jcef.init(null)   // instala en ~/.turbodl/cef desde el classpath (offline)
    }
    DisposableEffect(Unit) {
        onDispose {
            host.closeAll()
            jcef.shutdown()
        }
    }
    Window(
        title = "TurboDL 5.2 — gestor de descargas y navegador",
        onCloseRequest = {
            host.closeAll()
            jcef.shutdown()
            engine.shutdown(); exitApplication()
        }
    ) {
        App(engine, jcef, browserModel, host)
    }
}

@Composable
fun App(
    engine: DesktopEngine,
    jcef: com.turbodl.browser.JcefEngine,
    browserModel: com.turbodl.browser.BrowserModel,
    host: com.turbodl.browser.BrowserHost,
) {
    LaunchedEffect(Unit) { engine.start() }
    var tick by remember { mutableStateOf(0) }
    DisposableEffect(engine) {
        engine.listener = { tick++ }
        onDispose { engine.listener = null }
    }
    var tab by remember { mutableStateOf(0) }
    MaterialTheme {
        Column(Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }) { Text("Descargas", Modifier.padding(12.dp)) }
                Tab(tab == 1, onClick = { tab = 1 }) { Text("Navegador", Modifier.padding(12.dp)) }
                Tab(tab == 2, onClick = { tab = 2 }) { Text("Notas", Modifier.padding(12.dp)) }
                Tab(tab == 3, onClick = { tab = 3 }) { Text("Bóveda", Modifier.padding(12.dp)) }
                Tab(tab == 4, onClick = { tab = 4 }) { Text("Historial", Modifier.padding(12.dp)) }
            }
            when (tab) {
                0 -> DownloadsTab(engine, tick)
                1 -> com.turbodl.browser.BrowserPane(engine, jcef, browserModel, host, tick)
                2 -> NotesTab(engine, tick)
                3 -> VaultTab(engine, tick)
                else -> HistoryTab(engine, tick)
            }
        }
    }
}

private fun stateLabel(t: Task): String = when (t.state) {
    St.QUEUED -> if (t.error.startsWith("sondeo")) "cola" else "cola"
    St.RUNNING -> "descargando"
    St.PAUSED -> "pausada"
    St.DONE -> "completada"
    St.ERROR -> "error"
    St.MERGING -> "fusionando"
    St.SEEDING -> "sembrando"
    else -> "?"
}

@Composable
fun DownloadsTab(engine: DesktopEngine, tick: Int) {
    var url by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                url, { url = it },
                Modifier.weight(1f),
                label = { Text("URL (http/https, ftp, m3u8, mpd, magnet…)") }
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton({ if (cat == 5) cat = 0 else cat++ }) {
                Text("Carpeta: " + engine.cats[cat])
            }
            Spacer(Modifier.width(8.dp))
            Button({
                if (url.isNotBlank()) {
                    engine.add(url.trim(), cat)
                    url = ""
                }
            }) { Text("Añadir") }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            TextButton({ engine.pauseAll() }) { Text("Pausar todo") }
            TextButton({ engine.resumeAll() }) { Text("Reanudar todo") }
        }
        Spacer(Modifier.height(4.dp))
        val list = remember(tick) { engine.tasks.values.toList().sortedByDescending { it.id } }
        if (list.isEmpty()) {
            Text("Sin descargas todavía. Pega una URL arriba y pulsa Añadir.",
                Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list) { t ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(t.name.ifEmpty { t.url }, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        val pct = t.pct()
                        if (t.total > 0 && pct >= 0) {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${stateLabel(t)} · ${Kit.fmtBytes(t.done)}" +
                                    (if (t.total > 0) " / ${Kit.fmtBytes(t.total)}" else "") +
                                    (if (t.speed > 0) " · ${Kit.fmtSpeed(t.speed)}" else "") +
                                    (if (t.error.isNotEmpty()) " · ${t.error.take(80)}" else ""),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.weight(1f))
                            when {
                                t.state == St.RUNNING || t.state == St.MERGING ->
                                    TextButton({ engine.pause(t) }) { Text("Pausar") }
                                t.state == St.PAUSED || t.state == St.QUEUED ->
                                    TextButton({ engine.resume(t) }) { Text("Reanudar") }
                                t.state == St.ERROR -> TextButton({ engine.resume(t) }) { Text("Reintentar") }
                            }
                            TextButton({ engine.remove(t) }) { Text("Quitar") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotesTab(engine: DesktopEngine, tick: Int) {
    var showNew by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Button({ showNew = true }) { Text("Nueva nota") }
        Spacer(Modifier.height(8.dp))
        val list = remember(tick) { engine.notes.visible() }
        val trash = remember(tick) { engine.notes.trashed() }
        Text("Notas (${list.size}) · Papelera (${trash.size})",
            style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list) { n ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(n.title.ifEmpty { "(sin título)" }, style = MaterialTheme.typography.titleSmall)
                        Text(n.preview().substringAfter('\n'), fontSize = 12.sp, maxLines = 2,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            if (n.kind == com.turbodl.db.NotesDb.KIND_CHECK) {
                                val (hechas, total) = n.checkProgress()
                                Text("checklist $hechas/$total · ", fontSize = 11.sp)
                            }
                            TextButton({ engine.notes.softDelete(n.id) }) { Text("Papelera") }
                        }
                    }
                }
            }
            items(trash) { n ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("🗑 ${n.title.ifEmpty { "(sin título)" }}", Modifier.weight(1f))
                        TextButton({ engine.notes.restore(n.id) }) { Text("Restaurar") }
                        TextButton({ engine.notes.deleteNote(n.id) }) { Text("Borrar") }
                    }
                }
            }
        }
    }
    if (showNew) NoteDialog(engine) { showNew = false }
}

@Composable
fun NoteDialog(engine: DesktopEngine, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva nota") },
        text = {
            Column {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Título") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().height(140.dp),
                    label = { Text("Contenido") })
            }
        },
        confirmButton = {
            Button({
                if (title.isNotBlank() || body.isNotBlank()) {
                    engine.notes.addNote(title.trim(), body, "")
                }
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun VaultTab(engine: DesktopEngine, tick: Int) {
    var showNew by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Button({ showNew = true }) { Text("Nueva entrada") }
        Spacer(Modifier.height(8.dp))
        val list = remember(tick) { engine.db.vaultAll("main") }
        Text("Bóveda (${list.size})", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list) { e ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.title, style = MaterialTheme.typography.titleSmall)
                                Text(listOfNotNull(
                                    e.username.ifEmpty { null },
                                    e.url.ifEmpty { null }
                                ).joinToString(" · "), fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (e.hasOtp()) {
                                    val code = Otp.computeOtp(
                                        Secrets.decrypt(e.otpKeyEnc) ?: "",
                                        Otp.Cfg.parse(e.otpCfgEnc) ?: Otp.Cfg())
                                    if (code != null) Text("OTP: $code", fontFamily = FontFamily.Monospace)
                                }
                            }
                            if (e.passwordEnc.isNotEmpty()) {
                                TextButton({ revealed = if (revealed == e.id) null else e.id }) {
                                    Text(if (revealed == e.id) "Ocultar" else "Ver")
                                }
                            }
                            if (e.hasOtp()) {
                                TextButton({
                                    val cfg = Otp.Cfg.parse(e.otpCfgEnc)
                                    if (cfg != null && cfg.kind == Otp.Kind.HOTP)
                                        engine.db.vaultNextCounter(e.id)
                                }) { Text("HOTP+") }
                            }
                            TextButton({ engine.db.deleteVault(e.id) }) { Text("Borrar") }
                        }
                        if (revealed == e.id) {
                            Text(Secrets.decrypt(e.passwordEnc) ?: "(no se pudo descifrar)",
                                fontFamily = FontFamily.Monospace)
                        }
                        if (e.notes.isNotEmpty()) {
                            Text(e.notes, fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (showNew) VaultDialog(engine) { showNew = false }
}

@Composable
fun VaultDialog(engine: DesktopEngine, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var otpKey by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva entrada de bóveda") },
        text = {
            Column {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Título") })
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text("Usuario/email") })
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("Contraseña") })
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("URL (opcional)") })
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(otpKey, { otpKey = it }, Modifier.fillMaxWidth(),
                    label = { Text("Secret OTP base32 (opcional, TOTP)") })
            }
        },
        confirmButton = {
            Button({
                if (title.isNotBlank()) {
                    val key = otpKey.trim()
                    engine.db.saveVault(0, "main", title.trim(), user.trim(),
                        if (pass.isEmpty()) "" else Secrets.encrypt(pass),
                        url.trim(),
                        if (key.isEmpty()) "" else Otp.Cfg().encode(),
                        if (key.isEmpty()) "" else Secrets.encrypt(key),
                        "", grp = 0)
                }
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun HistoryTab(engine: DesktopEngine, tick: Int) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row {
            Text("Historial", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            TextButton({ engine.db.clearHistory() }) { Text("Vaciar") }
        }
        Spacer(Modifier.height(6.dp))
        val list = remember(tick) { engine.db.history(500) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(list) { h ->
                Row(Modifier.fillMaxWidth().clickable { }) {
                    Text(h.title.ifEmpty { h.url }, Modifier.weight(1f), fontSize = 13.sp)
                    Text(h.url, fontSize = 11.sp, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
