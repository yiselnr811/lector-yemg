package com.yemg.lector.ocr

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel

private class Highlight(val q: String, val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (q.isBlank()) return TransformedText(text, OffsetMapping.Identity)
        val b = AnnotatedString.Builder(text.text)
        val s = text.text
        var i = 0
        while (true) {
            val k = s.indexOf(q, i, ignoreCase = true)
            if (k < 0) break
            b.addStyle(SpanStyle(background = color), k, k + q.length)
            i = k + q.length
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

private fun countMatches(s: String, q: String): Int {
    if (q.isBlank()) return 0
    var n = 0; var i = 0
    while (true) { val k = s.indexOf(q, i, ignoreCase = true); if (k < 0) break; n++; i = k + q.length }
    return n
}

@Composable
fun OcrScreen(vm: ScanViewModel, onBack: () -> Unit, onListen: () -> Unit = {}, onExport: () -> Unit = {}) {
    var lang by rememberSaveable { mutableStateOf("spa+eng") }
    var query by rememberSaveable { mutableStateOf("") }
    val clip = LocalClipboardManager.current
    val langs = listOf("spa" to "Español", "eng" to "English", "spa+eng" to "Español + English")

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Páginas") }
            Text("Reconocer texto", style = MaterialTheme.typography.titleLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            langs.forEach { (code, label) ->
                FilterChip(selected = lang == code, onClick = { lang = code }, enabled = !vm.ocrBusy, label = { Text(label) })
            }
        }
        Button(enabled = !vm.ocrBusy && vm.pages.isNotEmpty(), onClick = { vm.runOcr(lang) },
            modifier = Modifier.fillMaxWidth()) { Text(if (vm.ocrBusy) "Reconociendo…" else "Iniciar OCR (${vm.pages.size} pág.)") }
        if (vm.ocrBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.ocrStatus.isNotEmpty()) Text(vm.ocrStatus, color = MaterialTheme.colorScheme.secondary)

        if (vm.ocrText.isNotEmpty()) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text("Buscar palabra") },
                supportingText = { if (query.isNotBlank()) Text("${countMatches(vm.ocrText, query)} coincidencias") },
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = vm.ocrText, onValueChange = { vm.ocrText = it },
                visualTransformation = Highlight(query, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                label = { Text("Texto (editable; mantén pulsado para seleccionar y copiar)") },
                modifier = Modifier.weight(1f).fillMaxWidth())
            OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.ocrText)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Copiar todo")
            }
            Button(onClick = onListen, modifier = Modifier.fillMaxWidth()) { Text("🔊 Escuchar") }
            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Exportar…") }
        } else Spacer(Modifier.weight(1f))
    }
}
