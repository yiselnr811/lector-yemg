package com.yemg.lector.library

import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel
import com.yemg.lector.ui.ScanGradient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CoverImage(path: String?, title: String, modifier: Modifier = Modifier) {
    val img by produceState<ImageBitmap?>(null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }
    Box(modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        val i = img
        if (i != null) Image(i, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(ScanGradient), contentAlignment = Alignment.Center) {
            Text(title.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

private fun percent(b: BookEntity) = if (b.textLength > 0) (b.progress * 100L / b.textLength).toInt().coerceIn(0, 100) else 0
private val dateFmt get() = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

@Composable
private fun BookCard(b: BookEntity, onClick: () -> Unit, onFav: () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CoverImage(b.coverPath, b.title, Modifier.size(64.dp, 88.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2)
                if (b.author.isNotBlank()) Text(b.author, style = MaterialTheme.typography.bodyMedium)
                Text("${b.pageCount} pág. · ${percent(b)} % leído", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onFav) { Text(if (b.favorite) "★" else "☆", style = MaterialTheme.typography.headlineSmall) }
        }
    }
}

@Composable
fun LibraryScreen(vm: ScanViewModel, onBack: () -> Unit, onOpenBook: (Long) -> Unit) {
    val context = LocalContext.current
    val repo = remember { LibraryRepository.get(context) }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var clearAfter by remember { mutableStateOf(true) }

    val books by remember(query) { if (query.isBlank()) repo.books() else repo.search(query.trim()) }.collectAsState(emptyList())
    val favs by remember { repo.favorites() }.collectAsState(emptyList())
    val history by remember { repo.history() }.collectAsState(emptyList())

    val importTxt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = try {
                vm.gate()
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                if (bytes.size > 5_000_000) "Archivo demasiado grande (máx. 5 MB)."
                else {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    repo.saveBook(name?.substringBeforeLast('.') ?: "Texto importado", "", emptyList(), String(bytes, Charsets.UTF_8))
                    "Texto añadido a la biblioteca."
                }
            } catch (e: SecurityException) { "Licencia no válida" } catch (e: Exception) { "No se pudo importar: ${e.message}" }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Inicio") }
            Text("Biblioteca", style = MaterialTheme.typography.titleLarge)
        }
        if (vm.pages.isNotEmpty() || vm.ocrText.isNotBlank()) {
            Button(onClick = { dialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text("＋ Guardar escaneo actual (${vm.pages.size} pág.)")
            }
        }
        OutlinedButton(onClick = { importTxt.launch(arrayOf("text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importar texto (.txt)") }
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Buscar por título o autor") },
            modifier = Modifier.fillMaxWidth())
        TabRow(selectedTabIndex = tab) {
            listOf("Libros", "Favoritos", "Historial").forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

        when (tab) {
            2 -> {
                if (history.isNotEmpty()) TextButton(onClick = { scope.launch { repo.clearHistory() } }) { Text("Borrar historial") }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(history, key = { it.id }) { h ->
                        Column(Modifier.fillMaxWidth().clickable { onOpenBook(h.bookId) }.padding(8.dp)) {
                            Text(h.title, fontWeight = FontWeight.Bold)
                            Text("Abierto · ${dateFmt.format(Date(h.happenedAt))}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            else -> {
                val list = if (tab == 1) favs.filter { query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true) } else books
                if (list.isEmpty()) Text(if (tab == 1) "Aún no tienes favoritos." else "La biblioteca está vacía. Guarda un escaneo o importa un texto.")
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { b ->
                        BookCard(b, onClick = { onOpenBook(b.id) }, onFav = { scope.launch { repo.setFavorite(b.id, !b.favorite) } })
                    }
                }
            }
        }
    }

    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("Guardar en la biblioteca") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("Título") })
                OutlinedTextField(value = author, onValueChange = { author = it }, singleLine = true, label = { Text("Autor") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearAfter, onCheckedChange = { clearAfter = it })
                    Text("Vaciar la sesión actual al guardar")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        vm.gate()
                        repo.saveBook(title, author, vm.pages.toList(), vm.ocrText)
                        if (clearAfter) { vm.pages.toList().forEach { vm.deletePage(it) }; vm.ocrText = "" }
                        title = ""; author = ""; dialog = false; message = "Guardado en la biblioteca."
                    } catch (e: SecurityException) { message = "Licencia no válida"; dialog = false }
                    catch (e: Exception) { message = "No se pudo guardar: ${e.message}"; dialog = false }
                }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancelar") } }
    )
}
