package com.frerox.toolz.data.whisper

import org.junit.Assert.assertEquals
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
    fun `direct upload success parses as done`() {
        val outcome = parseUploadResponse(200, """{"url":"https://i.ibb.co/x.png","id":"https://ibb.co/delete/abc"}""")
        assertTrue(outcome is UploadOutcome.Done)
        outcome as UploadOutcome.Done
        assertEquals("https://i.ibb.co/x.png", outcome.url)
        assertEquals("https://ibb.co/delete/abc", outcome.id)
    }

    @Test
    fun `queued upload parses as queued with job id`() {
        val outcome = parseUploadResponse(202, """{"queued":true,"job_id":"11111111-2222-3333-4444-555555555555"}""")
        assertTrue(outcome is UploadOutcome.Queued)
        assertEquals("11111111-2222-3333-4444-555555555555", (outcome as UploadOutcome.Queued).jobId)
    }

    @Test
    fun `poll states parse done pending failed`() {
        val done = parseUploadResponse(200, """{"status":"done","url":"https://i.ibb.co/y.png","id":"del1"}""")
        assertTrue(done is UploadOutcome.Done)
        assertEquals("https://i.ibb.co/y.png", (done as UploadOutcome.Done).url)

        val pending = parseUploadResponse(202, """{"status":"pending","queued":true,"job_id":"abc"}""")
        assertTrue(pending is UploadOutcome.Queued)

        val failed = parseUploadResponse(200, """{"status":"failed","error":"Encrypted image upload failed"}""")
        assertTrue(failed is UploadOutcome.Failed)
        assertEquals("Encrypted image upload failed", (failed as UploadOutcome.Failed).message)
    }

    @Test
    fun `http errors parse as failed with server message`() {
        val outcome = parseUploadResponse(502, """{"error":"Encrypted image upload failed"}""")
        assertTrue(outcome is UploadOutcome.Failed)
        assertEquals("Encrypted image upload failed", (outcome as UploadOutcome.Failed).message)

        val notJson = parseUploadResponse(500, "")
        assertTrue(notJson is UploadOutcome.Failed)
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
