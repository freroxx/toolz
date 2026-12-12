package com.frerox.toolz.data.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchHeuristicTest {

    @Test
    fun `greetings and short prompts never search`() {
        assertFalse(WebSearchHeuristic.shouldSearch("hi"))
        assertFalse(WebSearchHeuristic.shouldSearch("hello there friend"))
        assertFalse(WebSearchHeuristic.shouldSearch("ok"))
    }

    @Test
    fun `explicit freshness intent searches even for code topics`() {
        assertTrue(WebSearchHeuristic.shouldSearch("python latest release"))
        assertTrue(WebSearchHeuristic.shouldSearch("what is the bitcoin price today"))
        assertTrue(WebSearchHeuristic.shouldSearch("search for train times to oslo"))
    }

    @Test
    fun `plain code requests do not search`() {
        assertFalse(WebSearchHeuristic.shouldSearch("write python code to sort a list of numbers"))
        assertFalse(WebSearchHeuristic.shouldSearch("write code for a kotlin debounce flow"))
    }

    @Test
    fun `long factual prompts search`() {
        assertTrue(WebSearchHeuristic.shouldSearch("tell me about the history of the roman empire"))
        assertTrue(WebSearchHeuristic.shouldSearch("who wrote the play hamlet exactly"))
    }
}
