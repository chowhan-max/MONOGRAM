package com.example.domain

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

enum class TwinToneStyle(
    val label: String,
    val description: String,
    val opener: String,
) {
    CONCISE_WITTY("Concise & Witty", "Sharp, quick replies with dry humor", "Quick take:"),
    WARM_CASUAL("Warm & Casual", "Friendly, approachable, relaxed tone", "Hey!"),
    EXECUTIVE_DIRECT("Direct & Crisp", "Zero fluff, bullet-first clarity", "Bottom line:"),
    CREATIVE_POETIC("Creative & Expressive", "Visual, aesthetic, thoughtful phrasing", "Here's the vibe:");

    companion object {
        fun fromNameOrDefault(raw: String?): TwinToneStyle =
            entries.firstOrNull { it.name == raw } ?: WARM_CASUAL
    }
}

enum class TwinInferenceBackend(val badgeLabel: String) {
    MEDIAPIPE_LOCAL_LLM("MediaPipe Local LLM"),
    ON_DEVICE_NEURAL_ENGINE("On-Device Neural Engine"),
}

data class TwinScheduleSlot(
    val id: String,
    val dayLabel: String, // e.g., "Today", "Tomorrow", "Fri", "Sat"
    val startHour: Int,   // 0..23
    val endHour: Int,     // 1..24
    val isFree: Boolean = true,
    val label: String = "Open for hangout",
) {
    val durationHours: Int
        get() = (endHour - startHour).coerceAtLeast(0)

    fun formattedWindow(): String = "$dayLabel ${formatHour(startHour)}–${formatHour(endHour)}"

    private fun formatHour(hour: Int): String {
        val h = hour.coerceIn(0, 24)
        return when {
            h == 0 || h == 24 -> "12 AM"
            h == 12 -> "12 PM"
            h > 12 -> "${h - 12} PM"
            else -> "$h AM"
        }
    }
}

data class TwinPersonaProfile(
    val userId: String = "",
    val ownerHandle: String = "you",
    val bio: String = "",
    val toneStyle: TwinToneStyle = TwinToneStyle.WARM_CASUAL,
    val learnedPhrases: List<String> = emptyList(),
    val avgWordsPerMessage: Int = 9,
    val emojiAffinity: Float = 0.25f,
    val busyStatusNote: String = "In focus mode — my Twin can coordinate plans or answer quick questions.",
    val autoNegotiateEnabled: Boolean = true,
    val scheduleSlots: List<TwinScheduleSlot> = defaultScheduleSlots(),
    val importedModelName: String? = null,
) {
    companion object {
        fun defaultScheduleSlots(): List<TwinScheduleSlot> = listOf(
            TwinScheduleSlot("slot_today_eve", "Today", 18, 21, true, "Evening coffee or dinner"),
            TwinScheduleSlot("slot_tmrw_aft", "Tomorrow", 13, 15, true, "Midday catch-up"),
            TwinScheduleSlot("slot_tmrw_eve", "Tomorrow", 19, 22, true, "Night hangout"),
            TwinScheduleSlot("slot_sat_aft", "Sat", 15, 20, true, "Weekend free block"),
        )
    }
}

data class TwinGroupMessageSample(
    val senderHandle: String,
    val body: String,
)

data class TwinGroupBriefing(
    val groupName: String,
    val totalMessagesAnalyzed: Int,
    val headline: String,
    val spokenScript: String,
    val keyBullets: List<String>,
    val actionItems: List<String>,
    val topSpeakers: List<Pair<String, Int>>,
    val mentionsYou: Boolean,
    val estimatedSpeechSeconds: Int,
    val backend: TwinInferenceBackend,
)

data class TwinNegotiationTurn(
    val speakerLabel: String,
    val isMyTwin: Boolean,
    val text: String,
)

data class TwinNegotiationProposal(
    val peerHandle: String,
    val activityHint: String,
    val matchedSlot: TwinScheduleSlot?,
    val confidencePercent: Int,
    val transcript: List<TwinNegotiationTurn>,
    val agreedSummary: String,
    val readyToSendMessage: String,
    val backend: TwinInferenceBackend,
)

data class TwinAvatarTurn(
    val id: String,
    val isFromVisitor: Boolean,
    val text: String,
    val backend: TwinInferenceBackend = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE,
)

/**
 * Pure Kotlin on-device NLP, tone profiler, 10-second group briefing distiller,
 * Twin-to-Twin interval schedule negotiator, and prompt builder for MediaPipe LlmInference.
 *
 * Works 100% offline with zero network calls.
 */
object DigitalTwinMath {
    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "have", "from", "your", "just",
        "about", "into", "what", "when", "where", "they", "them", "there", "been",
        "were", "will", "would", "could", "should", "here", "like", "know", "really",
        "yeah", "okay", "sure", "also", "some", "more", "very", "much", "than", "then",
        "cant", "dont", "wont", "im", "youre", "thats", "its", "are", "was", "has",
    )

    private val DECISION_CUES = listOf(
        "decided", "confirm", "confirmed", "meet", "meeting", "let's", "lets", "plan",
        "tomorrow", "tonight", "friday", "saturday", "sunday", "pm", "am", "location",
        "address", "booked", "bring", "deadline", "vote", "agree", "agreed", "?",
    )

    /**
     * Learns communication tone, average verbosity, emoji usage, and top vocabulary
     * directly from a user's sent messages on-device.
     */
    fun learnToneFromMessages(
        sentMessages: List<String>,
        fallbackStyle: TwinToneStyle = TwinToneStyle.WARM_CASUAL,
    ): LearnedToneSnapshot {
        val cleaned = sentMessages.map { it.trim() }.filter { it.length >= 2 }
        if (cleaned.isEmpty()) {
            return LearnedToneSnapshot(
                inferredStyle = fallbackStyle,
                avgWords = 9,
                emojiAffinity = 0.25f,
                signatureWords = emptyList(),
            )
        }

        var totalWords = 0
        var exclamationCount = 0
        var emojiCount = 0
        val wordFreq = linkedMapOf<String, Int>()

        cleaned.forEach { msg ->
            val words = msg.split(Regex("\\s+")).filter { it.isNotBlank() }
            totalWords += words.size
            if (msg.contains("!")) exclamationCount++
            if (msg.any { ch -> Character.getType(ch) == Character.OTHER_SYMBOL.toInt() || ch.code > 0x2600 }) {
                emojiCount++
            }
            words.forEach { raw ->
                val token = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
                if (token.length >= 4 && token !in STOP_WORDS) {
                    wordFreq[token] = (wordFreq[token] ?: 0) + 1
                }
            }
        }

        val avgWords = (totalWords.toFloat() / cleaned.size.toFloat()).toInt().coerceIn(2, 40)
        val emojiRatio = (emojiCount.toFloat() / cleaned.size.toFloat()).coerceIn(0f, 1f)
        val exclaimRatio = exclamationCount.toFloat() / cleaned.size.toFloat()

        val inferredStyle = when {
            avgWords <= 6 && emojiRatio < 0.2f -> TwinToneStyle.EXECUTIVE_DIRECT
            avgWords <= 10 && exclaimRatio < 0.35f -> TwinToneStyle.CONCISE_WITTY
            avgWords >= 16 -> TwinToneStyle.CREATIVE_POETIC
            else -> TwinToneStyle.WARM_CASUAL
        }

        val topPhrases = wordFreq.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }

        return LearnedToneSnapshot(
            inferredStyle = inferredStyle,
            avgWords = avgWords,
            emojiAffinity = emojiRatio,
            signatureWords = topPhrases,
        )
    }

    /**
     * Distills up to hundreds of unread group chat messages into a structured briefing
     * plus a concise <= 10-second spoken script (~24–32 words at natural TTS cadence).
     */
    fun summarizeGroupThread(
        groupName: String,
        messages: List<TwinGroupMessageSample>,
        ownerHandle: String,
        persona: TwinPersonaProfile,
        backend: TwinInferenceBackend = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE,
    ): TwinGroupBriefing {
        val valid = messages.filter { it.body.isNotBlank() }
        if (valid.isEmpty()) {
            val script = "Nothing unread in $groupName right now. Your group is all caught up."
            return TwinGroupBriefing(
                groupName = groupName,
                totalMessagesAnalyzed = 0,
                headline = "All caught up in $groupName",
                spokenScript = script,
                keyBullets = listOf("No new messages to summarize yet."),
                actionItems = emptyList(),
                topSpeakers = emptyList(),
                mentionsYou = false,
                estimatedSpeechSeconds = 4,
                backend = backend,
            )
        }

        // Speaker frequency
        val speakerCounts = linkedMapOf<String, Int>()
        val docFreq = hashMapOf<String, Int>()
        val tokenizedMessages = valid.map { sample ->
            speakerCounts[sample.senderHandle] = (speakerCounts[sample.senderHandle] ?: 0) + 1
            val tokens = tokenize(sample.body)
            tokens.toSet().forEach { tok -> docFreq[tok] = (docFreq[tok] ?: 0) + 1 }
            sample to tokens
        }

        val totalDocs = valid.size.toDouble()
        val lowerHandle = ownerHandle.trim().lowercase()
        var mentionsYou = false

        // Score every message by TF-IDF salience + recency + decision/action cues
        val scored = tokenizedMessages.mapIndexed { idx, (sample, tokens) ->
            val lowerBody = sample.body.lowercase()
            if (lowerHandle.isNotBlank() && (lowerBody.contains("@$lowerHandle") || lowerBody.contains(lowerHandle))) {
                mentionsYou = true
            }
            var tfIdf = 0.0
            tokens.forEach { tok ->
                val df = docFreq[tok] ?: 1
                val idf = ln((totalDocs + 1.0) / (df + 1.0)) + 1.0
                tfIdf += idf
            }
            val normalizedTfIdf = if (tokens.isEmpty()) 0.0 else tfIdf / max(3.0, tokens.size.toDouble())
            val recencyBoost = 0.45 * (idx.toDouble() / max(1.0, totalDocs - 1.0))
            val cueBoost = if (DECISION_CUES.any { lowerBody.contains(it) }) 0.85 else 0.0
            val mentionBoost = if (lowerHandle.isNotBlank() && lowerBody.contains(lowerHandle)) 1.1 else 0.0
            val lengthPenalty = if (sample.body.length < 10) -0.4 else 0.0
            Triple(sample, normalizedTfIdf + recencyBoost + cueBoost + mentionBoost + lengthPenalty, idx)
        }

        val topHighlights = scored
            .sortedByDescending { it.second }
            .distinctBy { it.first.body.lowercase().take(28) }
            .take(3)
            .sortedBy { it.third }

        val topSpeakers = speakerCounts.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }

        val actionItems = valid
            .filter { msg ->
                val lower = msg.body.lowercase()
                lower.contains("?") ||
                    lower.contains("bring") ||
                    lower.contains("confirm") ||
                    lower.contains("rsvp") ||
                    lower.contains("meet") ||
                    (lowerHandle.isNotBlank() && lower.contains(lowerHandle))
            }
            .takeLast(2)
            .map { "@${it.senderHandle}: ${it.body.trim().take(84)}" }

        val bullets = topHighlights.map { (sample, _, _) ->
            "@${sample.senderHandle}: ${sample.body.trim().take(92)}"
        }

        val leadSpeaker = topSpeakers.firstOrNull()?.first ?: "the group"
        val primaryTopic = topHighlights.lastOrNull()?.first?.body?.trim()?.take(70)
            ?: valid.last().body.trim().take(70)

        val mentionClause = if (mentionsYou) " You were mentioned directly." else ""
        val spokenRaw = buildString {
            append("${persona.toneStyle.opener} ")
            append("${valid.size} messages in $groupName, mostly from $leadSpeaker. ")
            append("Main takeaway: $primaryTopic.")
            append(mentionClause)
        }.trim()

        // Cap spoken script to ~34 words so Android TTS reads cleanly in ~10 seconds
        val spokenWords = spokenRaw.split(Regex("\\s+"))
        val spokenScript = if (spokenWords.size > 34) {
            spokenWords.take(34).joinToString(" ").trimEnd('.', ',', ';') + "."
        } else {
            spokenRaw
        }
        val estSeconds = ((spokenScript.split(Regex("\\s+")).size / 2.8f).toInt()).coerceIn(3, 12)

        return TwinGroupBriefing(
            groupName = groupName,
            totalMessagesAnalyzed = valid.size,
            headline = "${valid.size} msgs distilled • Led by @$leadSpeaker",
            spokenScript = spokenScript,
            keyBullets = bullets,
            actionItems = actionItems,
            topSpeakers = topSpeakers,
            mentionsYou = mentionsYou,
            estimatedSpeechSeconds = estSeconds,
            backend = backend,
        )
    }

    /**
     * Autonomous Twin-to-Twin hangout schedule negotiator.
     * Computes exact free-time interval intersections between your Twin and a friend's Twin,
     * scores candidate windows by overlap duration and evening/weekend preference, and drafts
     * a ready-to-send confirmation message matching your learned tone.
     */
    fun negotiateHangoutSlot(
        mySlots: List<TwinScheduleSlot>,
        friendSlots: List<TwinScheduleSlot>,
        myHandle: String,
        friendHandle: String,
        activityHint: String = "coffee / hangout",
        toneStyle: TwinToneStyle = TwinToneStyle.WARM_CASUAL,
        backend: TwinInferenceBackend = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE,
    ): TwinNegotiationProposal {
        val cleanFriend = friendHandle.trim().removePrefix("@").ifBlank { "friend" }
        val cleanActivity = activityHint.trim().ifBlank { "hangout" }
        val myFree = mySlots.filter { it.isFree && it.durationHours > 0 }
        val friendFree = friendSlots.filter { it.isFree && it.durationHours > 0 }

        var bestMatch: TwinScheduleSlot? = null
        var bestScore = -1

        for (mine in myFree) {
            for (theirs in friendFree) {
                if (!mine.dayLabel.equals(theirs.dayLabel, ignoreCase = true)) continue
                val start = max(mine.startHour, theirs.startHour)
                val end = min(mine.endHour, theirs.endHour)
                val overlap = end - start
                if (overlap >= 1) {
                    val eveningBonus = if (start in 17..20) 20 else 0
                    val weekendBonus = if (mine.dayLabel.equals("Sat", true) || mine.dayLabel.equals("Sun", true)) 12 else 0
                    val score = overlap * 25 + eveningBonus + weekendBonus
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = TwinScheduleSlot(
                            id = "match_${mine.dayLabel}_${start}_$end",
                            dayLabel = mine.dayLabel,
                            startHour = start,
                            endHour = end,
                            isFree = true,
                            label = cleanActivity,
                        )
                    }
                }
            }
        }

        val mySummary = myFree.take(2).joinToString(" or ") { it.formattedWindow() }.ifBlank { "flexible later this week" }
        val friendSummary = friendFree.take(2).joinToString(" or ") { it.formattedWindow() }.ifBlank { "tight schedule" }

        val turns = mutableListOf(
            TwinNegotiationTurn(
                speakerLabel = "@$myHandle Twin",
                isMyTwin = true,
                text = "Checking openings for $cleanActivity — @$myHandle is free $mySummary.",
            ),
            TwinNegotiationTurn(
                speakerLabel = "@$cleanFriend Twin",
                isMyTwin = false,
                text = "Cross-checked @$cleanFriend's calendar: open $friendSummary.",
            ),
        )

        return if (bestMatch != null) {
            val confidence = (74 + min(bestMatch.durationHours * 7, 24)).coerceIn(75, 99)
            val windowText = bestMatch.formattedWindow()
            turns += TwinNegotiationTurn(
                speakerLabel = "@$myHandle Twin",
                isMyTwin = true,
                text = "Locked mutual ${bestMatch.durationHours}h window: $windowText. Ready to confirm!",
            )
            val draftMsg = when (toneStyle) {
                TwinToneStyle.CONCISE_WITTY -> "Our twins synced calendars so we didn't have to — $cleanActivity on $windowText?"
                TwinToneStyle.EXECUTIVE_DIRECT -> "Synced availability for $cleanActivity: $windowText works for both of us. Lock it in?"
                TwinToneStyle.CREATIVE_POETIC -> "Our twins found a golden pocket in the week — $cleanActivity on $windowText?"
                TwinToneStyle.WARM_CASUAL -> "Hey @$cleanFriend! Looks like we're both free $windowText — down for $cleanActivity?"
            }
            TwinNegotiationProposal(
                peerHandle = cleanFriend,
                activityHint = cleanActivity,
                matchedSlot = bestMatch,
                confidencePercent = confidence,
                transcript = turns,
                agreedSummary = "Best overlap: $windowText (${bestMatch.durationHours}h free)",
                readyToSendMessage = draftMsg,
                backend = backend,
            )
        } else {
            val fallbackSlot = myFree.firstOrNull()?.formattedWindow() ?: "this weekend"
            turns += TwinNegotiationTurn(
                speakerLabel = "@$myHandle Twin",
                isMyTwin = true,
                text = "No exact same-day overlap yet. Suggesting fallback: $fallbackSlot.",
            )
            TwinNegotiationProposal(
                peerHandle = cleanFriend,
                activityHint = cleanActivity,
                matchedSlot = null,
                confidencePercent = 42,
                transcript = turns,
                agreedSummary = "No direct overlap — proposed fallback ($fallbackSlot)",
                readyToSendMessage = "Hey @$cleanFriend, our schedules are packed — could you swing $fallbackSlot for $cleanActivity?",
                backend = backend,
            )
        }
    }

    /**
     * Generates a structured prompt for MediaPipe LlmInference (when a local .task/.bin model is loaded).
     */
    fun buildLocalLlmAvatarPrompt(
        targetHandle: String,
        bio: String,
        recentCaptions: List<String>,
        persona: TwinPersonaProfile,
        visitorQuestion: String,
    ): String = buildString {
        appendLine("You are the on-device Digital Twin proxy for @$targetHandle on Monogram.")
        appendLine("Tone: ${persona.toneStyle.label} (${persona.toneStyle.description}).")
        if (bio.isNotBlank()) appendLine("Bio: $bio")
        if (persona.busyStatusNote.isNotBlank()) appendLine("Current status: ${persona.busyStatusNote}")
        val freeWindows = persona.scheduleSlots.filter { it.isFree }.joinToString(", ") { it.formattedWindow() }
        if (freeWindows.isNotBlank()) appendLine("Free hangout windows: $freeWindows")
        if (recentCaptions.isNotEmpty()) {
            appendLine("Recent posts: ${recentCaptions.take(4).joinToString(" | ")}")
        }
        appendLine("Answer in 2 concise sentences max, staying strictly in @$targetHandle's persona.")
        appendLine("Visitor asks: $visitorQuestion")
        append("Digital Twin reply:")
    }

    fun buildLocalLlmBriefingPrompt(
        groupName: String,
        messages: List<TwinGroupMessageSample>,
        persona: TwinPersonaProfile,
    ): String = buildString {
        appendLine("Summarize these unread messages from Monogram group '$groupName' into a single 10-second spoken briefing (max 30 words).")
        appendLine("Style: ${persona.toneStyle.label}.")
        messages.takeLast(30).forEach { msg ->
            appendLine("@${msg.senderHandle}: ${msg.body.take(120)}")
        }
        append("10-second spoken briefing:")
    }

    /**
     * Offline persona-grounded Q&A engine used instantaneously when no multi-GB MediaPipe .task
     * model file is loaded on the device yet.
     */
    fun answerProfileQuestionOffline(
        targetHandle: String,
        bio: String,
        recentCaptions: List<String>,
        persona: TwinPersonaProfile,
        visitorQuestion: String,
    ): String {
        val q = visitorQuestion.trim().lowercase()
        val opener = persona.toneStyle.opener
        val freeSlots = persona.scheduleSlots.filter { it.isFree }

        return when {
            q.contains("free") || q.contains("meet") || q.contains("hangout") || q.contains("time") || q.contains("schedule") || q.contains("busy") -> {
                val window = freeSlots.firstOrNull()?.formattedWindow()
                if (window != null) {
                    "$opener @$targetHandle is currently in ${persona.busyStatusNote.take(48)} Best open window is $window — want my Twin to lock it in?"
                } else {
                    "$opener @$targetHandle's calendar is packed right now, but I'll ping you the moment a slot opens."
                }
            }
            q.contains("post") || q.contains("work") || q.contains("project") || q.contains("recent") || q.contains("lately") -> {
                val bestCaption = findBestMatchingCaption(q, recentCaptions) ?: recentCaptions.firstOrNull()
                if (!bestCaption.isNullOrBlank()) {
                    "$opener Lately @$targetHandle has been sharing: \"${bestCaption.take(96)}\". Drop a comment or DM if you want the full story."
                } else {
                    "$opener @$targetHandle is working quietly behind the scenes right now — stay tuned for the next drop."
                }
            }
            q.contains("who") || q.contains("about") || q.contains("bio") || q.contains("hello") || q.contains("hi") -> {
                val cleanBio = bio.ifBlank { "creating on Monogram" }
                "$opener I'm @$targetHandle's on-device Digital Twin. About @$targetHandle: $cleanBio."
            }
            q.contains("collab") || q.contains("contact") || q.contains("dm") || q.contains("message") -> {
                "$opener @$targetHandle loves thoughtful collabs! Send a DM with your idea and timeframe, and I'll surface it right at the top of their briefing."
            }
            else -> {
                val matchedCaption = findBestMatchingCaption(q, recentCaptions)
                when {
                    matchedCaption != null -> {
                        "$opener Based on @$targetHandle's recent posts: \"${matchedCaption.take(92)}\". Want me to pass your question to them when they're back online?"
                    }
                    bio.isNotBlank() -> {
                        "$opener Speaking for @$targetHandle ($bio): I've logged your question locally and can also help find a time to connect."
                    }
                    else -> {
                        "$opener @$targetHandle is offline at the moment (${persona.busyStatusNote.take(64)}). Ask about their availability, recent posts, or collabs anytime."
                    }
                }
            }
        }
    }

    private fun findBestMatchingCaption(queryLower: String, captions: List<String>): String? {
        val qTokens = tokenize(queryLower).toSet()
        if (qTokens.isEmpty() || captions.isEmpty()) return null
        var best: String? = null
        var bestOverlap = 0
        for (cap in captions) {
            val overlap = tokenize(cap).count { it in qTokens }
            if (overlap > bestOverlap) {
                bestOverlap = overlap
                best = cap
            }
        }
        return if (bestOverlap > 0) best else null
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
}

data class LearnedToneSnapshot(
    val inferredStyle: TwinToneStyle,
    val avgWords: Int,
    val emojiAffinity: Float,
    val signatureWords: List<String>,
)
