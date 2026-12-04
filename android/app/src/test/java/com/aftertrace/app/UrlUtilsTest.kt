package com.aftertrace.app

import com.aftertrace.app.core.util.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun `bare domain gets https`() {
        assertEquals("https://example.com/post", UrlUtils.normalise("example.com/post"))
    }

    @Test
    fun `tracking parameters are stripped`() {
        val cleaned = UrlUtils.normalise("https://example.com/post?utm_source=x&id=7&fbclid=abc")
        assertEquals("https://example.com/post?id=7", cleaned)
    }

    @Test
    fun `unsafe schemes are rejected`() {
        assertNull(UrlUtils.normalise("javascript:alert(1)"))
        assertNull(UrlUtils.normalise("file:///etc/passwd"))
        assertNull(UrlUtils.normalise("intent://evil#Intent;scheme=http;end"))
        assertNull(UrlUtils.normalise(""))
    }

    @Test
    fun `domain strips www`() {
        assertEquals("youtube.com", UrlUtils.domainOf("https://www.youtube.com/watch?v=abc"))
    }

    @Test
    fun `content classification`() {
        assertTrue(UrlUtils.isVideo("https://youtu.be/xyz"))
        assertTrue(UrlUtils.isSocial("https://www.instagram.com/p/abc"))
        assertTrue(UrlUtils.isPdf("https://example.com/paper.pdf"))
        assertFalse(UrlUtils.isVideo("https://example.com/article"))
    }

    @Test
    fun `first url in shared text`() {
        val text = "Great read https://example.com/a?b=1 — worth saving"
        assertEquals("https://example.com/a?b=1", UrlUtils.firstUrlIn(text))
        assertNull(UrlUtils.firstUrlIn("no links here"))
    }
}
