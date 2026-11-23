package com.example

import com.example.domain.util.PasswordHasher
import com.example.domain.util.PiiMaskingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LexGuardUnitTest {

    @Test
    fun piiMaskingEngine_masksAadhaarPanPhoneAndEmailAccurately() {
        val sample = """
            Party A: Rajesh Kumar, Aadhaar 2345 6789 0123, PAN ABCDE1234F,
            Phone +91 9876543210, Email rajesh.kumar@lexfirm.in.
        """.trimIndent()

        val result = PiiMaskingEngine.mask(sample)

        assertEquals(1, result.aadhaarCount)
        assertEquals(1, result.panCount)
        assertEquals(1, result.phoneCount)
        assertEquals(1, result.emailCount)
        assertEquals(4, result.totalMasked)

        assertTrue(result.maskedText.contains("XXXX-XXXX-0123"))
        assertTrue(result.maskedText.contains("XXXXX****F"))
        assertTrue(result.maskedText.contains("+91-XXXXXX3210"))
        assertTrue(result.maskedText.contains("r***@lexfirm.in"))

        assertFalse(result.maskedText.contains("2345 6789 0123"))
        assertFalse(result.maskedText.contains("ABCDE1234F"))
        assertFalse(result.maskedText.contains("9876543210"))
        assertFalse(result.maskedText.contains("rajesh.kumar@lexfirm.in"))
    }

    @Test
    fun passwordHasher_verifiesCorrectAndRejectsWrongPasswords() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("LexGuard#2026", salt)

        assertTrue(PasswordHasher.verifyPassword("LexGuard#2026", salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPassword", salt, hash))
    }
}
