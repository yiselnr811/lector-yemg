package com.yemg.lector.scan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yemg.lector.ScanViewModel
import kotlin.math.min
import kotlin.math.roundToInt
import android.graphics.PointF

@Composable
fun CropScreen(vm: ScanViewModel, onSaved: () -> Unit, onCancel: () -> Unit) {
    val bmp = vm.captured
    if (bmp == null) { LaunchedEffect(Unit) { onCancel() }; return }
    val preview = vm.preview

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {

        if (preview == null) {
            Text("Ajusta las 4 esquinas del documento", style = MaterialTheme.typography.titleMedium)
            var box by remember { mutableStateOf(IntSize.Zero) }
            val img = remember(bmp) { bmp.asImageBitmap() }
            val pink = MaterialTheme.colorScheme.secondary
            val scale = if (box.width == 0) 1f else min(box.width.toFloat() / bmp.width, box.height.toFloat() / bmp.height)
            val offX = (box.width - bmp.width * scale) / 2f
            val offY = (box.height - bmp.height * scale) / 2f

            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it }
                .pointerInput(bmp, box) {
                    var active = -1
                    detectDragGestures(
                        onDragStart = { p ->
                            val pts = vm.corners.map { Offset(it.x * scale + offX, it.y * scale + offY) }
                            val idx = pts.indices.minByOrNull { (pts[it] - p).getDistance() } ?: -1
                            active = if (idx >= 0 && (pts[idx] - p).getDistance() < 100f) idx else -1
                        },
                        onDrag = { change, drag ->
                            if (active >= 0) {
                                change.consume()
                                val list = vm.corners.toMutableList()
                                val c = list[active]
                                list[active] = PointF(
                                    (c.x + drag.x / scale).coerceIn(0f, bmp.width.toFloat()),
                                    (c.y + drag.y / scale).coerceIn(0f, bmp.height.toFloat()))
                                vm.corners = list
                            }
                        },
                        onDragEnd = { active = -1 }, onDragCancel = { active = -1 })
                }) {
                if (box.width > 0) Canvas(Modifier.fillMaxSize()) {
                    drawImage(img, dstOffset = IntOffset(offX.roundToInt(), offY.roundToInt()),
                        dstSize = IntSize((bmp.width * scale).roundToInt(), (bmp.height * scale).roundToInt()))
                    val pts = vm.corners.map { Offset(it.x * scale + offX, it.y * scale + offY) }
                    if (pts.size == 4) {
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y); lineTo(pts[3].x, pts[3].y); close()
                        }
                        drawPath(path, Color.Cyan.copy(alpha = 0.22f))
                        drawPath(path, pink, style = Stroke(width = 5f))
                        pts.forEach { drawCircle(Color.White, 24f, it); drawCircle(pink, 17f, it) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Descartar") }
                Button(enabled = !vm.busy, onClick = { vm.applyCrop() }, modifier = Modifier.weight(1f)) {
                    Text(if (vm.busy) "Procesando…" else "Recortar")
                }
            }
        } else {
            Text("Vista previa", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(preview.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize())
                if (vm.busy) CircularProgressIndicator()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.rotate(-90) }) { Text("⟲ 90°") }
                OutlinedButton(onClick = { vm.rotate(90) }) { Text("⟳ 90°") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PageFilter.entries.forEach { f ->
                    FilterChip(selected = vm.filter == f, onClick = { vm.updateFilter(f) }, label = { Text(f.label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.backToCrop() }, modifier = Modifier.weight(1f)) { Text("← Esquinas") }
                Button(enabled = !vm.busy, onClick = { vm.savePage(onSaved) }, modifier = Modifier.weight(1f)) {
                    Text("Agregar página")
                }
            }
        }
    }
}
