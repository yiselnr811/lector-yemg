#!/usr/bin/env python3
"""Aplica la fase 4 (audio) sobre TU repositorio sin pisar tus correcciones.
Uso (desde la raíz del repo):  python3 scripts/apply-fase4.py
Si un ancla no coincide, imprime exactamente qué añadir a mano."""
import pathlib, sys
fails = []

def patch(path, old, new, marker, desc):
    p = pathlib.Path(path)
    if not p.exists():
        fails.append(f"{path}: no existe ({desc})"); return
    s = p.read_text()
    if marker in s:
        print(f"= {desc}: ya aplicado"); return
    if old not in s:
        fails.append(f"{path}: {desc}\n--- añade a mano: ---\n{new}\n"); return
    p.write_text(s.replace(old, new, 1)); print(f"+ {desc}")

M = "app/src/main/kotlin/com/yemg/lector/MainActivity.kt"
patch(M, "import com.yemg.lector.ocr.OcrScreen",
      "import com.yemg.lector.audio.ReaderEngine\nimport com.yemg.lector.audio.ReaderScreen\nimport com.yemg.lector.ocr.OcrScreen",
      "audio.ReaderEngine", "MainActivity: imports")
patch(M, "        vm.gate = { manager.requireLicensed() }",
      "        vm.gate = { manager.requireLicensed() }\n        ReaderEngine.init(applicationContext)\n        ReaderEngine.gate = { manager.requireLicensed() }",
      "ReaderEngine.init", "MainActivity: iniciar motor de voz")
patch(M, "enum class Screen { HOME, CAMERA, CROP, PAGES, OCR }",
      "enum class Screen { HOME, CAMERA, CROP, PAGES, OCR, READER }", "OCR, READER", "MainActivity: pantalla READER")
patch(M, "            onScan = { screen = Screen.CAMERA }, onPages = { screen = Screen.PAGES })",
      "            onScan = { screen = Screen.CAMERA }, onPages = { screen = Screen.PAGES },\n            onReader = { screen = Screen.READER })",
      "onReader = {", "MainActivity: navegación a lector")
patch(M, "        Screen.OCR -> OcrScreen(vm, onBack = { screen = Screen.PAGES })",
      "        Screen.OCR -> OcrScreen(vm, onBack = { screen = Screen.PAGES },\n            onListen = { ReaderEngine.load(\"Texto OCR\", vm.ocrText); screen = Screen.READER })\n        Screen.READER -> ReaderScreen(onBack = { screen = Screen.HOME })",
      "Screen.READER ->", "MainActivity: when(screen)")
patch(M, "fun HomeScreen(license: LicenseState.Active, pageCount: Int, onScan: () -> Unit, onPages: () -> Unit) {",
      "fun HomeScreen(license: LicenseState.Active, pageCount: Int, onScan: () -> Unit, onPages: () -> Unit,\n               onReader: () -> Unit = {}) {",
      "onReader: () -> Unit", "MainActivity: HomeScreen firma")
patch(M, 'GradientCard("Escanear documento", "Cámara, bordes automáticos, perspectiva y mejora", ScanGradient, onScan)',
      'GradientCard("Escanear documento", "Cámara, bordes automáticos, perspectiva y mejora", ScanGradient, onScan)\n            GradientCard("Lector en voz alta", "Escucha tus textos sin Internet", androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pink, Orange)), onReader)',
      "Lector en voz alta", "MainActivity: tarjeta de inicio")

O = "app/src/main/kotlin/com/yemg/lector/ocr/OcrScreen.kt"
patch(O, "fun OcrScreen(vm: ScanViewModel, onBack: () -> Unit) {",
      "fun OcrScreen(vm: ScanViewModel, onBack: () -> Unit, onListen: () -> Unit = {}) {", "onListen", "OcrScreen: firma")
patch(O, 'Text("Copiar todo")\n            }',
      'Text("Copiar todo")\n            }\n            Button(onClick = onListen, modifier = Modifier.fillMaxWidth()) { Text("🔊 Escuchar") }',
      "🔊 Escuchar", "OcrScreen: botón Escuchar")

A = "app/src/main/AndroidManifest.xml"
patch(A, '<uses-feature android:name="android.hardware.camera" android:required="false" />',
      '<uses-feature android:name="android.hardware.camera" android:required="false" />\n'
      '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />\n'
      '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />\n'
      '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n'
      '    <queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>',
      "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "Manifest: permisos y queries TTS")
patch(A, "    </application>",
      '        <service android:name=".audio.ReaderService" android:exported="false"\n            android:foregroundServiceType="mediaPlayback" />\n    </application>',
      "audio.ReaderService", "Manifest: servicio de lectura")

patch("app/build.gradle.kts", '    implementation(project(":license-core"))',
      '    implementation(project(":license-core"))\n    testImplementation("junit:junit:4.13.2")', "junit:junit", "Gradle: junit")
patch(".github/workflows/build.yml", "gradle :license-core:test --no-daemon",
      "gradle :license-core:test :app:testDebugUnitTest --no-daemon", "testDebugUnitTest", "CI: pruebas de la app")

if fails:
    print("\nHAY CAMBIOS QUE HACER A MANO (tu archivo difiere del mío):\n")
    print("\n".join(fails)); sys.exit(1)
print("\nFase 4 aplicada.")
