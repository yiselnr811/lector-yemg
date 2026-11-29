package com.yemg.lector.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.yemg.lector.ScanViewModel
import java.util.concurrent.Executors

@Composable
fun CameraScreen(vm: ScanViewModel, pages: Int, onCaptured: () -> Unit, onFinish: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    LaunchedEffect(Unit) { if (!hasPerm) launcher.launch(Manifest.permission.CAMERA) }

    if (!hasPerm) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("La cámara es necesaria para escanear. Las imágenes nunca salen del teléfono.")
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Conceder permiso") }
            TextButton(onClick = onBack) { Text("Volver") }
        }
        return
    }

    val exec = remember { Executors.newSingleThreadExecutor() }
    val providerRef = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    DisposableEffect(Unit) { onDispose { providerRef[0]?.unbindAll(); exec.shutdown() } }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var busy by remember { mutableStateOf(false) }
    val main = ContextCompat.getMainExecutor(context)

    Box(Modifier.fillMaxSize().background0()) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    providerRef[0] = provider
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(surfaceProvider) }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                }, main)
            }
        })
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding()) {
            Text("← Inicio", color = Color.White)
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !busy, onClick = {
                busy = true
                imageCapture.takePicture(exec, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val raw = image.toBitmap()
                            val bmp = DocumentProcessor.limit(DocumentProcessor.rotate(raw, image.imageInfo.rotationDegrees), 2600)
                            val corners = DocumentProcessor.detectCorners(bmp)
                            main.execute { vm.startCrop(bmp, corners); busy = false; onCaptured() }
                        } catch (e: Exception) {
                            main.execute { vm.message = "No se pudo procesar la captura"; busy = false }
                        } finally { image.close() }
                    }
                    override fun onError(exception: ImageCaptureException) {
                        main.execute { vm.message = "Error de cámara"; busy = false }
                    }
                })
            }) { Text(if (busy) "Procesando…" else "📷 Capturar") }
            if (pages > 0) OutlinedButton(onClick = onFinish) { Text("Terminar ($pages)", color = Color.White) }
        }
        vm.message?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp)) }
    }
}

private fun Modifier.background0() = this.then(Modifier.background(Color.Black))
