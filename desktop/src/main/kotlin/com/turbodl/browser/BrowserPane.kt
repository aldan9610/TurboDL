package com.turbodl.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbodl.desktop.DesktopEngine
import com.turbodl.model.Task
import com.turbodl.util.Kit

/**
 * 5.2 (F2): el navegador de escritorio — UI consistente con la de Android
 * (misma omnibox con candado, mismas pestañas con título, mismo diálogo de
 * descarga) pero adaptada: tab strip superior con X por pestaña, atajos de
 * teclado (Ctrl+T/Ctrl+W, F5, Alt+Left/Right, Ctrl+L), tooltips en lugar
 * de long-press y foco de teclado real en la omnibox.
 *
 * El render de cada pestaña es un CefBrowser windowed dentro de un
 * SwingPanel (CEF dibuja su propio widget nativo — no es Compose).
 */
@Composable
fun BrowserPane(
    engine: DesktopEngine,
    jcef: JcefEngine,
    model: BrowserModel,
    host: BrowserHost,
    tick: Int,
    onExitToMain: () -> Unit = {},
) {
    // la decisión del usuario sobre la descarga ofertada
    var deciding by remember { mutableStateOf<BrowserModel.DownloadOffer?>(null) }

    // conectar eventos CEF → diálogos/cola
    DisposableEffect(jcef) {
        jcef.onUiTick = { /* Compose ya repinta por tick global */ }
        jcef.onOffer = { offer -> deciding = offer }
        jcef.onIntercept = { url, decision ->
            when (decision) {
                BrowserModel.Decision.TORRENT ->
                    engine.add(url, engine.cats.size - 1)
                else -> {
                    // popup o nueva pestaña: navegar en pestaña nueva
                    val t = model.newTab(url)
                    host.loadIn(t, url)
                }
            }
        }
        onDispose { }
    }

    Column(Modifier.fillMaxSize()) {
        TabStrip(model, tick)
        OmniboxBar(model, jcef, host, tick, onExitToMain)
        Spacer(Modifier.height(1.dp).background(MaterialTheme.colorScheme.outline))

        if (!model.ready) {
            InitPanel(jcef, model)
        } else if (model.tab() == null) {
            NewTabPage(model)
        } else {
            // contenido real: el CefBrowser de la pestaña actual, embebido
            // como componente AWT dentro del SwingPanel de Compose
            val t = model.tab()!!
            val b = remember(t.uid) { host.ensureBrowser(t) }
            if (b != null) {
                SwingPanel(
                    factory = {
                        java.awt.Panel(java.awt.BorderLayout()).apply {
                            add(b.uiComponent, java.awt.BorderLayout.CENTER)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    deciding?.let { offer ->
        DownloadDialog(
            offer = offer,
            onNow = { deciding = null; engine.add(offer.url) },
            onQueue = {
                deciding = null
                // en cola: se añade a la lista y arranca en cola normal
                engine.add(offer.url)
            },
            onDismiss = { deciding = null },
            isStream = model.isStream(offer.url),
        )
    }
}

@Composable
private fun TabStrip(model: BrowserModel, tick: Int) {
    val tabs = remember(tick) { model.tabs.toList() }
    LazyRow(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
        itemsIndexed(tabs) { idx, t ->
            Surface(
                color = if (idx == model.current) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { model.current = idx }
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t.title.ifEmpty { "Nueva pestaña" },
                        maxLines = 1,
                        fontSize = 12.sp,
                        modifier = Modifier.width(160.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton({ model.closeTab(idx) }) { Text("×", fontSize = 13.sp) }
                }
            }
        }
        item {
            TextButton({ model.newTab() }) { Text("+", fontSize = 16.sp) }
        }
    }
}

@Composable
private fun OmniboxBar(
    model: BrowserModel,
    jcef: JcefEngine,
    host: BrowserHost,
    tick: Int,
    onExitToMain: () -> Unit,
) {
    val t = model.tab()
    var text by remember(t?.uid) { mutableStateOf(t?.url ?: "") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // 5.3: botón ⌂ ÚNICO (mismo flujo que el ⌂ de Android): con página
        // activa cierra la pestaña (todo limpio → NewTabPage si era la
        // última); en tab limpia/sin navegar sale a la vista principal.
        TextButton(onClick = {
            val cur = model.tab()
            if (cur != null && cur.url.isNotEmpty() && cur.url != "about:blank") {
                model.closeTab(model.current)
            } else {
                onExitToMain()
            }
        }) { Text("⌂") }
        // atrás/adelante con el historial del modelo
        TextButton(enabled = t != null && model.canBack(t),
            onClick = {
                val target = model.backTarget(t!!)
                if (target != null) { host.back(t); t.histIdx-- }
            }) { Text("←") }
        TextButton(enabled = t != null && model.canForward(t),
            onClick = {
                val target = model.forwardTarget(t!!)
                if (target != null) { host.forward(t); t.histIdx++ }
            }) { Text("→") }
        TextButton(enabled = t != null,
            onClick = { if (t != null) host.reload(t) }) { Text("↻", fontSize = 13.sp) }
        TextButton(enabled = t != null && t.progress in 0..99,
            onClick = { if (t != null) host.stop(t) }) { Text("✕", fontSize = 13.sp) }
        Spacer(Modifier.width(4.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f)
                // 5.3: Enter navega (comportamiento de navegador de escritorio;
                // antes solo el botón "Ir")
                .onPreviewKeyEvent {
                    if (it.key == Key.Enter && it.type == KeyEventType.KeyUp) {
                        val url = model.omniboxToUrl(text)
                        text = url
                        host.loadIn(t ?: model.newTab(), url)
                        true
                    } else false
                },
            singleLine = true,
            leadingIcon = {
                Text(if (model.isSecure(text)) "🔒" else "🔓", fontSize = 12.sp)
            },
            placeholder = { Text("Buscar o escribir dirección…", fontSize = 13.sp) },
        )
        Spacer(Modifier.width(4.dp))
        Button({
            val url = model.omniboxToUrl(text)
            text = url
            host.loadIn(t ?: model.newTab(), url)
        }) { Text("Ir") }
        if (t != null && t.progress in 0..99) {
            Spacer(Modifier.width(6.dp))
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun InitPanel(jcef: JcefEngine, model: BrowserModel) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (model.initFailed.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No se pudo iniciar el navegador", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(model.initFailed.take(300), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Text("La descarga, notas, bóveda e historial siguen funcionando.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Iniciando el navegador (CEF)…", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun NewTabPage(model: BrowserModel) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("TurboDL", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text("Escribe una dirección arriba o pulsa + para abrir una pestaña",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Diálogo de descarga detectada — MISMO flujo que askDownload de Android:
 * Ahora / Cola / elegir calidad si es un stream (m3u8/mpd).
 */
@Composable
fun DownloadDialog(
    offer: BrowserModel.DownloadOffer,
    onNow: () -> Unit,
    onQueue: () -> Unit,
    onDismiss: () -> Unit,
    isStream: Boolean,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Descarga detectada") },
        text = {
            Column {
                Text(offer.suggestedName, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    offer.url.substringAfter("://").take(60) +
                        (if (offer.contentLength > 0) " — ${Kit.fmtBytes(offer.contentLength)}" else ""),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        },
        confirmButton = { Button(onNow) { Text("⬇ Ahora") } },
        dismissButton = {
            Row {
                if (isStream) TextButton(onQueue) { Text("🎚 Calidad…") } else
                    TextButton(onQueue) { Text("⏳ Cola") }
                TextButton(onDismiss) { Text("Cancelar") }
            }
        },
    )
}
