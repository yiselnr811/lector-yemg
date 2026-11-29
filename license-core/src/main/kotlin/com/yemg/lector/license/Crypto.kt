package com.yemg.lector.license

import com.google.crypto.tink.subtle.Ed25519Sign
import com.google.crypto.tink.subtle.Ed25519Verify
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal fun b64e(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
internal fun b64d(s: String): ByteArray = Base64.getDecoder().decode(s.trim())
internal fun normHex(s: String): String = s.filter { it.isLetterOrDigit() }.lowercase()
fun sha256Hex(b: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

object DeviceIdentity {
    /** Código legible: 20 hex del SHA-256 de la clave pública, en 4 grupos. */
    fun deviceCode(devicePublicKeyB64: String): String =
        sha256Hex(b64d(devicePublicKeyB64)).take(20).uppercase().chunked(5).joinToString("-")
}

object EcdsaProof {
    fun verify(publicKeyB64: String, data: ByteArray, signatureB64: String): Boolean = try {
        val pk = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(b64d(publicKeyB64)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(pk); update(data); verify(b64d(signatureB64))
        }
    } catch (e: Exception) { false }
}

object MasterKeys {
    /** Devuelve (semilla privada Base64, clave pública Base64). */
    fun generate(): Pair<String, String> {
        val kp = Ed25519Sign.KeyPair.newKeyPair()
        return b64e(kp.privateKey) to b64e(kp.publicKey)
    }
}

object LicenseIssuer {
    class InvalidRequest(msg: String) : Exception(msg)

    fun checkRequest(req: ActivationRequest) {
        if (req.appId != LicenseConstants.APP_ID) throw InvalidRequest("appId distinto")
        if (!EcdsaProof.verify(req.devicePublicKey, req.signingBytes(), req.proof))
            throw InvalidRequest("La prueba de posesión de la clave del dispositivo no es válida")
    }

    fun issue(req: ActivationRequest, holder: String, masterSeedB64: String, licenseId: String,
              now: Long = System.currentTimeMillis()): LicenseFile {
        checkRequest(req)
        val payload = LicensePayload(
            licenseId = licenseId, holder = holder, appId = req.appId,
            devicePublicKey = req.devicePublicKey, appCertSha256 = normHex(req.appCertSha256), issuedAt = now
        )
        val bytes = json.encodeToString(LicensePayload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val sig = Ed25519Sign(b64d(masterSeedB64)).sign(bytes)
        return LicenseFile(payload = b64e(bytes), signature = b64e(sig))
    }
}

enum class Reason { MALFORMED, UNSUPPORTED_VERSION, BAD_SIGNATURE, WRONG_APP, WRONG_APP_CERT, WRONG_DEVICE }

sealed interface LicenseCheck {
    data class Valid(val payload: LicensePayload) : LicenseCheck
    data class Invalid(val reason: Reason) : LicenseCheck
}

object LicenseVerifier {
    fun verify(licenseText: String, masterPublicKey: ByteArray,
               localDevicePublicKey: String, localAppCertSha256: String): LicenseCheck {
        val file = try { json.decodeFromString(LicenseFile.serializer(), licenseText) }
        catch (e: Exception) { return LicenseCheck.Invalid(Reason.MALFORMED) }
        if (file.v != LicenseConstants.FORMAT) return LicenseCheck.Invalid(Reason.UNSUPPORTED_VERSION)

        val bytes: ByteArray; val sig: ByteArray
        try { bytes = b64d(file.payload); sig = b64d(file.signature) }
        catch (e: Exception) { return LicenseCheck.Invalid(Reason.MALFORMED) }

        try { Ed25519Verify(masterPublicKey).verify(sig, bytes) }
        catch (e: Exception) { return LicenseCheck.Invalid(Reason.BAD_SIGNATURE) }

        val p = try { json.decodeFromString(LicensePayload.serializer(), String(bytes, Charsets.UTF_8)) }
        catch (e: Exception) { return LicenseCheck.Invalid(Reason.MALFORMED) }

        if (p.appId != LicenseConstants.APP_ID) return LicenseCheck.Invalid(Reason.WRONG_APP)
        if (normHex(p.appCertSha256) != normHex(localAppCertSha256)) return LicenseCheck.Invalid(Reason.WRONG_APP_CERT)
        if (p.devicePublicKey != localDevicePublicKey) return LicenseCheck.Invalid(Reason.WRONG_DEVICE)
        return LicenseCheck.Valid(p)
    }
}
