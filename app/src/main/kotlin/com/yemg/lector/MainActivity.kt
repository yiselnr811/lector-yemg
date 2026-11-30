package com.yemg.lector

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yemg.lector.audio.ReaderEngine
import com.yemg.lector.audio.ReaderScreen
import com.yemg.lector.export.ExportScreen
import com.yemg.lector.library.BookScreen
import com.yemg.lector.library.LibraryScreen
import com.yemg.lector.ocr.OcrScreen
import com.yemg.lector.scan.CameraScreen
import com.yemg.lector.scan.CropScreen
import com.yemg.lector.scan.PagesScreen
import com.yemg.lector.ui.*

class MainActivity : ComponentActivity() {
    private lateinit var manager: LicenseManager
    private val vm: ScanViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        manager = LicenseManager(applicationContext)
        manager.refresh()
        vm.gate = { manager.requireLicensed() }
        ReaderEngine.init(applicationContext)
        ReaderEngine.gate = { manager.requireLicensed() }
        setContent {
            LectorTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val state by manager.state.collectAsState()
                    val s = state
                    if (s is LicenseState.Active) AppNav(s, vm) else LicenseScreen(manager)
                }
            }
        }
    }
}

enum class Screen { HOME, CAMERA, CROP, PAGES, OCR, READER, EXPORT, LIBRARY, BOOK }

@Composable
fun AppNav(license: LicenseState.Active, vm: ScanViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var bookId by rememberSaveable { mutableLongStateOf(0L) }
    BackHandler(enabled = screen != Screen.HOME) {
        screen = when (screen) {
            Screen.CROP -> { vm.discardCurrent(); Screen.CAMERA }
            Screen.OCR, Screen.EXPORT -> Screen.PAGES
            Screen.BOOK -> Screen.LIBRARY
            else -> Screen.HOME
        }
    }
    when (screen) {
        Screen.HOME -> HomeScreen(license, vm.pages.size,
            onScan = { screen = Screen.CAMERA }, onPages = { screen = Screen.PAGES },
            onReader = { screen = Screen.READER },
            onLibrary = { screen = Screen.LIBRARY })
        Screen.CAMERA -> CameraScreen(vm, pages = vm.pages.size,
            onCaptured = { screen = Screen.CROP }, onFinish = { screen = Screen.PAGES },
            onBack = { screen = Screen.HOME })
        Screen.CROP -> CropScreen(vm, onSaved = { screen = Screen.CAMERA },
            onCancel = { vm.discardCurrent(); screen = Screen.CAMERA })
        Screen.PAGES -> PagesScreen(vm, onAdd = { screen = Screen.CAMERA },
            onOcr = { screen = Screen.OCR }, onBack = { screen = Screen.HOME },
            onExport = { screen = Screen.EXPORT })
        Screen.OCR -> OcrScreen(vm, onBack = { screen = Screen.PAGES },
            onListen = { ReaderEngine.load("Texto OCR", vm.ocrText); screen = Screen.READER },
            onExport = { screen = Screen.EXPORT })
        Screen.EXPORT -> ExportScreen(vm, onBack = { screen = Screen.PAGES })
        Screen.LIBRARY -> LibraryScreen(vm, onBack = { screen = Screen.HOME },
            onOpenBook = { bookId = it; screen = Screen.BOOK })
        Screen.BOOK -> BookScreen(vm, bookId, onBack = { screen = Screen.LIBRARY },
            onRead = { screen = Screen.READER }, onSession = { screen = Screen.PAGES })
        Screen.READER -> ReaderScreen(onBack = { screen = Screen.HOME })
    }
}

@Composable
fun GradientCard(title: String, subtitle: String, brush: Brush, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(brush)
        .clickable(onClick = onClick).padding(22.dp)) {
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text(subtitle, color = Color.White.copy(alpha = 0.88f))
        }
    }
}

@Composable
fun HomeScreen(license: LicenseState.Active, pageCount: Int, onScan: () -> Unit, onPages: () -> Unit,
               onReader: () -> Unit = {}, onLibrary: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Hero("Escanea · Reconoce · Todo sin Internet")
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AssistChip(onClick = {}, label = { Text("Licencia activa · ${license.deviceCode}") })
            GradientCard("Escanear documento", "Cámara, bordes automáticos, perspectiva y mejora", ScanGradient, onScan)
            GradientCard("Lector en voz alta", "Escucha tus textos sin Internet", androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pink, Orange)), onReader)
            GradientCard("Biblioteca", "Tus libros, marcadores, notas y progreso", CoolGradient, onLibrary)
            if (pageCount > 0)
                GradientCard("Mis páginas ($pageCount)", "Revisar, borrar o reconocer texto (OCR)", CoolGradient, onPages)
        }
    }
}
