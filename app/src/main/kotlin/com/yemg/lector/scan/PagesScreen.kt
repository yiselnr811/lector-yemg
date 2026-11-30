package com.yemg.lector.scan

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun Thumb(f: File, modifier: Modifier = Modifier) {
    val img by produceState<ImageBitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
        }
    }
    img?.let { Image(it, null, modifier = modifier, contentScale = ContentScale.Crop) }
}

@Composable
fun PagesScreen(vm: ScanViewModel, onAdd: () -> Unit, onOcr: () -> Unit, onBack: () -> Unit,
                onExport: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Inicio") }
            Text("Páginas (${vm.pages.size})", style = MaterialTheme.typography.titleLarge)
        }
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vm.pages.toList(), key = { it.name }) { f ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column {
                        Thumb(f, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)))
                        TextButton(onClick = { vm.deletePage(f) }) { Text("Borrar") }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onAdd, modifier = Modifier.weight(1f)) { Text("＋ Página") }
            Button(enabled = vm.pages.isNotEmpty(), onClick = onOcr, modifier = Modifier.weight(1f)) { Text("Reconocer texto") }
        }
        OutlinedButton(enabled = vm.pages.isNotEmpty(), onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Exportar PDF / TXT / DOCX") }
    }
}
