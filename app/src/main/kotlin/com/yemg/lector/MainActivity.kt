package com.yemg.lector

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yemg.lector.license.Reason

class MainActivity : ComponentActivity() {
    private lateinit var manager: LicenseManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        manager = LicenseManager(applicationContext)
        manager.refresh()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { LicenseScreen(manager) }
            }
        }
    }
}

private fun reasonText(r: Reason) = when (r) {
    Reason.MALFORMED -> "El archivo no es una licencia válida."
    Reason.UNSUPPORTED_VERSION -> "Versión de licencia no soportada."
    Reason.BAD_SIGNATURE -> "Firma inválida: el archivo fue modificado o no lo emitió el administrador."
    Reason.WRONG_APP -> "La licencia es de otra aplicación."
    Reason.WRONG_APP_CERT -> "La APK no está firmada con el certificado esperado."
    Reason.WRONG_DEVICE -> "Esta licencia pertenece a otro teléfono."
}

@Composable
fun LicenseScreen(manager: LicenseManager) {
    val state by manager.state.collectAsState()
    val context = LocalContext.current
    val code = remember { manager.deviceCode() }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val text = pending
        if (uri != null && text != null) {
            message = runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
                "Solicitud exportada. Envíala al administrador."
            }.getOrElse { "No se pudo guardar la solicitud." }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            message = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (bytes.size > 65_536) error("grande")
                when (val s = manager.importLicense(String(bytes))) {
                    is LicenseState.Active -> "Licencia activada."
                    is LicenseState.Rejected -> reasonText(s.reason)
                    else -> "No se pudo validar la licencia."
                }
            }.getOrElse { "Archivo no válido." }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).statusBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("LECTOR YEMG", style = MaterialTheme.typography.headlineMedium)
        when (val s = state) {
            is LicenseState.Active -> {
                Text("Licencia activa", style = MaterialTheme.typography.titleMedium)
                Text("Titular: ${s.holder}\nID: ${s.licenseId}\nDispositivo: ${s.deviceCode}")
                Text("Las funciones de escáner, OCR, audio, PDF y biblioteca se añaden en las siguientes fases.")
            }
            is LicenseState.MasterKeyMissing ->
                Text("Esta compilación no incluye la clave pública maestra (app/src/main/assets/master_public.b64).")
            else -> {
                Text("Activación requerida", style = MaterialTheme.typography.titleMedium)
                Text("Código de dispositivo:")
                SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall) }
                if (s is LicenseState.Rejected) Text("Licencia guardada rechazada: ${reasonText(s.reason)}")
                Button(onClick = { pending = manager.createRequestJson(); export.launch("lector-yemg-$code.yemgreq") },
                    modifier = Modifier.fillMaxWidth()) { Text("Exportar solicitud de activación") }
                OutlinedButton(onClick = { import.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()) { Text("Importar licencia") }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}
