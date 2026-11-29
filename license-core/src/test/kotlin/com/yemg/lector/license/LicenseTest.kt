package com.yemg.lector.license

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.*

class LicenseTest {
    private val cert = "ab".repeat(32)
    private fun e(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    private fun deviceKey(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun request(kp: KeyPair, certHex: String = cert): ActivationRequest {
        val u = ActivationRequest(appId = LicenseConstants.APP_ID, devicePublicKey = e(kp.public.encoded),
            appCertSha256 = certHex, createdAt = 1L)
        val sig = Signature.getInstance("SHA256withECDSA").run { initSign(kp.private); update(u.signingBytes()); sign() }
        return u.copy(proof = e(sig))
    }

    private val master = MasterKeys.generate()
    private val masterPub = Base64.getDecoder().decode(master.second)

    private fun issue(req: ActivationRequest) = LicenseIssuer.issue(req, "Test", master.first, "id-1").toJson()

    @Test fun validLicenseIsAccepted() {
        val kp = deviceKey(); val req = request(kp)
        val r = LicenseVerifier.verify(issue(req), masterPub, req.devicePublicKey, cert)
        assertIs<LicenseCheck.Valid>(r)
    }

    @Test fun licenseFromOtherPhoneIsRejected() {
        val a = request(deviceKey()); val b = request(deviceKey())
        val r = LicenseVerifier.verify(issue(a), masterPub, b.devicePublicKey, cert)
        assertEquals(LicenseCheck.Invalid(Reason.WRONG_DEVICE), r)
    }

    @Test fun tamperedPayloadIsRejected() {
        val req = request(deviceKey())
        val f = LicenseIssuer.issue(req, "Test", master.first, "id-1")
        val changed = String(Base64.getDecoder().decode(f.payload)).replace("Test", "Otro")
        val forged = f.copy(payload = e(changed.toByteArray())).toJson()
        assertEquals(LicenseCheck.Invalid(Reason.BAD_SIGNATURE), LicenseVerifier.verify(forged, masterPub, req.devicePublicKey, cert))
    }

    @Test fun otherMasterKeyIsRejected() {
        val req = request(deviceKey()); val other = MasterKeys.generate()
        val r = LicenseVerifier.verify(issue(req), Base64.getDecoder().decode(other.second), req.devicePublicKey, cert)
        assertEquals(LicenseCheck.Invalid(Reason.BAD_SIGNATURE), r)
    }

    @Test fun differentAppCertificateIsRejected() {
        val req = request(deviceKey())
        val r = LicenseVerifier.verify(issue(req), masterPub, req.devicePublicKey, "cd".repeat(32))
        assertEquals(LicenseCheck.Invalid(Reason.WRONG_APP_CERT), r)
    }

    @Test fun garbageIsMalformed() {
        assertEquals(LicenseCheck.Invalid(Reason.MALFORMED), LicenseVerifier.verify("no es json", masterPub, "x", cert))
    }

    @Test fun requestWithoutValidProofIsNotIssued() {
        val req = request(deviceKey()).copy(proof = e(ByteArray(64)))
        assertFailsWith<LicenseIssuer.InvalidRequest> { LicenseIssuer.issue(req, "T", master.first, "x") }
    }

    @Test fun deviceCodeIsStable() {
        val pub = e(deviceKey().public.encoded)
        assertEquals(DeviceIdentity.deviceCode(pub), DeviceIdentity.deviceCode(pub))
        assertEquals(23, DeviceIdentity.deviceCode(pub).length)
    }
}
