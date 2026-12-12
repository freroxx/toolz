package com.frerox.toolz.data.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiCitationSanitizerTest {

    private val allowed = listOf("https://example.com/news/story")

    @Test
    fun `keeps markdown links that point at fetched sources`() {
        val text = "See [the story](https://example.com/news/story) for details."
        assertEquals(text, AiCitationSanitizer.sanitize(text, allowed))
    }

    @Test
    fun `strips markdown link targets that were never fetched`() {
        val text = "See [the story](https://invented.example.net/fake) for details."
        assertEquals(
            "See the story for details.",
            AiCitationSanitizer.sanitize(text, allowed),
        )
    }

    @Test
    fun `keeps allowed bare urls including tracking-parameter variants`() {
        val text = "Mirror: https://www.example.com/news/story/?utm_source=chat end"
        assertEquals(text, AiCitationSanitizer.sanitize(text, allowed))
    }

    @Test
    fun `degrades hallucinated bare urls to the host name`() {
        val text = "Proof at https://made-up.example.org/evidence."
        assertEquals(
            "Proof at made-up.example.org.",
            AiCitationSanitizer.sanitize(text, allowed),
        )
    }

    @Test
    fun `canonical comparison ignores scheme and www`() {
        val text = "[x](http://www.example.com/news/story)"
        assertEquals(text, AiCitationSanitizer.sanitize(text, allowed))
    }

    @Test
    fun `empty text stays empty`() {
        assertEquals("", AiCitationSanitizer.sanitize("", allowed))
    }
}
