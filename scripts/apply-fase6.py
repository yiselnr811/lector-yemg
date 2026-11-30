#!/usr/bin/env python3
"""Aplica la fase 6 (biblioteca con Room) sobre TU repositorio. Requiere fases 4 y 5.
Uso (desde la raíz del repo):  python3 scripts/apply-fase6.py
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

# --- Gradle: KSP + Room ---
patch("build.gradle.kts", '    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false',
      '    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false\n    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false',
      "com.google.devtools.ksp", "Gradle raíz: plugin KSP")
patch("app/build.gradle.kts", '    id("org.jetbrains.kotlin.plugin.compose")\n}',
      '    id("org.jetbrains.kotlin.plugin.compose")\n    id("com.google.devtools.ksp")\n}', "com.google.devtools.ksp", "Gradle app: plugin KSP")
patch("app/build.gradle.kts", '    testImplementation("junit:junit:4.13.2")',
      '    testImplementation("junit:junit:4.13.2")\n    implementation("androidx.room:room-runtime:2.6.1")\n    implementation("androidx.room:room-ktx:2.6.1")\n    ksp("androidx.room:room-compiler:2.6.1")',
      "androidx.room", "Gradle app: Room")

# --- MainActivity ---
M = "app/src/main/kotlin/com/yemg/lector/MainActivity.kt"
patch(M, "import com.yemg.lector.export.ExportScreen",
      "import com.yemg.lector.export.ExportScreen\nimport com.yemg.lector.library.BookScreen\nimport com.yemg.lector.library.LibraryScreen", "library.LibraryScreen", "MainActivity: imports")
patch(M, "OCR, READER, EXPORT }", "OCR, READER, EXPORT, LIBRARY, BOOK }", "EXPORT, LIBRARY", "MainActivity: pantallas")
patch(M, "    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }",
      "    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }\n    var bookId by rememberSaveable { mutableLongStateOf(0L) }", "var bookId", "MainActivity: libro seleccionado")
patch(M, "            Screen.OCR, Screen.EXPORT -> Screen.PAGES\n            else -> Screen.HOME",
      "            Screen.OCR, Screen.EXPORT -> Screen.PAGES\n            Screen.BOOK -> Screen.LIBRARY\n            else -> Screen.HOME", "Screen.BOOK -> Screen.LIBRARY", "MainActivity: botón atrás")
patch(M, "        Screen.EXPORT -> ExportScreen(vm, onBack = { screen = Screen.PAGES })",
      "        Screen.EXPORT -> ExportScreen(vm, onBack = { screen = Screen.PAGES })\n"
      "        Screen.LIBRARY -> LibraryScreen(vm, onBack = { screen = Screen.HOME },\n            onOpenBook = { bookId = it; screen = Screen.BOOK })\n"
      "        Screen.BOOK -> BookScreen(vm, bookId, onBack = { screen = Screen.LIBRARY },\n            onRead = { screen = Screen.READER }, onSession = { screen = Screen.PAGES })",
      "Screen.LIBRARY -> LibraryScreen", "MainActivity: when(screen)")
patch(M, "onReader: () -> Unit = {}) {", "onReader: () -> Unit = {}, onLibrary: () -> Unit = {}) {", "onLibrary: () -> Unit", "MainActivity: HomeScreen firma")
patch(M, "            onReader = { screen = Screen.READER })",
      "            onReader = { screen = Screen.READER },\n            onLibrary = { screen = Screen.LIBRARY })", "onLibrary = {", "MainActivity: Home -> Biblioteca")
patch(M, "Brush.linearGradient(listOf(Pink, Orange)), onReader)",
      'Brush.linearGradient(listOf(Pink, Orange)), onReader)\n            GradientCard("Biblioteca", "Tus libros, marcadores, notas y progreso", CoolGradient, onLibrary)',
      "Tus libros, marcadores", "MainActivity: tarjeta Biblioteca")

# --- ReaderScreen: marcador/nota y scroll al posicionar ---
R = "app/src/main/kotlin/com/yemg/lector/audio/ReaderScreen.kt"
patch(R, "import com.yemg.lector.ui.ScanGradient", "import com.yemg.lector.library.LibraryReaderActions\nimport com.yemg.lector.ui.ScanGradient",
      "library.LibraryReaderActions", "ReaderScreen: import")
patch(R, '    LaunchedEffect(s.chunkIndex, s.speaking) {\n        if (s.speaking && chunks.isNotEmpty()) listState.animateScrollToItem(s.chunkIndex.coerceIn(0, chunks.size - 1))\n    }',
      '    LaunchedEffect(s.chunkIndex, s.docId) {\n        if (chunks.isNotEmpty()) listState.animateScrollToItem(s.chunkIndex.coerceIn(0, chunks.size - 1))\n    }',
      "LaunchedEffect(s.chunkIndex, s.docId)", "ReaderScreen: scroll al abrir/saltar")
patch(R, '            Text("Velocidad: ', '            LibraryReaderActions(s.position)\n            Text("Velocidad: ', "LibraryReaderActions(s.position)", "ReaderScreen: botones marcador/nota")

if fails:
    print("\nHAY CAMBIOS QUE HACER A MANO (tu archivo difiere del mío):\n")
    print("\n".join(fails)); sys.exit(1)
print("\nFase 6 aplicada.")
