package com.yemg.lector

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yemg.lector.license.Reason
import com.yemg.lector.ui.BrandGradient

fun reasonText(r: Reason) = when (r) {
    Reason.MALFORMED -> "La clave está incompleta o mal escrita."
    Reason.UNSUPPORTED_VERSION -> "Versión de licencia no soportada."
    Reason.BAD_SIGNATURE -> "Clave no válida para este teléfono: es de otro dispositivo, está alterada o no la emitió el administrador."
    Reason.WRONG_APP -> "La licencia es de otra aplicación."
    Reason.WRONG_APP_CERT -> "La APK no está firmada con el certificado esperado."
    Reason.WRONG_DEVICE -> "Esta licencia pertenece a otro teléfono."
}

@Composable
fun Hero(subtitle: String) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
        .background(BrandGradient)) {
        Column(Modifier.statusBarsPadding().padding(24.dp)) {
            Text("LECTOR YEMG", style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black, color = Color.White)
            Text(subtitle, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
fun LicenseScreen(manager: LicenseManager) {
    val state by manager.state.collectAsState()
    val context = LocalContext.current
    val clip = LocalClipboardManager.current
    val code = remember { manager.deviceCode() }
    var key by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }

    fun tryActivate(text: String) {
        message = when (val s = manager.activate(text)) {
            is LicenseState.Active -> "Licencia activada."
            is LicenseState.Rejected -> reasonText(s.reason)
            else -> "No se pudo validar la clave."
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (bytes.size > 15_000_000) null else QrDecoder.fromImageBytes(bytes)
            }.getOrNull()
            if (text == null) message = "No encontré un código QR en esa imagen." else tryActivate(text)
        }
    }

    if (scanning) {
        BackHandler { scanning = false }
        QrScanScreen(onResult = { scanning = false; tryActivate(it) }, onBack = { scanning = false })
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Hero("Activación")
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (val s = state) {
                is LicenseState.Active -> Text("Licencia activada.")
                is LicenseState.MasterKeyMissing ->
                    Text("Esta compilación no incluye la clave pública maestra (assets/master_public.b64).")
                else -> {
                    Text("1. Envía este ID al administrador:")
                    SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { clip.setText(AnnotatedString(code)); message = "ID copiado." }) { Text("Copiar ID") }
                        Button(onClick = {
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "Mi ID de LECTOR YEMG: $code")
                            }
                            context.startActivity(Intent.createChooser(i, "Enviar ID"))
                        }) { Text("Compartir ID") }
                    }
                    Text("2. Recibirás un código QR o una clave. Actívala aquí:")
                    Button(onClick = { scanning = true }, modifier = Modifier.fillMaxWidth()) { Text("Escanear código QR") }
                    OutlinedButton(onClick = { pickImage.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Elegir imagen del QR")
                    }
                    OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("O pega / escribe la clave") },
                        minLines = 3, modifier = Modifier.fillMaxWidth())
                    Button(enabled = key.isNotBlank(), onClick = { tryActivate(key) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Activar con clave")
                    }
                    if (s is LicenseState.Rejected) Text("Licencia guardada rechazada: ${reasonText(s.reason)}")
                }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
        }
    }
}
