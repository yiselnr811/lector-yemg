package com.yemg.lector.license

import java.util.Base64
import kotlin.random.Random
import kotlin.test.*

class ShortLicenseTest {
    private val cert = "ab".repeat(32)
    private val id = "E7FB9-AB8B2-337E1-A0AE5"
    private val master = MasterKeys.generate()
    private val pub = Base64.getDecoder().decode(master.second)
    private fun key() = ShortLicense.issue(id, cert, master.first)

    @Test fun validKeyIsAccepted() = assertIs<LicenseCheck.Valid>(ShortLicense.verify(key(), pub, id, cert))

    @Test fun keyFromAnotherPhoneIsRejected() =
        assertEquals(LicenseCheck.Invalid(Reason.BAD_SIGNATURE), ShortLicense.verify(key(), pub, "00000-00000-00000-00000", cert))

    @Test fun otherAppCertificateIsRejected() =
        assertEquals(LicenseCheck.Invalid(Reason.BAD_SIGNATURE), ShortLicense.verify(key(), pub, id, "cd".repeat(32)))

    @Test fun otherMasterKeyIsRejected() {
        val other = Base64.getDecoder().decode(MasterKeys.generate().second)
        assertEquals(LicenseCheck.Invalid(Reason.BAD_SIGNATURE), ShortLicense.verify(key(), other, id, cert))
    }

    @Test fun typoIsDetected() {
        val k = key(); val c = k[8]
        val bad = k.substring(0, 8) + (if (c == '0') '1' else '0') + k.substring(9)
        assertIs<LicenseCheck.Invalid>(ShortLicense.verify(bad, pub, id, cert))
    }

    @Test fun toleratesLowercaseSpacesAndLookalikes() {
        val sloppy = key().lowercase().replace("-", "  ").replace('0', 'o').replace('1', 'l')
        assertIs<LicenseCheck.Valid>(ShortLicense.verify(sloppy, pub, id, cert))
    }

    @Test fun garbageIsMalformed() =
        assertEquals(LicenseCheck.Invalid(Reason.MALFORMED), ShortLicense.verify("hola", pub, id, cert))

    @Test fun base32RoundTrip() {
        repeat(20) { val d = Random.nextBytes(66)
            assertContentEquals(d, Crockford.decode(Crockford.encode(d))!!.copyOf(66)) }
    }

    @Test fun invalidIdIsRefused() {
        assertFailsWith<IllegalArgumentException> { ShortLicense.issue("123", cert, master.first) }
    }
}
