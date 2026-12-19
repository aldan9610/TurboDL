package com.turbodl.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.turbodl.model.Kind
import com.turbodl.model.St
import com.turbodl.model.Task
import com.turbodl.util.Kit
import com.turbodl.util.Otp
import com.turbodl.util.Secrets
import java.text.DateFormat
import java.util.Date
import java.io.File

/**
 * TurboDL 5.3 para escritorio (KMP F5 + navegador F0-F2). Mismo núcleo que
 * Android: descargas (HTTP/FTP/HLS/DASH), notas, bóveda con OTP, historial
 * y NAVEGADOR embebido (CEF/Chromium) con descargas capturadas y cookies
 * persistentes (login con Google incluido).
 *
 * ### 5.3 — rediseño de UX de escritorio
 * La 5.2 reutiliza el patrón móvil (TabRow + listas a una columna), que en
 * una ventana de PC desperdicia el ancho. Este rediseño adopta patrones de
 * escritorio real:
 *   1. **Navegación lateral fija** (no pestañas arriba): marca la sección
 *      activa con un pill del color de acento y colapsa a riel de iconos en
 *      ventanas estrechas (< 1000 dp).
 *   2. **Panel maestro-detalle** en Descargas, Notas y Bóveda: la lista
 *      vive a la izquierda y el detalle a la derecha, como un gestor de
 *      correo/archivos; en móvil ese detalle era un diálogo.
 *   3. **Barra de estado inferior** con el resumen global (tareas activas,
 *      velocidad total) siempre visible.
 *   4. **Tema propio** claro/oscuro con el naranja TurboDL y superficies
 *      neutras — sin el esquema por defecto de Material.
 *
 * Variables de entorno de apoyo (CI/capturas): TURBODL_NO_CEF=1 no inicia
 * el navegador; TURBODL_DEMO=1 siembra datos de ejemplo.
 */
fun main() = application {
    val dataDir = File(System.getProperty("user.home"), ".turbodl").apply { mkdirs() }
    val engine = remember { DesktopEngine(dataDir) }
    // 5.2: navegador de escritorio — modelo puro + motor JCEF
    val browserModel = remember { com.turbodl.browser.BrowserModel() }
    val jcef = remember { com.turbodl.browser.JcefEngine(engine, browserModel) }
    val host = remember { com.turbodl.browser.BrowserHost(jcef, browserModel) }
    LaunchedEffect(Unit) {
        engine.start()
        if (System.getenv("TURBODL_DEMO") == "1") seedDemo(engine)
        // iniciar CEF en background: la app abre al instante; la pestaña
        // Navegador muestra el progreso y se habilita cuando está listo.
        // TURBODL_NO_CEF=1 (CI/capturas) lo salta por completo.
        if (System.getenv("TURBODL_NO_CEF") != "1") {
            jcef.hostRef = host
            jcef.init(null)   // instala en ~/.turbodl/cef desde el classpath (offline)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            host.closeAll()
            jcef.shutdown()
        }
    }
    val winState = rememberWindowState(
        width = 1440.dp, height = 900.dp,
        position = WindowPosition(0.dp, 0.dp),
    )
    Window(
        title = "TurboDL — gestor de descargas y navegador",
        state = winState,
        onCloseRequest = {
            host.closeAll()
            jcef.shutdown()
            engine.shutdown(); exitApplication()
        }
    ) {
        App(engine, jcef, browserModel, host)
    }
}

/** Datos de ejemplo para capturas de pantalla y pruebas de layout (TURBODL_DEMO=1). */
private fun seedDemo(engine: DesktopEngine) {
    if (engine.tasks.isNotEmpty()) return
    fun mk(name: String, url: String, state: Int, done: Long, total: Long,
           speed: Long, err: String = "", cat: Int = 0) {
        val t = Task()
        t.name = name; t.fileName = name; t.url = url
        t.dir = engine.catDir(cat).absolutePath
        t.kind = Kind.HTTP; t.state = state
        t.done = done; t.total = total; t.speed = speed; t.error = err
        t.time = System.currentTimeMillis()
        engine.db.insert(t)
        synchronized(engine.tasks) { engine.tasks[t.id] = t }
    }
    mk("ubuntu-24.04-desktop-amd64.iso", "https://releases.ubuntu.com/24.04/ubuntu-24.04-desktop-amd64.iso",
        St.RUNNING, 940_000_000, 5_200_000_000, 14_500_000)
    mk("presentacion-final.mp4", "https://cdn.ejemplo.com/videos/presentacion-final.mp4",
        St.DONE, 182_000_000, 182_000_000, 0, cat = 1)
    mk("album-fotos.zip", "https://ficheros.ejemplo.org/album-fotos.zip",
        St.ERROR, 12_000_000, 340_000_000, 0, err = "conexión interrumpida por el servidor", cat = 3)
    mk("manual-usuario.pdf", "https://docs.ejemplo.net/manual-usuario.pdf",
        St.PAUSED, 4_200_000, 26_000_000, 0, cat = 4)
    engine.notes.addNote("Ideas del canal", "• Tutorial de descargas multihilo\n• Comparativa de gestores\n• Serie: navegación privada", "")
    engine.notes.addNote("Compra semanal", "café, avena, pan integral, fruta", "")
    engine.db.saveVault(0, "main", "GitHub — cuenta principal", "dev@ejemplo.com",
        Secrets.encrypt("s3cr3t-P4ss"), "https://github.com", "", "",
        "Códigos de respaldo en Documentos", grp = 0)
    engine.db.saveVault(0, "main", "Servidor VPS", "root",
        Secrets.encrypt("vps-root-pass"), "", Otp.Cfg().encode(),
        Secrets.encrypt("JBSWY3DPEHPK3PXP"), "", grp = 0)
    engine.notifyChanged()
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
    var section by remember { mutableStateOf(0) }
    TurboTheme {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // en ventanas estrechas el lateral colapsa a riel de iconos
            val expanded = maxWidth >= 1000.dp
            Row(Modifier.fillMaxSize()) {
                NavSidebar(
                    section = section,
                    expanded = expanded,
                    onSelect = { section = it },
                )
                Column(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f)) {
                        when (section) {
                            0 -> DownloadsSection(engine, tick)
                            1 -> com.turbodl.browser.BrowserPane(
                                engine, jcef, browserModel, host, tick,
                                onExitToMain = { section = 0 },   // ⌂ en tab limpia → vista principal (Descargas)
                            )
                            2 -> NotesSection(engine, tick)
                            3 -> VaultSection(engine, tick)
                            else -> HistorySection(engine, tick, onOpenInBrowser = { url ->
                                val t = browserModel.newTab(url)
                                host.loadIn(t, url)
                                section = 1
                            })
                        }
                    }
                    StatusBar(engine, tick)
                }
            }
        }
    }
}

// ============================ tema ============================

/** Tema TurboDL: naranja de marca + superficies neutras, claro/oscuro. */
private object TurboColors {
    val Orange = Color(0xFFE65100)
    val OrangeDark = Color(0xFFFFB300)
}

@Composable
private fun TurboTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = TurboColors.OrangeDark,
        onPrimary = Color(0xFF221200),
        primaryContainer = Color(0xFF4A2A00),
        onPrimaryContainer = Color(0xFFFFDCC2),
        secondary = Color(0xFFB0C4FF),
        background = Color(0xFF141312),
        onBackground = Color(0xFFE8E2DD),
        surface = Color(0xFF1D1B19),
        onSurface = Color(0xFFE8E2DD),
        surfaceVariant = Color(0xFF2A2826),
        onSurfaceVariant = Color(0xFFB9B3AE),
        outline = Color(0xFF4A4540),
        outlineVariant = Color(0xFF35302C),
        error = Color(0xFFFFB4AB),
        errorContainer = Color(0xFF5C1A14),
    ) else lightColorScheme(
        primary = TurboColors.Orange,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE7D3),
        onPrimaryContainer = Color(0xFF4A1B00),
        secondary = Color(0xFF415F91),
        background = Color(0xFFFAF9F8),
        onBackground = Color(0xFF1C1B1A),
        surface = Color.White,
        onSurface = Color(0xFF1C1B1A),
        surfaceVariant = Color(0xFFF0EEEC),
        onSurfaceVariant = Color(0xFF5D5751),
        outline = Color(0xFFB8B2AB),
        outlineVariant = Color(0xFFE5E0DB),
        error = Color(0xFFBA1A1A),
        errorContainer = Color(0xFFFFDAD6),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

// ============================ navegación lateral ============================

private val NAV_ITEMS = listOf(
    "⬇" to "Descargas",
    "🌐" to "Navegador",
    "📝" to "Notas",
    "🔐" to "Bóveda",
    "🕘" to "Historial",
)

@Composable
private fun NavSidebar(section: Int, expanded: Boolean, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val w = if (expanded) 232.dp else 72.dp
    Column(
        Modifier.width(w).fillMaxHeight().background(cs.surfaceVariant),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        // marca
        Row(
            Modifier.padding(horizontal = if (expanded) 16.dp else 0.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (expanded) {
                Text("⚡", fontSize = 22.sp, color = cs.primary)
                Spacer(Modifier.width(10.dp))
                Text("TurboDL", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
            } else {
                Text("⚡", fontSize = 22.sp, color = cs.primary)
            }
        }
        // navegación
        NAV_ITEMS.forEachIndexed { i, (icon, label) ->
            val selected = section == i
            Box(
                Modifier
                    .padding(horizontal = if (expanded) 10.dp else 8.dp, vertical = 2.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) cs.primaryContainer else Color.Transparent)
                    .clickable { onSelect(i) }
                    .height(42.dp),
                contentAlignment = if (expanded) Alignment.CenterStart else Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(if (expanded) 8.dp else 0.dp))
                    Text(icon, fontSize = 16.sp,
                        color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant)
                    if (expanded) {
                        Spacer(Modifier.width(12.dp))
                        Text(label, fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) cs.onPrimaryContainer else cs.onSurface)
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (expanded) {
            Text("TurboDL 5.3 · escritorio",
                fontSize = 11.sp, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(16.dp))
        }
    }
}

/** Barra de estado inferior: resumen global de descargas siempre visible. */
@Composable
private fun StatusBar(engine: DesktopEngine, tick: Int) {
    val cs = MaterialTheme.colorScheme
    val snap = remember(tick) { engine.tasks.values.toList() }
    val running = snap.count { it.state == St.RUNNING || it.state == St.MERGING }
    val queued = snap.count { it.state == St.QUEUED }
    val speed = snap.filter { it.state == St.RUNNING }.sumOf { it.speed }
    Surface(color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildString {
                    append("${snap.size} descarga(s)")
                    if (running > 0) append(" · $running activa(s) · ⬇ ${Kit.fmtSpeed(speed)}")
                    if (queued > 0) append(" · $queued en cola")
                    if (snap.isEmpty()) append(" — pega una URL en el buscador para empezar")
                },
                fontSize = 12.sp, color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text("HTTP · FTP · HLS · DASH", fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
    }
}

// ============================ descargas (maestro-detalle) ============================

private fun stateLabel(t: Task): String = when (t.state) {
    St.QUEUED -> "en cola"
    St.RUNNING -> "descargando"
    St.PAUSED -> "pausada"
    St.DONE -> "completada"
    St.ERROR -> "error"
    St.MERGING -> "fusionando"
    St.SEEDING -> "sembrando"
    else -> "?"
}

private fun stateColor(cs: androidx.compose.material3.ColorScheme, t: Task): Color = when (t.state) {
    St.RUNNING, St.MERGING -> cs.primary
    St.DONE -> Color(0xFF2E7D32)
    St.ERROR -> cs.error
    St.QUEUED -> cs.onSurfaceVariant
    else -> cs.onSurfaceVariant
}

@Composable
fun DownloadsSection(engine: DesktopEngine, tick: Int) {
    val cs = MaterialTheme.colorScheme
    var url by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(0) } // 0 todas · 1 activas · 2 completadas · 3 errores
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val all = remember(tick) { engine.tasks.values.toList().sortedByDescending { it.id } }
    val counts = remember(tick) { listOf(
        all.size,
        all.count { it.state == St.RUNNING || it.state == St.MERGING || it.state == St.QUEUED },
        all.count { it.state == St.DONE },
        all.count { it.state == St.ERROR },
    ) }
    val list = remember(tick, filter) {
        when (filter) {
            1 -> all.filter { it.state == St.RUNNING || it.state == St.MERGING || it.state == St.QUEUED }
            2 -> all.filter { it.state == St.DONE }
            3 -> all.filter { it.state == St.ERROR }
            else -> all
        }
    }
    // selección automática de la primera tarea (el detalle nunca queda vacío)
    LaunchedEffect(list.size) {
        if (selectedId == null || list.none { it.id == selectedId }) {
            selectedId = list.firstOrNull()?.id
        }
    }
    val selected = remember(tick, selectedId) { list.firstOrNull { it.id == selectedId } }

    fun addUrl() {
        if (url.isNotBlank()) {
            engine.add(url.trim(), cat)
            url = ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- barra de acción: añadir URL + carpeta + acciones globales ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                url, { url = it },
                Modifier.weight(1f).height(52.dp),
                singleLine = true,
                placeholder = { Text("URL — http/https, ftp, m3u8, mpd, magnet…", fontSize = 13.sp) },
                shape = RoundedCornerShape(10.dp),
            )
            Spacer(Modifier.width(10.dp))
            OutlinedButton(
                { if (cat == engine.cats.size - 1) cat = 0 else cat++ },
                modifier = Modifier.height(52.dp),
            ) { Text("📁 " + engine.cats[cat], fontSize = 13.sp) }
            Spacer(Modifier.width(10.dp))
            Button(
                ::addUrl,
                modifier = Modifier.height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
            ) { Text("＋ Añadir", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
        // ---- filtros por estado (chips de texto) + acciones globales ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("Todas", "Activas", "Completadas", "Errores").forEachIndexed { i, label ->
                val active = filter == i
                Text(
                    if (counts[i] > 0 && i > 0) "$label (${counts[i]})" else label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { filter = i }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton({ engine.pauseAll() }) { Text("Pausar todo", fontSize = 13.sp) }
            TextButton({ engine.resumeAll() }) { Text("Reanudar todo", fontSize = 13.sp) }
            TextButton({
                all.filter { it.state == St.DONE }.forEach { engine.remove(it) }
            }) { Text("Limpiar completadas", fontSize = 13.sp) }
        }
        // ---- maestro-detalle ----
        Row(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            // lista (izquierda)
            Column(Modifier.weight(0.52f).fillMaxHeight()) {
                if (list.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("⬇", fontSize = 34.sp, color = cs.outline)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (filter == 0) "Sin descargas todavía" else "Nada por aquí",
                                fontSize = 15.sp, color = cs.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Pega una URL arriba y pulsa Añadir",
                                fontSize = 12.sp, color = cs.onSurfaceVariant)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list) { t ->
                            TaskRow(
                                t = t,
                                selected = t.id == selectedId,
                                onClick = { selectedId = t.id },
                                onPause = { engine.pause(t) },
                                onResume = { engine.resume(t) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            // divisor vertical
            Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outlineVariant))
            Spacer(Modifier.width(14.dp))
            // detalle (derecha)
            Box(Modifier.weight(0.48f).fillMaxHeight()) {
                if (selected == null) {
                    Text("Selecciona una descarga para ver el detalle",
                        Modifier.align(Alignment.Center), fontSize = 13.sp, color = cs.onSurfaceVariant)
                } else {
                    TaskDetail(selected, engine)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TaskRow(
    t: Task, selected: Boolean,
    onClick: () -> Unit,
    onPause: () -> Unit, onResume: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.name.ifEmpty { t.url }, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stateLabel(t), fontSize = 10.sp,
                color = stateColor(cs, t),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(stateColor(cs, t).copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(5.dp))
        val pct = t.pct()
        Box(
            Modifier.fillMaxWidth().height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(cs.outlineVariant),
        ) {
            if (t.state == St.RUNNING || t.state == St.MERGING || (t.total > 0 && pct >= 0)) {
                Box(
                    Modifier
                        .fillMaxWidth(
                            if (t.total > 0 && pct >= 0) (pct / 100f).toFloat()
                            else 0.35f,
                        )
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (t.state == St.ERROR) cs.error else cs.primary),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${Kit.fmtBytes(t.done)}" +
                (if (t.total > 0) " de ${Kit.fmtBytes(t.total)}" else "") +
                (if (t.speed > 0) " · ${Kit.fmtSpeed(t.speed)}" else "") +
                (if (pct >= 0) " · ${pct}%" else ""),
            fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1,
        )
    }
}

@Composable
private fun TaskDetail(t: Task, engine: DesktopEngine) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        t.name.ifEmpty { t.url },
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = cs.onSurface, maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stateLabel(t),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = stateColor(cs, t),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(stateColor(cs, t).copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "📁 " + engine.catNameOf(t.dir),
                            fontSize = 11.sp, color = cs.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cs.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    // progreso grande
                    val pct = t.pct()
                    Text(
                        if (pct >= 0) "$pct%" else "progreso indeterminado",
                        fontSize = 24.sp, fontWeight = FontWeight.Bold, color = cs.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (pct >= 0) (pct / 100f).toFloat() else 0.3f },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (t.state == St.ERROR) cs.error else cs.primary,
                        trackColor = cs.outlineVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    // rejilla de estadísticas 2×2
                    listOf(
                        "Velocidad" to (if (t.speed > 0) Kit.fmtSpeed(t.speed) else "—"),
                        "Descargado" to Kit.fmtBytes(t.done),
                        "Tamaño" to (if (t.total > 0) Kit.fmtBytes(t.total) else "—"),
                        "Tiempo restante" to (
                            if (t.total > 0 && t.speed > 0 && t.state == St.RUNNING)
                                Kit.fmtEta((t.total - t.done) / t.speed) else "—"
                            ),
                    ).forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(k, fontSize = 12.sp, color = cs.onSurfaceVariant,
                                modifier = Modifier.width(130.dp))
                            Text(v, fontSize = 12.sp, color = cs.onSurface,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("URL", fontSize = 11.sp, color = cs.onSurfaceVariant)
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(t.url, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                            color = cs.onSurface, maxLines = 3,
                            overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Carpeta", fontSize = 11.sp, color = cs.onSurfaceVariant)
                    Text(t.dir, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (t.error.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "⚠ ${t.error}",
                            fontSize = 12.sp, color = cs.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(cs.errorContainer.copy(alpha = 0.5f))
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
        // acciones fijas abajo
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            when {
                t.state == St.RUNNING || t.state == St.MERGING ->
                    Button({ engine.pause(t) }) { Text("⏸ Pausar", fontSize = 13.sp) }
                t.state == St.PAUSED || t.state == St.QUEUED ->
                    Button({ engine.resume(t) }, colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary)) { Text("▶ Reanudar", fontSize = 13.sp) }
                t.state == St.ERROR ->
                    Button({ engine.resume(t) }, colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary)) { Text("↻ Reintentar", fontSize = 13.sp) }
                else -> OutlinedButton({}, enabled = false) { Text("✔ Completada", fontSize = 13.sp) }
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton({
                try { java.awt.Desktop.getDesktop().open(File(t.dir)) } catch (e: Exception) { }
            }) { Text("📂 Abrir carpeta", fontSize = 13.sp) }
            Spacer(Modifier.weight(1f))
            TextButton({ engine.remove(t) }) {
                Text("Quitar", fontSize = 13.sp, color = cs.error)
            }
        }
    }
}

// ============================ notas (maestro-detalle) ============================

@Composable
fun NotesSection(engine: DesktopEngine, tick: Int) {
    val cs = MaterialTheme.colorScheme
    var selectedId by remember { mutableStateOf<Long?>((engine.notes.visible().firstOrNull()?.id)) }
    var trashMode by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f).padding(16.dp)) {
            // ---- lista maestra ----
            Column(Modifier.width(300.dp).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button({
                        val id = engine.notes.addNote("", "", "")
                        selectedId = id; trashMode = false
                    }) { Text("＋ Nueva nota", fontSize = 13.sp) }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (trashMode) "← Volver" else "🗑 Papelera",
                        fontSize = 13.sp,
                        color = if (trashMode) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { trashMode = !trashMode }
                            .padding(6.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                val list = remember(tick, trashMode) {
                    if (trashMode) engine.notes.trashed() else engine.notes.visible()
                }
                if (list.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (trashMode) "La papelera está vacía" else "Sin notas todavía",
                            fontSize = 13.sp, color = cs.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list) { n ->
                            val selected = n.id == selectedId
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surface)
                                    .clickable { if (!trashMode) selectedId = n.id }
                                    .padding(12.dp),
                            ) {
                                Text(
                                    (if (n.pinned) "📌 " else "") + n.title.ifEmpty { "(sin título)" },
                                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                if (n.kind == com.turbodl.db.NotesDb.KIND_CHECK) {
                                    val (hechas, total) = n.checkProgress()
                                    Text("☑ $hechas/$total", fontSize = 11.sp, color = cs.primary)
                                } else {
                                    Text(
                                        n.preview().substringAfter('\n').ifEmpty { "Vacía" },
                                        fontSize = 11.sp, color = cs.onSurfaceVariant,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outlineVariant))
            Spacer(Modifier.width(14.dp))
            // ---- editor (detalle) ----
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val sel = if (trashMode) null
                else remember(tick, selectedId) { engine.notes.visible().firstOrNull { it.id == selectedId } }
                if (sel == null) {
                    Text(
                        "Selecciona o crea una nota",
                        Modifier.align(Alignment.Center),
                        fontSize = 13.sp, color = cs.onSurfaceVariant,
                    )
                } else {
                    NoteEditor(engine, sel.id, tick) { selectedId = null }
                }
            }
        }
    }
}

/** Editor de nota a la derecha: título + cuerpo, guarda con el botón. */
@Composable
private fun NoteEditor(engine: DesktopEngine, id: Long, tick: Int, onDeleted: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val note = remember(tick, id) { engine.notes.visible().firstOrNull { it.id == id } }
    if (note == null) return
    var title by remember(id) { mutableStateOf(note.title) }
    var body by remember(id) { mutableStateOf(note.body) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (note.kind == com.turbodl.db.NotesDb.KIND_CHECK) "☑ Lista" else "📝 Nota",
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton({
                engine.notes.softDelete(id)
                onDeleted()
            }) { Text("🗑 A la papelera", fontSize = 13.sp, color = cs.error) }
            Button({
                engine.notes.updateNote(id, title.trim(), body)
            }) { Text("Guardar", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            title, { title = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Título") },
            textStyle = MaterialTheme.typography.titleMedium,
            shape = RoundedCornerShape(10.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            body, { body = it },
            Modifier.weight(1f).fillMaxWidth(),
            placeholder = { Text("Escribe aquí…") },
            shape = RoundedCornerShape(10.dp),
        )
    }
}

// ============================ bóveda (maestro-detalle) ============================

@Composable
fun VaultSection(engine: DesktopEngine, tick: Int) {
    val cs = MaterialTheme.colorScheme
    var showNew by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val list = remember(tick, search) {
        val all = engine.db.vaultAll("main")
        if (search.isBlank()) all
        else all.filter {
            it.title.contains(search, true) || it.username.contains(search, true) ||
                it.url.contains(search, true)
        }
    }
    LaunchedEffect(list.size) {
        if (selectedId == null || list.none { it.id == selectedId }) {
            selectedId = list.firstOrNull()?.id
        }
    }
    val selected = remember(tick, selectedId) { list.firstOrNull { it.id == selectedId } }

    Row(Modifier.fillMaxSize().padding(16.dp)) {
        // ---- lista maestra ----
        Column(Modifier.width(300.dp).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    search, { search = it },
                    Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Buscar…", fontSize = 13.sp) },
                    shape = RoundedCornerShape(10.dp),
                )
                Spacer(Modifier.width(8.dp))
                Button({ showNew = true }) { Text("＋", fontSize = 15.sp) }
            }
            Spacer(Modifier.height(10.dp))
            if (list.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Bóveda vacía", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list) { e ->
                        val sel = e.id == selectedId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) cs.primaryContainer.copy(alpha = 0.45f) else cs.surface)
                                .clickable { selectedId = e.id }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    e.title.take(1).uppercase(),
                                    color = cs.onPrimary, fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                if (e.username.isNotEmpty()) {
                                    Text(e.username, fontSize = 11.sp,
                                        color = cs.onSurfaceVariant, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (e.hasOtp()) Text("⏱", fontSize = 11.sp, color = cs.primary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outlineVariant))
        Spacer(Modifier.width(14.dp))
        // ---- detalle ----
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (selected == null) {
                Text("Selecciona una entrada",
                    Modifier.align(Alignment.Center), fontSize = 13.sp, color = cs.onSurfaceVariant)
            } else {
                VaultDetail(engine, selected.id, tick)
            }
        }
    }
    if (showNew) VaultDialog(engine) { showNew = false }
}

@Composable
private fun VaultDetail(engine: DesktopEngine, id: Long, tick: Int) {
    val cs = MaterialTheme.colorScheme
    val e = remember(tick, id) { engine.db.vaultAll("main").firstOrNull { it.id == id } }
    if (e == null) return
    var revealed by remember(id) { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    fun copy(text: String) {
        val cb = java.awt.Toolkit.getDefaultToolkit().systemClipboard
        cb.setContents(java.awt.datatransfer.StringSelection(text), null)
        copied = true
    }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(cs.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(e.title.take(1).uppercase(), color = cs.onPrimary,
                                fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(e.title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            color = cs.onSurface, modifier = Modifier.weight(1f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(16.dp))
                    FieldRow("👤 Usuario", e.username) { copy(e.username) }
                    Spacer(Modifier.height(8.dp))
                    FieldRow(
                        "🔑 Contraseña",
                        if (revealed) (Secrets.decrypt(e.passwordEnc) ?: "(no disponible)")
                        else "••••••••••",
                    ) {
                        val p = Secrets.decrypt(e.passwordEnc)
                        if (p != null) copy(p)
                    }
                    TextButton({ revealed = !revealed }) {
                        Text(if (revealed) "🙈 Ocultar" else "👁 Ver", fontSize = 12.sp)
                    }
                    if (e.url.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        FieldRow("🌐 Web", e.url) { copy(e.url) }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (e.hasOtp()) {
                        Spacer(Modifier.height(4.dp))
                        val code = Otp.computeOtp(
                            Secrets.decrypt(e.otpKeyEnc) ?: "",
                            Otp.Cfg.parse(e.otpCfgEnc) ?: Otp.Cfg(),
                        )
                        if (code != null) {
                            FieldRow("⏱ Código OTP", code) { copy(code) }
                            val cfg = Otp.Cfg.parse(e.otpCfgEnc)
                            if (cfg != null && cfg.kind == Otp.Kind.HOTP) {
                                TextButton({
                                    engine.db.vaultNextCounter(e.id)
                                    copy(code)
                                }) { Text("HOTP+", fontSize = 12.sp) }
                            }
                        }
                    }
                    if (e.notes.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(e.notes, fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(
                if (copied) "✓ Copiado al portapapeles" else "",
                fontSize = 12.sp, color = Color(0xFF2E7D32),
                modifier = Modifier.weight(1f),
            )
            TextButton({
                engine.db.deleteVault(e.id)
            }) { Text("🗑 Borrar entrada", fontSize = 13.sp, color = cs.error) }
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String, onCopy: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 11.sp, color = cs.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                value, fontSize = 14.sp,
                fontFamily = if (label.contains("Contraseña") || label.contains("OTP"))
                    FontFamily.Monospace else FontFamily.Default,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onCopy) { Text("Copiar", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun VaultDialog(engine: DesktopEngine, onDismiss: () -> Unit) {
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

// ============================ historial ============================

@Composable
fun HistorySection(engine: DesktopEngine, tick: Int, onOpenInBrowser: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var search by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val list = remember(tick, search) {
        val all = engine.db.history(500)
        if (search.isBlank()) all
        else all.filter {
            it.title.contains(search, true) || it.url.contains(search, true)
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Historial", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
            Spacer(Modifier.width(14.dp))
            OutlinedTextField(
                search, { search = it },
                Modifier.weight(1f).height(50.dp),
                singleLine = true,
                placeholder = { Text("Buscar en el historial…", fontSize = 13.sp) },
                shape = RoundedCornerShape(10.dp),
            )
            Spacer(Modifier.width(10.dp))
            TextButton({ confirmClear = true }) {
                Text("Vaciar", fontSize = 13.sp, color = cs.error)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (list.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🕘", fontSize = 34.sp, color = cs.outline)
                    Spacer(Modifier.height(8.dp))
                    Text("Sin historial", fontSize = 14.sp, color = cs.onSurfaceVariant)
                }
            }
        } else {
            // cabecera de columnas
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text("Página", Modifier.weight(0.42f), fontSize = 11.sp,
                    color = cs.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                Text("URL", Modifier.weight(0.44f), fontSize = 11.sp,
                    color = cs.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                Text("Fecha", fontSize = 11.sp, color = cs.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(list) { h ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { if (h.url.startsWith("http")) onOpenInBrowser(h.url) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            h.title.ifEmpty { h.url }, Modifier.weight(0.42f),
                            fontSize = 13.sp, color = cs.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            h.url, Modifier.weight(0.44f),
                            fontSize = 11.sp, color = cs.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            DateFormat.getDateTimeInstance(
                                DateFormat.SHORT, DateFormat.SHORT).format(Date(h.time)),
                            fontSize = 11.sp, color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Vaciar historial") },
            text = { Text("Se borrará todo el historial de páginas visitadas.") },
            confirmButton = {
                Button({ engine.db.clearHistory(); confirmClear = false }) { Text("Vaciar") }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Cancelar") } },
        )
    }
}
