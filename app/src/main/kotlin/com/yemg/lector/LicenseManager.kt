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
    private val licenseFile = File(context.filesDir, "license.yemglic")
    private val _state = MutableStateFlow<LicenseState>(LicenseState.MasterKeyMissing)
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    /** Todas las funciones protegidas deben consultar esto antes de ejecutarse. */
    val isLicensed: Boolean get() = _state.value is LicenseState.Active

    fun requireLicensed() { if (!isLicensed) throw SecurityException("Licencia no válida") }

    fun deviceCode(): String = DeviceIdentity.deviceCode(keys.publicKeyB64())

    fun refresh() { _state.value = evaluate(if (licenseFile.exists()) licenseFile.readText() else null) }

    private fun masterKey(): ByteArray? = try {
        val t = context.assets.open("master_public.b64").bufferedReader().use { it.readText() }.trim()
        if (t.isEmpty() || t.startsWith("REPLACE")) null else Base64.getDecoder().decode(t)
    } catch (e: Exception) { null }

    private fun evaluate(text: String?): LicenseState {
        val pub = keys.publicKeyB64()
        val code = DeviceIdentity.deviceCode(pub)
        val master = masterKey() ?: return LicenseState.MasterKeyMissing
        if (text == null) return LicenseState.Unactivated(code)
        return when (val r = LicenseVerifier.verify(text, master, pub, AppIdentity.certSha256(context))) {
            is LicenseCheck.Invalid -> LicenseState.Rejected(r.reason, code)
            is LicenseCheck.Valid ->
                if (provesPossession(r.payload)) LicenseState.Active(r.payload.licenseId, r.payload.holder, code)
                else LicenseState.Rejected(Reason.WRONG_DEVICE, code)
        }
    }

    /** Desafío: el Keystore de ESTE teléfono debe firmar un nonce que verifique con la clave de la licencia. */
    private fun provesPossession(p: LicensePayload): Boolean = try {
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val sig = Base64.getEncoder().encodeToString(keys.sign(nonce))
        EcdsaProof.verify(p.devicePublicKey, nonce, sig)
    } catch (e: Exception) { false }

    fun createRequestJson(): String {
        val unsigned = ActivationRequest(
            appId = LicenseConstants.APP_ID,
            devicePublicKey = keys.publicKeyB64(),
            appCertSha256 = AppIdentity.certSha256(context),
            createdAt = System.currentTimeMillis()
        )
        val proof = Base64.getEncoder().encodeToString(keys.sign(unsigned.signingBytes()))
        return unsigned.copy(proof = proof).toJson()
    }

    /** Solo se guarda si es válida para este teléfono. Devuelve el resultado de la evaluación. */
    fun importLicense(text: String): LicenseState {
        val s = evaluate(text)
        if (s is LicenseState.Active) { licenseFile.writeText(text); _state.value = s }
        return s
    }
}
