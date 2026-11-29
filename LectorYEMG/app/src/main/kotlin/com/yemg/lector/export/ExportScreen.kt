package com.yemg.lector.export

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel
import com.yemg.lector.ui.CoolGradient
import com.yemg.lector.ui.Orange
import com.yemg.lector.ui.Pink
import com.yemg.lector.ui.ScanGradient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun Option(title: String, desc: String, enabled: Boolean, brush: Brush, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).alpha(if (enabled) 1f else 0.4f).background(brush)
        .clickable(enabled = enabled, onClick = onClick).padding(18.dp)) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text(desc, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
fun ExportScreen(vm: ScanViewModel, onBack: () -> Unit) {
    val s by ExportController.state.collectAsState()
    val context = LocalContext.current
    var lang by rememberSaveable { mutableStateOf("spa+eng") }
    var pending by remember { mutableStateOf<ExportKind?>(null) }
    val hasPages = vm.pages.isNotEmpty()
    val hasText = vm.ocrText.isNotBlank()
    LaunchedEffect(Unit) { ExportController.clear() }

    fun start(uri: Uri?) {
        val k = pending
        if (uri != null && k != null) ExportController.export(context, vm.gate, k, uri, vm.pages.toList(), vm.ocrText, lang)
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { start(it) }
    val txt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { start(it) }
    val docx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportKind.DOCX.mime)) { start(it) }
    fun pick(kind: ExportKind) {
        pending = kind
        val name = "LECTOR-YEMG-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + "." + kind.ext
        when (kind) { ExportKind.TXT -> txt.launch(name); ExportKind.DOCX -> docx.launch(name); else -> pdf.launch(name) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Atrás") }
            Text("Exportar", style = MaterialTheme.typography.titleLarge)
        }
        if (!hasPages) Text("No hay páginas escaneadas.")
        if (!hasText) Text("Para TXT, DOCX y PDF de texto primero ejecuta el OCR.", color = MaterialTheme.colorScheme.secondary)

        Option("PDF de imágenes", "Las páginas tal como se ven. Archivo pequeño.", hasPages && !s.busy, ScanGradient) { pick(ExportKind.PDF_IMAGES) }
        Option("PDF con texto seleccionable", "Solo el texto del OCR (con tus ediciones), buscable y copiable.", hasText && !s.busy, CoolGradient) { pick(ExportKind.PDF_TEXT) }
        Option("PDF híbrido", "Imagen original + texto invisible para buscar y copiar. Repite el OCR para ubicar cada palabra.", hasPages && !s.busy,
            Brush.linearGradient(listOf(Pink, Orange))) { pick(ExportKind.PDF_HYBRID) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("spa" to "Español", "eng" to "English", "spa+eng" to "Ambos").forEach { (c, l) ->
                FilterChip(selected = lang == c, onClick = { lang = c }, enabled = !s.busy, label = { Text("OCR híbrido: $l") })
            }
        }
        Option("Texto (.txt)", "Texto plano UTF-8.", hasText && !s.busy, CoolGradient) { pick(ExportKind.TXT) }
        Option("Word (.docx)", "Documento editable.", hasText && !s.busy, ScanGradient) { pick(ExportKind.DOCX) }

        if (s.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(s.status) }
        s.done?.let { msg ->
            Text(msg, color = MaterialTheme.colorScheme.secondary)
            s.lastUri?.let { u ->
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, s.mime ?: "*/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                }) { Text("Abrir archivo") }
            }
        }
        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
