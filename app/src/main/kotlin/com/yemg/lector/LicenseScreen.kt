package com.yemg.lector

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.yemg.lector.license.Reason
import com.yemg.lector.ui.BrandGradient

fun reasonText(r: Reason) = when (r) {
    Reason.MALFORMED -> "La clave está incompleta o mal escrita."
    Reason.UNSUPPORTED_VERSION -> "Versión de licencia no soportada."
    Reason.BAD_SIGNATURE -> "Clave no válida para este teléfono: está alterada o no la emitió el administrador."
    Reason.WRONG_APP -> "La licencia es de otra aplicación."
    Reason.WRONG_APP_CERT -> "La APK no está firmada con el certificado esperado."
    Reason.WRONG_DEVICE -> "Esta licencia pertenece a otro teléfono."
}

@Composable
fun Hero(subtitle: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(BrandGradient)
    ) {
        Column(Modifier.statusBarsPadding().padding(24.dp)) {
            Text(
                "TEXLORA",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(subtitle, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

private fun createRequestQr(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(
        text,
        BarcodeFormat.QR_CODE,
        900,
        900,
        mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
    )

    return Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until 900) {
            for (y in 0 until 900) {
                setPixel(
                    x,
                    y,
                    if (matrix[x, y]) android.graphics.Color.BLACK
                    else android.graphics.Color.WHITE
                )
            }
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
    var requestJson by remember { mutableStateOf<String?>(null) }
    var showRequestQr by remember { mutableStateOf(false) }

    val requestBitmap = remember(requestJson) {
        requestJson?.let { runCatching { createRequestQr(it) }.getOrNull() }
    }

    fun tryActivate(text: String) {
        message = when (val s = manager.activate(text)) {
            is LicenseState.Active -> "Licencia activada correctamente."
            is LicenseState.Rejected -> reasonText(s.reason)
            else -> "No se pudo validar la clave."
        }
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                val bytes = context.contentResolver
                    .openInputStream(uri)!!
                    .use { it.readBytes() }

                if (bytes.size > 15_000_000) null
                else QrDecoder.fromImageBytes(bytes)
            }.getOrNull()

            if (text == null) {
                message = "No encontré un código QR en esa imagen."
            } else {
                tryActivate(text)
            }
        }
    }

    val saveRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write((requestJson ?: error("Solicitud no disponible"))
                        .toByteArray(Charsets.UTF_8))
                } ?: error("No se pudo abrir el archivo.")
            }

            message = if (saved.isSuccess) {
                "Solicitud TEXLORA guardada correctamente."
            } else {
                "Error al guardar: ${saved.exceptionOrNull()?.message ?: "desconocido"}"
            }
        }
    }

    if (scanning) {
        BackHandler { scanning = false }
        QrScanScreen(
            onResult = {
                scanning = false
                tryActivate(it)
            },
            onBack = { scanning = false }
        )
        return
    }

    if (showRequestQr && requestBitmap != null) {
        AlertDialog(
            onDismissRequest = { showRequestQr = false },
            title = { Text("Solicitud de activación TEXLORA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        bitmap = requestBitmap.asImageBitmap(),
                        contentDescription = "QR con la solicitud firmada de TEXLORA",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Este QR contiene los datos de activación y la firma del dispositivo."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showRequestQr = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
    ) {
        Hero("Activación y licencia")

        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (val s = state) {
                is LicenseState.Active -> {
                    Text("Licencia activada correctamente.")
                    Text("Titular: ${s.holder}")
                    Text("ID de licencia: ${s.licenseId}")
                }

                else -> {
                    if (s is LicenseState.MasterKeyMissing) {
                        Text(
                            "No se encuentra la clave pública maestra. " +
                                "Puedes generar y enviar tu solicitud, pero no activar licencias " +
                                "hasta corregir esta configuración.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        "1. Genera tu solicitud de activación",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "TEXLORA preparará un archivo firmado con la identidad criptográfica " +
                            "de esta instalación."
                    )

                    Button(
                        onClick = {
                            runCatching {
                                manager.createActivationRequest().toJson()
                            }.onSuccess {
                                requestJson = it
                                message = "Solicitud generada y firmada correctamente."
                            }.onFailure {
                                message = "No se pudo generar la solicitud: " +
                                    (it.message ?: "error desconocido")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Generar solicitud")
                    }

                    if (requestJson != null) {
                        Text(
                            "Solicitud lista para enviar",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedButton(
                            onClick = { showRequestQr = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mostrar QR de solicitud")
                        }

                        OutlinedButton(
                            onClick = {
                                clip.setText(AnnotatedString(requestJson!!))
                                message = "Solicitud completa copiada."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Copiar solicitud")
                        }

                        OutlinedButton(
                            onClick = {
                                saveRequest.launch(
                                    "TEXLORA-${code.replace(" ", "")}.yemgreq"
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Guardar archivo .yemgreq")
                        }

                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "Solicitud de licencia TEXLORA")
                                    putExtra(Intent.EXTRA_TEXT, requestJson)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, "Enviar solicitud TEXLORA")
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Compartir solicitud")
                        }

                        SelectionContainer {
                            Text(
                                requestJson!!,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    HorizontalDivider()

                    Text(
                        "ID informativo del dispositivo",
                        style = MaterialTheme.typography.titleSmall
                    )

                    SelectionContainer {
                        Text(
                            code,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        "Este ID sirve como referencia. Para emitir la licencia debes enviar " +
                            "la solicitud completa, no solamente este código."
                    )

                    HorizontalDivider()

                    Text(
                        "2. Recibe e instala tu licencia",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Button(
                        onClick = { scanning = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Escanear QR de licencia")
                    }

                    OutlinedButton(
                        onClick = { pickImage.launch(arrayOf("image/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Elegir imagen del QR")
                    }

                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        label = { Text("Pegar o escribir la licencia") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = key.isNotBlank(),
                        onClick = { tryActivate(key) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Activar licencia")
                    }

                    if (s is LicenseState.Rejected) {
                        Text(
                            "Licencia rechazada: ${reasonText(s.reason)}",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            message?.let {
                Text(it, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
