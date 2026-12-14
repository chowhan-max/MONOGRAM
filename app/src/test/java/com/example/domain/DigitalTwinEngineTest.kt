package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigitalTwinEngineTest {

    @Test
    fun toneLearner_infersDirectToneForShortMessages() {
        val sent = listOf(
            "Shipped the build.",
            "Meeting at 4.",
            "Looks good.",
            "Send link.",
            "Confirmed.",
        )
        val snapshot = DigitalTwinMath.learnToneFromMessages(sent)
        assertEquals(TwinToneStyle.EXECUTIVE_DIRECT, snapshot.inferredStyle)
        assertTrue(snapshot.avgWords <= 6)
    }

    @Test
    fun groupBriefing_distills300UnreadMessagesInto10SecondSpokenScript() {
        val messages = buildList {
            repeat(295) { idx ->
                add(
                    TwinGroupMessageSample(
                        senderHandle = if (idx % 3 == 0) "priya" else "arjun",
                        body = "Random hangout chatter number $idx about playlist vibes and coffee",
                    ),
                )
            }
            add(TwinGroupMessageSample("priya", "Confirmed: rooftop dinner tomorrow at 8 PM, bring cameras!"))
            add(TwinGroupMessageSample("arjun", "@alex can you confirm if you're driving tomorrow?"))
            add(TwinGroupMessageSample("neha", "Booked table for 6 people at Sky Deck."))
            add(TwinGroupMessageSample("priya", "Let's meet by 7:45 PM sharp."))
            add(TwinGroupMessageSample("arjun", "Agreed!"))
        }

        val briefing = DigitalTwinMath.summarizeGroupThread(
            groupName = "Weekend Crew",
            messages = messages,
            ownerHandle = "alex",
            persona = TwinPersonaProfile(ownerHandle = "alex", toneStyle = TwinToneStyle.CONCISE_WITTY),
        )

        assertEquals(300, briefing.totalMessagesAnalyzed)
        assertTrue("Expected mention flag for @alex", briefing.mentionsYou)
        assertTrue("Spoken script should fit in ~10s (<=35 words)", briefing.spokenScript.split(Regex("\\s+")).size <= 36)
        assertTrue("Estimated speech should be <= 12s", briefing.estimatedSpeechSeconds in 3..12)
        assertTrue("Should extract key bullets", briefing.keyBullets.isNotEmpty())
        assertTrue("Should extract action items", briefing.actionItems.isNotEmpty())
    }

    @Test
    fun hangoutNegotiator_findsOptimalEveningOverlapBetweenTwoTwins() {
        val mySlots = listOf(
            TwinScheduleSlot("m1", "Today", 18, 21, true, "Evening"),
            TwinScheduleSlot("m2", "Tomorrow", 12, 13, true, "Quick lunch"),
        )
        val friendSlots = listOf(
            TwinScheduleSlot("f1", "Today", 19, 22, true, "Free after 7"),
            TwinScheduleSlot("f2", "Tomorrow", 12, 13, true, "Lunch"),
        )

        val proposal = DigitalTwinMath.negotiateHangoutSlot(
            mySlots = mySlots,
            friendSlots = friendSlots,
            myHandle = "alex",
            friendHandle = "maya",
            activityHint = "ramen night",
            toneStyle = TwinToneStyle.WARM_CASUAL,
        )

        assertNotNull(proposal.matchedSlot)
        assertEquals("Today", proposal.matchedSlot!!.dayLabel)
        assertEquals(19, proposal.matchedSlot!!.startHour)
        assertEquals(21, proposal.matchedSlot!!.endHour)
        assertTrue(proposal.confidencePercent >= 80)
        assertTrue(proposal.readyToSendMessage.contains("ramen night"))
        assertEquals(3, proposal.transcript.size)
    }

    @Test
    fun offlineAvatarQA_answersAvailabilityAndRecentWorkInPersona() {
        val persona = TwinPersonaProfile(
            ownerHandle = "maya",
            bio = "Architectural photographer & coffee nerd",
            toneStyle = TwinToneStyle.CREATIVE_POETIC,
        )
        val freeReply = DigitalTwinMath.answerProfileQuestionOffline(
            targetHandle = "maya",
            bio = persona.bio,
            recentCaptions = listOf("Golden hour brutalist concrete study in Kyoto"),
            persona = persona,
            visitorQuestion = "When are you free to meet?",
        )
        assertTrue(freeReply.contains("maya"))
        assertTrue(freeReply.contains("Today") || freeReply.contains("window"))

        val workReply = DigitalTwinMath.answerProfileQuestionOffline(
            targetHandle = "maya",
            bio = persona.bio,
            recentCaptions = listOf("Golden hour brutalist concrete study in Kyoto"),
            persona = persona,
            visitorQuestion = "What project have you been posting lately?",
        )
        assertTrue(workReply.contains("Kyoto"))
    }
}
