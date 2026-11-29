package com.yemg.lector.license

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object LicenseConstants {
    const val APP_ID = "com.yemg.lector"
    const val FORMAT = 1
    const val REQUEST_EXT = "yemgreq"
    const val LICENSE_EXT = "yemglic"
}

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Solicitud generada por el teléfono. `proof` = firma ECDSA con la clave privada del Keystore. */
@Serializable
data class ActivationRequest(
    val v: Int = 1,
    val appId: String,
    val devicePublicKey: String,   // X.509 DER en Base64
    val appCertSha256: String,     // hex del certificado con que está firmada la APK
    val createdAt: Long,
    val proof: String = ""
) {
    fun signingBytes(): ByteArray =
        "YEMG-REQ|$v|$appId|$devicePublicKey|$appCertSha256|$createdAt".toByteArray(Charsets.UTF_8)

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        fun parse(text: String): ActivationRequest = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class LicensePayload(
    val v: Int = 1,
    val licenseId: String,
    val holder: String,
    val appId: String,
    val devicePublicKey: String,
    val appCertSha256: String,
    val issuedAt: Long,
    val type: String = "permanent"
)

/** `payload` = JSON del LicensePayload en Base64 (se firma exactamente esos bytes). */
@Serializable
data class LicenseFile(val v: Int = 1, val payload: String, val signature: String) {
    fun toJson(): String = json.encodeToString(serializer(), this)
}
