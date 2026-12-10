package com.frerox.toolz.ui.screens.password

import com.frerox.toolz.data.password.PasswordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultReuseTest {

    private fun entry(id: Int, password: String) = PasswordEntity(
        id = id,
        name = "Entry$id",
        url = null,
        username = "user$id",
        password = password,
        strength = 3
    )

    @Test
    fun `shared non-empty passwords are flagged, unique and empty are not`() {
        val list = listOf(
            entry(1, "same-secret"),
            entry(2, "same-secret"),
            entry(3, "unique-secret"),
            entry(4, ""),
            entry(5, "")
        )
        assertEquals(setOf(1, 2), PasswordVaultViewModel.reusedPasswordIdsOf(list))
    }

    @Test
    fun `empty vault has no reuse`() {
        assertTrue(PasswordVaultViewModel.reusedPasswordIdsOf(emptyList()).isEmpty())
    }

    @Test
    fun `memorable passphrase has the requested segments`() {
        val generated = com.frerox.toolz.util.password.VaultPasswordEngine
            .generateMemorable(wordCount = 4, separator = "-")
        assertEquals(3, generated.count { it == '-' })
        assertTrue(generated.length > 20)
    }
}
