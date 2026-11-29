#!/usr/bin/env python3
"""Aplica la fase 5 (exportación PDF/TXT/DOCX) sobre TU repositorio. Requiere la fase 4 aplicada.
Uso (desde la raíz del repo):  python3 scripts/apply-fase5.py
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
if "ReaderEngine" not in pathlib.Path(M).read_text():
    print("AVISO: no encuentro la fase 4 en MainActivity.kt; aplícala antes (scripts/apply-fase4.py).")
patch(M, "import com.yemg.lector.audio.ReaderScreen",
      "import com.yemg.lector.audio.ReaderScreen\nimport com.yemg.lector.export.ExportScreen", "export.ExportScreen", "MainActivity: import")
patch(M, "OCR, READER }", "OCR, READER, EXPORT }", "READER, EXPORT", "MainActivity: pantalla EXPORT")
patch(M, "            Screen.OCR -> Screen.PAGES\n            else -> Screen.HOME",
      "            Screen.OCR, Screen.EXPORT -> Screen.PAGES\n            else -> Screen.HOME", "Screen.OCR, Screen.EXPORT", "MainActivity: botón atrás")
patch(M, "onOcr = { screen = Screen.OCR }, onBack = { screen = Screen.HOME })",
      "onOcr = { screen = Screen.OCR }, onBack = { screen = Screen.HOME },\n            onExport = { screen = Screen.EXPORT })", "onExport = { screen = Screen.EXPORT })", "MainActivity: Pages -> Exportar")
patch(M, 'onListen = { ReaderEngine.load("Texto OCR", vm.ocrText); screen = Screen.READER })',
      'onListen = { ReaderEngine.load("Texto OCR", vm.ocrText); screen = Screen.READER },\n            onExport = { screen = Screen.EXPORT })\n        Screen.EXPORT -> ExportScreen(vm, onBack = { screen = Screen.PAGES })',
      "Screen.EXPORT -> ExportScreen", "MainActivity: OCR -> Exportar y when(screen)")

P = "app/src/main/kotlin/com/yemg/lector/scan/PagesScreen.kt"
patch(P, "fun PagesScreen(vm: ScanViewModel, onAdd: () -> Unit, onOcr: () -> Unit, onBack: () -> Unit) {",
      "fun PagesScreen(vm: ScanViewModel, onAdd: () -> Unit, onOcr: () -> Unit, onBack: () -> Unit,\n                onExport: () -> Unit = {}) {", "onExport: () -> Unit", "PagesScreen: firma")
patch(P, 'Text("Reconocer texto") }\n        }',
      'Text("Reconocer texto") }\n        }\n        OutlinedButton(enabled = vm.pages.isNotEmpty(), onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Exportar PDF / TXT / DOCX") }',
      "Exportar PDF / TXT / DOCX", "PagesScreen: botón Exportar")

O = "app/src/main/kotlin/com/yemg/lector/ocr/OcrScreen.kt"
patch(O, "onListen: () -> Unit = {}) {", "onListen: () -> Unit = {}, onExport: () -> Unit = {}) {", "onExport: () -> Unit", "OcrScreen: firma")
patch(O, 'Text("🔊 Escuchar") }',
      'Text("🔊 Escuchar") }\n            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Exportar…") }',
      "Exportar…", "OcrScreen: botón Exportar")

if fails:
    print("\nHAY CAMBIOS QUE HACER A MANO (tu archivo difiere del mío):\n")
    print("\n".join(fails)); sys.exit(1)
print("\nFase 5 aplicada.")
