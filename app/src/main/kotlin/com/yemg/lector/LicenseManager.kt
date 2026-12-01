package com.yemg.lector

import android.content.Context
import com.yemg.lector.license.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.SecureRandom
import java.util.Base64

sealed interface LicenseState {
    data class Unactivated(val deviceCode: String) : LicenseState
    data class Active(val licenseId: String, val holder: String, val deviceCode: String) : LicenseState
    data class Rejected(val reason: Reason, val deviceCode: String) : LicenseState
    data object MasterKeyMissing : LicenseState
}

class LicenseManager(private val context: Context) {
    private val keys = DeviceKeyManager()
    private val keyFile = File(context.filesDir, "license.yemgkey")      // clave corta / QR
    private val legacyFile = File(context.filesDir, "license.yemglic")   // formato anterior (JSON)
    private val _state = MutableStateFlow<LicenseState>(LicenseState.MasterKeyMissing)
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    val isLicensed: Boolean get() = _state.value is LicenseState.Active
    fun requireLicensed() { if (!isLicensed) throw SecurityException("Licencia no válida") }

    /** ID que el usuario envía al administrador. */
    fun deviceCode(): String = DeviceIdentity.deviceCode(keys.publicKeyB64())

    /**
     * Genera una solicitud completa firmada por la clave privada del dispositivo.
     * La clave privada nunca sale de Android Keystore.
     */
    fun createActivationRequest(): ActivationRequest {
        val publicKey = keys.publicKeyB64()
        val certificate = AppIdentity.certSha256(context)

        check(certificate.isNotBlank()) {
            "No se pudo obtener el certificado SHA-256 de la APK."
        }

        val unsigned = ActivationRequest(
            appId = LicenseConstants.APP_ID,
            devicePublicKey = publicKey,
            appCertSha256 = certificate,
            createdAt = System.currentTimeMillis()
        )

        return unsigned.copy(
            proof = Base64.getEncoder().encodeToString(
                keys.sign(unsigned.signingBytes())
            )
        )
    }

    fun refresh() {
        val text = when {
            keyFile.exists() -> keyFile.readText()
            legacyFile.exists() -> legacyFile.readText()
            else -> null
        }
        _state.value = evaluate(text)
    }

    private fun masterKey(): ByteArray? = try {
        val t = context.assets.open("master_public.b64").bufferedReader().use { it.readText() }.trim()
        if (t.isEmpty() || t.startsWith("REPLACE")) null else Base64.getDecoder().decode(t)
    } catch (e: Exception) { null }

    private fun evaluate(text: String?): LicenseState {
        val pub = keys.publicKeyB64()
        val code = DeviceIdentity.deviceCode(pub)
        val master = masterKey() ?: return LicenseState.MasterKeyMissing
        if (text == null) return LicenseState.Unactivated(code)
        val cert = AppIdentity.certSha256(context)
        val check = if (text.trimStart().startsWith("{")) LicenseVerifier.verify(text, master, pub, cert)
                    else ShortLicense.verify(text, master, code, cert)
        return when (check) {
            is LicenseCheck.Invalid -> LicenseState.Rejected(check.reason, code)
            is LicenseCheck.Valid ->
                if (text.trimStart().startsWith("{") && !provesPossession(check.payload))
                    LicenseState.Rejected(Reason.WRONG_DEVICE, code)
                else LicenseState.Active(check.payload.licenseId, check.payload.holder, code)
        }
    }

    private fun provesPossession(p: LicensePayload): Boolean = try {
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
        EcdsaProof.verify(p.devicePublicKey, nonce, Base64.getEncoder().encodeToString(keys.sign(nonce)))
    } catch (e: Exception) { false }

    /** Valida la clave (tecleada, pegada o leída de un QR). Solo se guarda si es válida para ESTE teléfono. */
    fun activate(text: String): LicenseState {
        val t = text.trim()
        val s = evaluate(t)
        if (s is LicenseState.Active) {
            (if (t.startsWith("{")) legacyFile else keyFile).writeText(t)
            _state.value = s
        }
        return s
    }
}
