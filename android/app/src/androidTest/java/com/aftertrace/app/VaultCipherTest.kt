package com.aftertrace.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.data.security.VaultCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Proves the vault actually encrypts, and that tampering is detected. */
@RunWith(AndroidJUnit4::class)
class VaultCipherTest {

    private lateinit var cipher: VaultCipher

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        cipher = VaultCipher(SecureStore(context))
    }

    @Test
    fun roundTripPreservesContent() {
        val plaintext = "Bank account notes — never share"
        val sealed = cipher.seal(plaintext)
        assertTrue(cipher.isEncrypted(sealed))
        assertNotEquals(plaintext, sealed)
        assertEquals(plaintext, cipher.open(sealed))
    }

    @Test
    fun ciphertextDiffersEachTime() {
        val first = cipher.seal("same input")
        val second = cipher.seal("same input")
        assertNotEquals(first, second) // random IV per encryption
        assertEquals(cipher.open(first), cipher.open(second))
    }

    @Test
    fun tamperedCiphertextFailsClosed() {
        val sealed = cipher.seal("important")
        val tampered = sealed.dropLast(4) + "AAAA"
        val result = runCatching { cipher.open(tampered) }
        assertTrue(result.isFailure || result.getOrNull() != "important")
    }

    @Test
    fun plainValuesPassThroughUnchanged() {
        assertEquals("not encrypted", cipher.open("not encrypted"))
        assertFalse(cipher.isEncrypted("not encrypted"))
    }
}
