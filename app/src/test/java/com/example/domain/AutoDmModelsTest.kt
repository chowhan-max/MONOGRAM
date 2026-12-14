package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDmModelsTest {

    @Test
    fun parseKeywords_trimsLowercasesAndDeduplicates() {
        val parsed = AutoDmMatcher.parseKeywords(" LINK, guide ; Drop\nlink ,  GUIDE  , ")
        assertEquals(listOf("link", "guide", "drop"), parsed)
    }

    @Test
    fun matchesComment_specificKeywordIsCaseInsensitiveWholeWord() {
        val rule = AutoDmRule(
            postId = "post-1",
            enabled = true,
            triggerMode = AutoDmTriggerMode.SPECIFIC_KEYWORD,
            keywords = "LINK, guide, #drop",
            dmMessage = "Here is the guide!",
        )

        assertTrue(AutoDmMatcher.matchesComment(rule, "Please send the link!"))
        assertTrue(AutoDmMatcher.matchesComment(rule, "GUIDE"))
        assertTrue(AutoDmMatcher.matchesComment(rule, "Yes #DROP please"))
        assertFalse(AutoDmMatcher.matchesComment(rule, "I linked my friend earlier"))
        assertFalse(AutoDmMatcher.matchesComment(rule, "Great photo"))
        assertFalse(AutoDmMatcher.matchesComment(rule, "   "))
    }

    @Test
    fun matchesComment_anyCommentAndDisabledChecks() {
        val anyRule = AutoDmRule(
            postId = "post-2",
            enabled = true,
            triggerMode = AutoDmTriggerMode.ANY_COMMENT,
            dmMessage = "Sent!",
        )
        assertTrue(AutoDmMatcher.matchesComment(anyRule, "Love this!"))
        assertFalse(AutoDmMatcher.matchesComment(anyRule, ""))

        val disabled = anyRule.copy(enabled = false)
        assertFalse(AutoDmMatcher.matchesComment(disabled, "Love this!"))
        assertFalse(AutoDmMatcher.matchesComment(null, "Love this!"))
    }

    @Test
    fun canTriggerForUser_blocksCreatorAndDuplicates() {
        val rule = AutoDmRule(
            postId = "post-3",
            enabled = true,
            triggerMode = AutoDmTriggerMode.ANY_COMMENT,
            dmMessage = "Hello",
        )

        assertTrue(
            AutoDmMatcher.canTriggerForUser(
                rule = rule,
                creatorUserId = "creator-1",
                commenterUserId = "fan-1",
                alreadyDelivered = false,
            ),
        )
        assertFalse(
            AutoDmMatcher.canTriggerForUser(
                rule = rule,
                creatorUserId = "creator-1",
                commenterUserId = "creator-1",
                alreadyDelivered = false,
            ),
        )
        assertFalse(
            AutoDmMatcher.canTriggerForUser(
                rule = rule,
                creatorUserId = "creator-1",
                commenterUserId = "fan-1",
                alreadyDelivered = true,
            ),
        )
    }

    @Test
    fun messageCodec_roundtripsAndSanitizesUnsafeUrls() {
        val payload = AutoDmMessagePayload(
            postId = "post-99",
            creatorUsername = "monogram_studio",
            message = "Thanks for commenting! Check the presets & guide inside.",
            ctaLabel = "Open Resource",
            ctaUrl = "monogram.app/guide?ref=drop",
            isFollowPrompt = false,
        )
        val wire = AutoDmMessageCodec.encode(payload)
        assertTrue(AutoDmMessageCodec.isAutoDmMessage(wire))

        val decoded = AutoDmMessageCodec.decode(wire)
        assertNotNull(decoded)
        assertEquals("post-99", decoded?.postId)
        assertEquals("monogram_studio", decoded?.creatorUsername)
        assertEquals("Thanks for commenting! Check the presets & guide inside.", decoded?.message)
        assertEquals("Open Resource", decoded?.ctaLabel)
        assertEquals("https://monogram.app/guide?ref=drop", decoded?.ctaUrl)
        assertFalse(decoded?.isFollowPrompt ?: true)

        assertEquals("", AutoDmMessageCodec.normalizeActionUrl("javascript:alert(1)"))
        assertEquals("", AutoDmMessageCodec.normalizeActionUrl("file:///etc/passwd"))
        assertNull(AutoDmMessageCodec.decode("Regular message text"))
        assertTrue(AutoDmMessageCodec.formatInboxPreview(wire).startsWith("Auto DM:"))
    }
}
