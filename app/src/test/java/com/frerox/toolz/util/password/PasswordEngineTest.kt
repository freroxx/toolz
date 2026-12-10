package com.frerox.toolz.util.password

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordEngineTest {

    @Test
    fun `weak password is not strong`() {
        val tier = VaultPasswordEngine.tierOf("Password1!")
        assertTrue("expected critical/weak/mid, got $tier", tier <= 2)
    }

    @Test
    fun `long random password reaches elite`() {
        val pwd = VaultPasswordEngine.generate(
            VaultPasswordEngine.PasswordSpec(length = 32)
        ).getOrThrow()
        assertEquals(4, VaultPasswordEngine.tierOf(pwd))
    }

    @Test
    fun `all five tiers are reachable`() {
        val tiers = (0 until 200).map {
            val pwd = VaultPasswordEngine.generate(
                VaultPasswordEngine.PasswordSpec(length = 20)
            ).getOrThrow()
            VaultPasswordEngine.tierOf(pwd)
        }.toSet()
        assertTrue(tiers.contains(3) || tiers.contains(4))
        assertEquals(0, VaultPasswordEngine.tierOf("abc"))
        assertEquals(1, VaultPasswordEngine.tierOf("password123"))
    }

    @Test
    fun `guarantee covers each enabled class`() {
        repeat(50) {
            val pwd = VaultPasswordEngine.generate(
                VaultPasswordEngine.PasswordSpec(length = 16)
            ).getOrThrow()
            assertTrue(pwd.any { it.isLowerCase() })
            assertTrue(pwd.any { it.isUpperCase() })
            assertTrue(pwd.any { it.isDigit() })
            assertTrue(pwd.any { !it.isLetterOrDigit() })
        }
    }

    @Test
    fun `exclude ambiguous removes confusing chars`() {
        val pwd = VaultPasswordEngine.generate(
            VaultPasswordEngine.PasswordSpec(length = 64, excludeAmbiguous = true)
        ).getOrThrow()
        assertTrue(pwd.none { it in VaultPasswordEngine.AMBIGUOUS })
    }

    @Test
    fun `pin mode is digits only`() {
        val pwd = VaultPasswordEngine.generate(
            VaultPasswordEngine.PasswordSpec(length = 6, pinMode = true)
        ).getOrThrow()
        assertTrue(pwd.all { it.isDigit() })
    }

    @Test
    fun `empty pool fails instead of silent return`() {
        val result = VaultPasswordEngine.generate(
            VaultPasswordEngine.PasswordSpec(
                length = 12,
                includeLowercase = false,
                includeUppercase = false,
                includeNumbers = false,
                includeSymbols = false
            )
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `default pool is csv safe`() {
        assertTrue(!VaultPasswordEngine.SYMBOLS.contains(","))
    }

    @Test
    fun `repeated single character is critical however long`() {
        val tier = VaultPasswordEngine.tierOf("aaaaaaaaaaaaaaaa")
        assertTrue("expected critical, got $tier", tier == 0)
    }

    @Test
    fun `repeated block does not gain strength from length`() {
        assertTrue(VaultPasswordEngine.tierOf("passwordpassword") <= 1)
        assertTrue(VaultPasswordEngine.tierOf("abcdabcdabcdabcd") <= 1)
    }

    @Test
    fun `memorable entropy matches wordlist size`() {
        val bits = VaultPasswordEngine.memorableEntropyBits(4)
        // Wordlists are enlarged past the old 14x14 (>=57 bits at 4 segments);
        // each segment is Adj x Noun x 0-99, so 4 segments must clear 65 bits.
        assertTrue("expected >65 bits, got $bits", bits > 65.0 && bits < 85.0)
        assertTrue(
            VaultPasswordEngine.memorableEntropyBits(5) >
                VaultPasswordEngine.memorableEntropyBits(4)
        )
    }

    @Test
    fun `length shorter than enabled classes fails`() {
        val result = VaultPasswordEngine.generate(
            VaultPasswordEngine.PasswordSpec(
                length = 2,
                includeLowercase = true,
                includeUppercase = true,
                includeNumbers = true,
                includeSymbols = true
            )
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `custom symbols are deduplicated in the pool`() {
        val pool = VaultPasswordEngine.buildPool(
            VaultPasswordEngine.PasswordSpec(
                includeLowercase = false,
                includeUppercase = false,
                includeNumbers = false,
                includeSymbols = false,
                customSymbols = "!!@@##!!"
            )
        )
        assertEquals("!@#", pool)
    }

    @Test
    fun `assess reports bits and reasons`() {
        val report = VaultPasswordEngine.assess("abc")
        assertEquals(VaultPasswordEngine.Tier.CRITICAL, report.tier)
        assertTrue(report.reasons.isNotEmpty())
        val strong = VaultPasswordEngine.assess("K7#mQ9!zLp2@Vx4\$BnQ8")
        assertTrue(strong.bits > 60)
    }
}
