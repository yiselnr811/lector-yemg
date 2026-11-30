package com.yemg.lector.library

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun PageImage(f: File) {
    val img by produceState<ImageBitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
        }
    }
    img?.let { Image(it, null, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth()) }
}

@Composable
fun BookScreen(vm: ScanViewModel, bookId: Long, onBack: () -> Unit, onRead: () -> Unit, onSession: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { LibraryRepository.get(context) }
    val scope = rememberCoroutineScope()
    val book by remember(bookId) { repo.bookFlow(bookId) }.collectAsState(null)
    val marks by remember(bookId) { repo.bookmarks(bookId) }.collectAsState(emptyList())
    val notes by remember(bookId) { repo.notes(bookId) }.collectAsState(emptyList())

    var message by remember { mutableStateOf<String?>(null) }
    var pageFiles by remember { mutableStateOf<List<File>?>(null) }
    var editText by remember { mutableStateOf<String?>(null) }
    var metaDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var noteEdit by remember { mutableStateOf<NoteEntity?>(null) }
    var newNote by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }
    var mTitle by remember { mutableStateOf("") }
    var mAuthor by remember { mutableStateOf("") }

    val b = book
    if (b == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Biblioteca") }
            Text("Cargando…")
        }
        return
    }

    fun openAt(offset: Int) {
        scope.launch {
            try {
                vm.gate()
                val text = repo.loadText(b.id)
                if (text.isBlank()) message = "Este libro no tiene texto. Cárgalo en la sesión, ejecuta el OCR y guárdalo."
                else { ReaderSession.open(context, b.id, b.title, text, offset); onRead() }
            } catch (e: SecurityException) { message = "Licencia no válida" }
        }
    }

    // --- visor de páginas a pantalla completa ---
    pageFiles?.let { files ->
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
            TextButton(onClick = { pageFiles = null }) { Text("← Cerrar visor") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) { items(files, key = { it.name }) { PageImage(it) } }
        }
        return
    }
    // --- editor de texto a pantalla completa ---
    editText?.let { current ->
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Editar texto", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = current, onValueChange = { editText = it }, modifier = Modifier.weight(1f).fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { editText = null }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                Button(onClick = { scope.launch { repo.saveText(b.id, current); editText = null; message = "Texto guardado." } },
                    modifier = Modifier.weight(1f)) { Text("Guardar") }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Text("← Biblioteca") }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CoverImage(b.coverPath, b.title, Modifier.size(100.dp, 140.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (b.author.isNotBlank()) Text(b.author)
                val pct = if (b.textLength > 0) (b.progress * 100L / b.textLength).toInt().coerceIn(0, 100) else 0
                Text("${b.pageCount} pág. · $pct % leído", style = MaterialTheme.typography.bodySmall)
                if (b.textLength > 0) LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Row {
                    TextButton(onClick = { scope.launch { repo.setFavorite(b.id, !b.favorite) } }) { Text(if (b.favorite) "★ Favorito" else "☆ Favorito") }
                }
            }
        }
        Button(onClick = { openAt(b.progress) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (b.progress > 0) "▶ Continuar leyendo / escuchando" else "▶ Leer / escuchar")
        }
        if (b.pageCount > 0) OutlinedButton(onClick = { scope.launch { pageFiles = repo.pageFiles(b.id) } }, modifier = Modifier.fillMaxWidth()) { Text("Ver páginas") }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                val t = repo.loadText(b.id)
                if (t.length > 200_000) message = "El texto es muy largo para editarlo aquí (máx. 200 000 caracteres)." else editText = t
            }
        }) { Text("Editar texto") }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch { val n = repo.restoreToSession(b.id, vm); message = "Cargado en la sesión ($n pág.)."; onSession() }
        }) { Text("Cargar en la sesión (OCR / exportar)") }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { mTitle = b.title; mAuthor = b.author; metaDialog = true }) { Text("Título y autor") }
            OutlinedButton(onClick = { deleteDialog = true }) { Text("Borrar libro") }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

        Text("Marcadores (${marks.size})", style = MaterialTheme.typography.titleMedium)
        if (marks.isEmpty()) Text("Añádelos desde el lector con 🔖.", style = MaterialTheme.typography.bodySmall)
        marks.forEach { m ->
            Row(Modifier.fillMaxWidth().clickable { openAt(m.charOffset) }, verticalAlignment = Alignment.CenterVertically) {
                Text("🔖 ${m.label}", Modifier.weight(1f))
                TextButton(onClick = { scope.launch { repo.deleteBookmark(m.id) } }) { Text("✕") }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Notas (${notes.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { noteText = ""; newNote = true }) { Text("＋ Nota") }
        }
        notes.forEach { n ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("📝 ${n.body}", Modifier.weight(1f).clickable { openAt(n.charOffset) })
                TextButton(onClick = { noteText = n.body; noteEdit = n }) { Text("✎") }
                TextButton(onClick = { scope.launch { repo.deleteNote(n.id) } }) { Text("✕") }
            }
        }
    }

    if (metaDialog) AlertDialog(
        onDismissRequest = { metaDialog = false }, title = { Text("Título y autor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = mTitle, onValueChange = { mTitle = it }, singleLine = true, label = { Text("Título") })
                OutlinedTextField(value = mAuthor, onValueChange = { mAuthor = it }, singleLine = true, label = { Text("Autor") })
            }
        },
        confirmButton = { TextButton(onClick = { scope.launch { repo.updateMeta(b.id, mTitle, mAuthor); metaDialog = false } }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = { metaDialog = false }) { Text("Cancelar") } })

    if (deleteDialog) AlertDialog(
        onDismissRequest = { deleteDialog = false }, title = { Text("¿Borrar este libro?") },
        text = { Text("Se eliminan sus páginas, texto, marcadores y notas. No se puede deshacer.") },
        confirmButton = { TextButton(onClick = { scope.launch { repo.deleteBook(b.id); deleteDialog = false; onBack() } }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("Cancelar") } })

    if (newNote || noteEdit != null) AlertDialog(
        onDismissRequest = { newNote = false; noteEdit = null },
        title = { Text(if (noteEdit != null) "Editar nota" else "Nueva nota") },
        text = { OutlinedTextField(value = noteText, onValueChange = { noteText = it }, minLines = 3, label = { Text("Nota") }) },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val editing = noteEdit
                    if (noteText.isNotBlank()) { if (editing != null) repo.updateNote(editing.id, noteText) else repo.addNote(b.id, b.progress, noteText) }
                    newNote = false; noteEdit = null
                }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = { newNote = false; noteEdit = null }) { Text("Cancelar") } })
}
