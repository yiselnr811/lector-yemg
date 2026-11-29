package com.yemg.lector.license

import com.google.crypto.tink.subtle.Ed25519Sign
import com.google.crypto.tink.subtle.Ed25519Verify

/** Base32 de Crockford: sin I, L, O, U (se leen como 1, 1, 0). Pensado para teclear/copiar. */
object Crockford {
    private const val ALPHA = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun encode(data: ByteArray): String {
        val sb = StringBuilder(); var buffer = 0; var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF); bits += 8
            while (bits >= 5) { sb.append(ALPHA[(buffer shr (bits - 5)) and 31]); bits -= 5 }
            buffer = buffer and ((1 shl bits) - 1)
        }
        if (bits > 0) sb.append(ALPHA[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }

    fun decode(s: String): ByteArray? {
        val out = ArrayList<Byte>(); var buffer = 0; var bits = 0
        for (ch in s) {
            val v = ALPHA.indexOf(ch)
            if (v < 0) return null
            buffer = (buffer shl 5) or v; bits += 5
            if (bits >= 8) { out.add(((buffer shr (bits - 8)) and 0xFF).toByte()); bits -= 8 }
            buffer = buffer and ((1 shl bits) - 1)
        }
        return out.toByteArray()
    }

    fun normalize(s: String): String = buildString {
        for (c in s.uppercase()) {
            if (c == '-' || c.isWhitespace()) continue
            append(when (c) { 'O' -> '0'; 'I', 'L' -> '1'; else -> c })
        }
    }
}

/**
 * Licencia corta: la clave es la firma Ed25519 del administrador sobre
 * (appId | ID del dispositivo | certificado de la APK) + CRC16 para detectar errores de tecleo.
 * El ID del dispositivo es el hash de la clave pública del Android Keystore: otro teléfono
 * tiene otro ID, así que la clave no valida allí.
 */
object ShortLicense {
    private const val PREFIX = "YEMG1"
    private const val KEY_CHARS = 106   // 66 bytes (firma 64 + CRC 2) en base32

    fun normId(s: String) = s.filter { it.isLetterOrDigit() }.uppercase()
    fun isValidId(s: String): Boolean { val n = normId(s); return n.length == 20 && n.all { it in "0123456789ABCDEF" } }
    fun formatId(s: String) = normId(s).chunked(5).joinToString("-")

    private fun message(appId: String, id: String, cert: String) =
        "YEMG-LIC|1|$appId|${normId(id)}|${normHex(cert)}".toByteArray(Charsets.UTF_8)

    private fun crc16(d: ByteArray): Int {
        var crc = 0xFFFF
        for (b in d) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { crc = (if ((crc and 0x8000) != 0) (crc shl 1) xor 0x1021 else crc shl 1) and 0xFFFF }
        }
        return crc
    }

    fun issue(deviceId: String, certSha256: String, masterSeedB64: String,
              appId: String = LicenseConstants.APP_ID): String {
        require(isValidId(deviceId)) { "ID de dispositivo inválido (deben ser 20 caracteres hexadecimales)" }
        require(normHex(certSha256).length == 64) { "SHA-256 del certificado inválido" }
        val sig = Ed25519Sign(b64d(masterSeedB64)).sign(message(appId, deviceId, certSha256))
        val crc = crc16(sig)
        val raw = sig + byteArrayOf((crc shr 8).toByte(), crc.toByte())
        return PREFIX + "-" + Crockford.encode(raw).chunked(5).joinToString("-")
    }

    private fun parse(text: String): ByteArray? {
        var n = Crockford.normalize(text)
        if (n.length == KEY_CHARS + PREFIX.length && n.startsWith(PREFIX)) n = n.drop(PREFIX.length)
        if (n.length != KEY_CHARS) return null
        val raw = Crockford.decode(n) ?: return null
        if (raw.size < 66) return null
        val sig = raw.copyOfRange(0, 64)
        val crc = ((raw[64].toInt() and 0xFF) shl 8) or (raw[65].toInt() and 0xFF)
        return if (crc == crc16(sig)) sig else null
    }

    /** Identificador corto de la clave (para el registro del administrador). */
    fun keyId(text: String): String? = parse(text)?.let { sha256Hex(it).take(8).uppercase() }

    fun verify(text: String, masterPublicKey: ByteArray, localDeviceId: String, localCertSha256: String): LicenseCheck {
        val sig = parse(text) ?: return LicenseCheck.Invalid(Reason.MALFORMED)
        try { Ed25519Verify(masterPublicKey).verify(sig, message(LicenseConstants.APP_ID, localDeviceId, localCertSha256)) }
        catch (e: Exception) { return LicenseCheck.Invalid(Reason.BAD_SIGNATURE) }
        return LicenseCheck.Valid(LicensePayload(
            licenseId = sha256Hex(sig).take(8).uppercase(), holder = "", appId = LicenseConstants.APP_ID,
            devicePublicKey = "", appCertSha256 = normHex(localCertSha256), issuedAt = 0))
    }
}
