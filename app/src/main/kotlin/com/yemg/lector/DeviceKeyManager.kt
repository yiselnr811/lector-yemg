package com.yemg.lector

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Clave ECDSA P-256 generada DENTRO del Android Keystore (TEE/StrongBox si existe).
 * La clave privada no es exportable. Se borra al desinstalar la app.
 * (Ed25519 en Keystore solo existe desde Android 13; por eso P-256 para Android 8+.)
 */
class DeviceKeyManager {
    private val alias = "yemg_device_key_v1"
    private val ks: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun ensureKey() { if (!ks.containsAlias(alias)) generate() }

    private fun spec(strongBox: Boolean): KeyGenParameterSpec =
        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
            .build()

    private fun generate() {
        val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        try {
            gen.initialize(spec(true)); gen.generateKeyPair()
        } catch (e: Exception) {   // sin StrongBox -> TEE/software
            gen.initialize(spec(false)); gen.generateKeyPair()
        }
    }

    fun publicKeyB64(): String {
        ensureKey()
        return Base64.getEncoder().encodeToString(ks.getCertificate(alias).publicKey.encoded)
    }

    fun sign(data: ByteArray): ByteArray {
        ensureKey()
        val key = ks.getKey(alias, null) as PrivateKey
        return Signature.getInstance("SHA256withECDSA").run { initSign(key); update(data); sign() }
    }
}
