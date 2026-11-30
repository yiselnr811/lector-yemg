package com.yemg.lector.audio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yemg.lector.library.LibraryReaderActions
import com.yemg.lector.ui.ScanGradient

private fun openVoiceSettings(ctx: Context) {
    val tries = listOf(Intent("com.android.settings.TTS_SETTINGS"),
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA), Intent(Settings.ACTION_SETTINGS))
    for (i in tries) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { }
    }
}

@Composable
fun ReaderScreen(onBack: () -> Unit) {
    val s by ReaderEngine.state.collectAsState()
    val context = LocalContext.current
    val clip = LocalClipboardManager.current
    val chunks = remember(s.docId) { ReaderEngine.chunkTexts() }
    val listState = rememberLazyListState()
    var message by remember { mutableStateOf<String?>(null) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var rateUi by remember(s.rate) { mutableFloatStateOf(s.rate) }
    var voiceMenu by remember { mutableStateOf(false) }

    LaunchedEffect(s.chunkIndex, s.docId) {
        if (chunks.isNotEmpty()) listState.animateScrollToItem(s.chunkIndex.coerceIn(0, chunks.size - 1))
    }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ReaderEngine.play() }
    val openTxt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) message = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            if (bytes.size > 5_000_000) "Archivo demasiado grande (máx. 5 MB)."
            else { ReaderEngine.load("Archivo de texto", String(bytes, Charsets.UTF_8)); null }
        }.getOrElse { "No se pudo abrir el archivo." }
    }

    fun togglePlay() {
        if (s.speaking) { ReaderEngine.pause(); return }
        val needsNotif = Build.VERSION.SDK_INT >= 33 && !asked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotif) { asked = true; notif.launch(Manifest.permission.POST_NOTIFICATIONS) } else ReaderEngine.play()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Inicio") }
            Text(s.title.ifBlank { "Lector en voz alta" }, style = MaterialTheme.typography.titleLarge)
        }

        if (chunks.isEmpty()) {
            Text("Abre un texto para escucharlo. También puedes llegar desde el OCR con el botón Escuchar.")
            Button(onClick = { openTxt.launch(arrayOf("text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Abrir archivo .txt") }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                val t = clip.getText()?.text
                if (t.isNullOrBlank()) message = "El portapapeles está vacío." else ReaderEngine.load("Texto pegado", t)
            }) { Text("Pegar texto del portapapeles") }
            Spacer(Modifier.weight(1f))
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(chunks) { i, t ->
                    val current = i == s.chunkIndex
                    Text(t, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { ReaderEngine.seekToOffset(ReaderEngine.chunkStart(i)) }.padding(10.dp))
                }
            }

            val progress = if (s.length > 0) s.position.toFloat() / s.length else 0f
            Slider(value = drag ?: progress, onValueChange = { drag = it }, onValueChangeFinished = {
                drag?.let { ReaderEngine.seekToOffset((it * s.length).toInt()) }; drag = null
            })
            Text("${((drag ?: progress) * 100).toInt()} %  ·  fragmento ${s.chunkIndex + 1} de ${s.chunkCount}",
                style = MaterialTheme.typography.bodySmall)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ReaderEngine.skipChunks(-1) }) { Text("⏮", style = MaterialTheme.typography.headlineSmall) }
                Box(Modifier.size(72.dp).clip(CircleShape).background(ScanGradient).clickable { togglePlay() },
                    contentAlignment = Alignment.Center) {
                    Text(if (s.speaking) "⏸" else "▶", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                }
                TextButton(onClick = { ReaderEngine.skipChunks(1) }) { Text("⏭", style = MaterialTheme.typography.headlineSmall) }
                TextButton(onClick = { ReaderEngine.stop() }) { Text("⏹", style = MaterialTheme.typography.headlineSmall) }
            }

            LibraryReaderActions(s.position)
            Text("Velocidad: ${"%.2f".format(rateUi)}×")
            Slider(value = rateUi, onValueChange = { rateUi = it }, valueRange = 0.5f..2.0f, steps = 5,
                onValueChangeFinished = { ReaderEngine.setRate(rateUi) })

            if (s.voices.isNotEmpty()) {
                Box {
                    OutlinedButton(onClick = { voiceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Voz: " + (s.voices.firstOrNull { it.id == s.voiceId }?.label ?: "—"))
                    }
                    DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                        s.voices.forEach { v ->
                            DropdownMenuItem(text = { Text(v.label) }, onClick = { voiceMenu = false; ReaderEngine.setVoice(v.id) })
                        }
                    }
                }
            }
        }

        if (!s.ready && s.error == null) Text("Preparando voz…")
        if (!s.hasVoices || (s.ready && s.voices.isEmpty())) {
            OutlinedButton(onClick = { openVoiceSettings(context) }, modifier = Modifier.fillMaxWidth()) { Text("Abrir ajustes de voz") }
        }
        (s.error ?: message)?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
    }
}
