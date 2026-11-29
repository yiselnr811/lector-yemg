package com.yemg.lector.ocr

import android.content.Context
import android.graphics.BitmapFactory
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Tesseract 100% offline. Los modelos spa/eng viajan en assets/tessdata. */
class OcrEngine(private val context: Context) {
    private val dataDir get() = File(context.filesDir, "ocr")   // contiene tessdata/

    fun modelsAvailable(): Boolean {
        val have = context.assets.list("tessdata")?.toSet() ?: emptySet()
        return listOf("spa", "eng").all { "$it.traineddata" in have }
    }

    private fun prepare(codes: List<String>) {
        val td = File(dataDir, "tessdata").apply { mkdirs() }
        for (c in codes) {
            val out = File(td, "$c.traineddata")
            if (!out.exists() || out.length() == 0L)
                context.assets.open("tessdata/$c.traineddata").use { i -> out.outputStream().use { i.copyTo(it) } }
        }
    }

    /** lang: "spa", "eng" o "spa+eng". Devuelve el texto de cada página. */
    fun recognize(files: List<File>, lang: String, onPage: (Int) -> Unit): List<String> {
        require(modelsAvailable()) { "La APK no incluye los modelos OCR (spa/eng)" }
        prepare(lang.split("+"))
        val api = TessBaseAPI()
        try {
            check(api.init(dataDir.absolutePath, lang)) { "No se pudo iniciar Tesseract" }
            return files.mapIndexed { i, f ->
                onPage(i)
                val bmp = BitmapFactory.decodeFile(f.path) ?: return@mapIndexed ""
                api.setImage(bmp)
                val t = api.getUTF8Text() ?: ""
                bmp.recycle()
                t
            }
        } finally { api.recycle() }
    }
}
