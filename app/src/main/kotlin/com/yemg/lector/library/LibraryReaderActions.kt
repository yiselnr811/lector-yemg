package com.yemg.lector.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Botones de marcador y nota dentro del lector; solo aparecen si se está leyendo un libro de la biblioteca. */
@Composable
fun LibraryReaderActions(position: Int) {
    val book by ReaderSession.book.collectAsState()
    if (book == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { scope.launch { ReaderSession.addBookmark(context, position); msg = "Marcador guardado." } }) { Text("🔖 Marcador") }
        OutlinedButton(onClick = { dialog = true }) { Text("📝 Nota") }
    }
    msg?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("Nueva nota") },
        text = { OutlinedTextField(value = note, onValueChange = { note = it }, minLines = 3, label = { Text("Nota en esta posición") }) },
        confirmButton = {
            TextButton(onClick = {
                scope.launch { ReaderSession.addNote(context, position, note); note = ""; dialog = false; msg = "Nota guardada." }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancelar") } }
    )
}
