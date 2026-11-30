package com.yemg.lector.export

import android.content.Context
import android.graphics.BitmapFactory
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** OCR con posición de cada palabra, para la capa de texto invisible del PDF híbrido. */
object WordOcr {
    fun recognize(context: Context, pages: List<File>, lang: String, onPage: (Int) -> Unit): List<PdfPageSpec> {
        val dataDir = File(context.filesDir, "ocr")
        val td = File(dataDir, "tessdata").apply { mkdirs() }
        for (c in lang.split("+")) {
            val out = File(td, "$c.traineddata")
            if (!out.exists() || out.length() == 0L)
                context.assets.open("tessdata/$c.traineddata").use { i -> out.outputStream().use { i.copyTo(it) } }
        }
        val api = TessBaseAPI()
        try {
            check(api.init(dataDir.absolutePath, lang)) { "No se pudo iniciar Tesseract" }
            return pages.mapIndexed { i, f ->
                onPage(i)
                val bmp = BitmapFactory.decodeFile(f.path) ?: error("No se pudo leer la página ${i + 1}")
                val w = bmp.width; val h = bmp.height
                api.setImage(bmp)
                val words = HocrParser.parse(api.getHOCRText(0) ?: "")
                bmp.recycle()
                PdfPageSpec(f, w, h, words)
            }
        } finally { api.recycle() }
    }
}
