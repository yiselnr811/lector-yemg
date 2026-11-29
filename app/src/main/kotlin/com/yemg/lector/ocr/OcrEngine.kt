package com.yemg.lector.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil

/**
 * Motor OCR offline optimizado.
 * Reutiliza una instancia de Tesseract por lote y limita la memoria
 * utilizada al decodificar imágenes excesivamente grandes.
 */
class OcrEngine(private val context: Context) {

    private val dataDir = File(context.filesDir, "ocr")
    private val tessDir = File(dataDir, "tessdata")

    private val supportedLanguages = setOf("spa", "eng")

    fun modelsAvailable(): Boolean = modelsAvailable(listOf("spa", "eng"))

    fun modelsAvailable(codes: List<String>): Boolean {
        val assets = context.assets.list("tessdata")?.toSet() ?: emptySet()
        return codes.all { code ->
            code in supportedLanguages && "$code.traineddata" in assets
        }
    }

    private fun prepare(codes: List<String>) {
        tessDir.mkdirs()

        for (code in codes) {
            require(code in supportedLanguages) {
                "Idioma OCR no compatible: $code"
            }

            val destination = File(tessDir, "$code.traineddata")

            if (destination.exists() && destination.length() > 1024L) {
                continue
            }

            val temporary = File(tessDir, "$code.traineddata.tmp")
            temporary.delete()

            try {
                context.assets.open("tessdata/$code.traineddata").use { input ->
                    FileOutputStream(temporary).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.fd.sync()
                    }
                }

                check(temporary.length() > 1024L) {
                    "Modelo OCR incompleto: $code"
                }

                if (destination.exists()) destination.delete()

                check(temporary.renameTo(destination)) {
                    "No se pudo instalar el modelo OCR: $code"
                }
            } finally {
                temporary.delete()
            }
        }
    }

    private fun decodeOptimized(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        BitmapFactory.decodeFile(file.absolutePath, bounds)

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = if (largestSide > 3000) {
            ceil(largestSide / 3000.0).toInt().coerceAtLeast(1)
                .let { value ->
                    var power = 1
                    while (power * 2 <= value) power *= 2
                    power
                }
        } else {
            1
        }

        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        )
    }

    fun recognize(
        files: List<File>,
        lang: String,
        onPage: (Int) -> Unit
    ): List<String> {
        require(files.isNotEmpty()) { "No hay páginas para reconocer" }

        val codes = lang.lowercase(Locale.ROOT)
            .split("+")
            .filter { it.isNotBlank() }
            .distinct()

        require(codes.isNotEmpty() && codes.all { it in supportedLanguages }) {
            "Idioma OCR no válido: $lang"
        }

        require(modelsAvailable(codes)) {
            "Faltan los modelos OCR necesarios: ${codes.joinToString("+")}"
        }

        prepare(codes)

        val api = TessBaseAPI()

        try {
            check(api.init(tessDir.parentFile!!.absolutePath, codes.joinToString("+"))) {
                "No se pudo iniciar Tesseract"
            }

            return files.mapIndexed { index, file ->
                onPage(index)

                if (!file.exists() || !file.isFile) {
                    return@mapIndexed ""
                }

                val bitmap = decodeOptimized(file)
                    ?: return@mapIndexed ""

                try {
                    api.setImage(bitmap)
                    api.getUTF8Text()?.trim().orEmpty()
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            api.recycle()
        }
    }
}
