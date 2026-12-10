package com.frerox.toolz.data.whisper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperEncryptedImageHostTest {

    private val supabaseHost = "abc123.supabase.co"

    @Test
    fun `imgbb hosts allowed`() {
        assertTrue(isAllowedImageUrl("https://i.ibb.co/xyz/img.png", supabaseHost))
        assertTrue(isAllowedImageUrl("https://ibb.co/xyz", supabaseHost))
    }

    @Test
    fun `supabase avatars path allowed`() {
        assertTrue(
            isAllowedImageUrl(
                "https://abc123.supabase.co/storage/v1/object/public/whisper-avatars/a.png",
                supabaseHost
            )
        )
    }

    @Test
    fun `supabase non-avatars path rejected (redirect widening case)`() {
        assertFalse(
            isAllowedImageUrl(
                "https://abc123.supabase.co/storage/v1/object/public/other-bucket/secret.png",
                supabaseHost
            )
        )
        assertFalse(
            isAllowedImageUrl("https://abc123.supabase.co/auth/v1/token", supabaseHost)
        )
    }

    @Test
    fun `other hosts rejected`() {
        assertFalse(isAllowedImageUrl("https://evil.example.com/x.png", supabaseHost))
        assertFalse(isAllowedImageUrl("https://supabase.co/storage/v1/object/public/whisper-avatars/a.png", supabaseHost))
    }

    @Test
    fun `query and fragment stripped before check`() {
        assertTrue(isAllowedImageUrl("https://i.ibb.co/x.png?t=1#att=zzz", supabaseHost))
        assertFalse(
            isAllowedImageUrl(
                "https://abc123.supabase.co/evil?path=/storage/v1/object/public/whisper-avatars/",
                supabaseHost
            )
        )
    }

    @Test
    fun `http rejected`() {
        assertFalse(isAllowedImageUrl("http://i.ibb.co/x.png", supabaseHost))
    }

    @Test
    fun `no supabase host configured rejects supabase urls`() {
        assertFalse(
            isAllowedImageUrl(
                "https://abc123.supabase.co/storage/v1/object/public/whisper-avatars/a.png",
                null
            )
        )
    }
}
