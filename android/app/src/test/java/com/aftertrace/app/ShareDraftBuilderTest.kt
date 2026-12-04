package com.aftertrace.app

import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.usecase.ShareDraftBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareDraftBuilderTest {

    @Test
    fun `shared link becomes a link draft with the url extracted`() {
        val draft = ShareDraftBuilder.fromSharedText(
            "This is worth reading https://example.com/article?utm_source=x",
            "Great piece",
        )
        assertEquals("https://example.com/article", draft.url)
        assertEquals("Great piece", draft.title)
        assertEquals(ContentType.LINK, draft.contentType)
    }

    @Test
    fun `shared text without a link becomes a note`() {
        val draft = ShareDraftBuilder.fromSharedText("Remember: call the dentist on Monday", null)
        assertNull(draft.url)
        assertEquals(ContentType.NOTE, draft.contentType)
        assertTrue(draft.contentText.contains("dentist"))
    }

    @Test
    fun `shared image keeps its uri and type`() {
        val draft = ShareDraftBuilder.fromSharedImage("content://media/1", "Screenshot")
        assertEquals(ContentType.IMAGE, draft.contentType)
        assertEquals("content://media/1", draft.localUri)
    }

    @Test
    fun `shared pdf keeps its uri and type`() {
        val draft = ShareDraftBuilder.fromSharedPdf("content://docs/2", "paper.pdf")
        assertEquals(ContentType.PDF, draft.contentType)
        assertEquals("paper.pdf", draft.title)
    }

    @Test
    fun `tag suggestions are distinct and bounded`() {
        val tags = ShareDraftBuilder.suggestTags(
            "design design typography typography spacing rhythm colour", limit = 3
        )
        assertEquals(tags.distinct(), tags)
        assertTrue(tags.size <= 3)
    }
}
