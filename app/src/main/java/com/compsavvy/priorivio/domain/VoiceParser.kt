package com.compsavvy.priorivio.domain

import java.util.Calendar

sealed interface VoiceIntent {
    data class AddTask(val title: String, val priority: Int, val dueAt: Long?) : VoiceIntent
    data class Complete(val query: String) : VoiceIntent
    data object ShowPending : VoiceIntent
    data object ShowScore : VoiceIntent
    data object NextAction : VoiceIntent
    data class StartFocus(val minutes: Int) : VoiceIntent
    data class Unknown(val text: String) : VoiceIntent
}

/**
 * Rule-based natural-language parser (English, Hindi, Marathi keywords).
 * It turns free speech into structured intents; the UI always shows the result
 * for confirmation before anything is executed.
 */
object VoiceParser {
    private val numberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5, "छह" to 6, "सात" to 7,
        "आठ" to 8, "नौ" to 9, "दस" to 10, "ग्यारह" to 11, "बारह" to 12,
        "दोन" to 2, "तीन्" to 3, "पाच" to 5, "सहा" to 6, "नऊ" to 9, "दहा" to 10, "अकरा" to 11, "बारा" to 12,
        "पंचवीस" to 25, "पच्चीस" to 25, "तीस" to 30, "पंधरा" to 15, "पंद्रह" to 15, "बीस" to 20, "वीस" to 20,
        "twenty" to 20, "fifteen" to 15, "thirty" to 30, "forty" to 40, "fortyfive" to 45,
    )

    private val stop = setOf(
        "add", "create", "remind", "me", "to", "a", "an", "the", "at", "on", "for", "my", "please", "set", "reminder",
        "tomorrow", "today", "tonight", "high", "low", "medium", "critical", "urgent", "priority", "high-priority",
        "low-priority", "am", "pm", "in", "morning", "evening", "afternoon", "make", "put", "task",
        "लगाओ", "डालो", "कल", "आज", "उद्या", "आता", "सकाळी", "सुबह", "शाम", "दोपहर", "संध्याकाळी", "बजे", "वाजता",
        "हाई", "लो", "प्रायोरिटी", "में", "ठेव", "दे", "आठवण", "करून", "रिमाइंडर", "का", "की", "को", "है", "हाय",
    )

    fun parse(raw: String, now: Long = System.currentTimeMillis()): VoiceIntent {
        val text = raw.trim()
        if (text.isEmpty()) return VoiceIntent.Unknown(raw)
        val t = text.lowercase()
        val tokens = t.split(Regex("[\\s,.।?!]+")).filter { it.isNotBlank() }

        // Focus timer
        if (t.contains("focus") || t.contains("फोकस") || t.contains("pomodoro")) {
            val mins = Regex("(\\d{1,3})").find(t)?.value?.toIntOrNull()
                ?: tokens.firstNotNullOfOrNull { numberWords[it] }
                ?: 25
            return VoiceIntent.StartFocus(mins.coerceIn(1, 180))
        }
        // Score
        if ((t.contains("score") || t.contains("स्कोअर") || t.contains("स्कोर")) &&
            !t.startsWith("add") && !t.contains("remind")
        ) return VoiceIntent.ShowScore
        // Next action
        if (t.contains("what should i do") || t.contains("next task") || t.contains("next best") ||
            t.contains("आगे क्या") || t.contains("पुढे काय") || t.contains("अगला काम")
        ) return VoiceIntent.NextAction
        // Show / list
        val showWords = listOf("दिखाओ", "दिखाइए", "दाखव", "pending tasks", "show my", "show me", "list my", "what are my")
        if ((t.startsWith("show") || t.startsWith("list") || showWords.any { t.contains(it) }) &&
            !t.contains("remind") && !t.startsWith("add")
        ) return VoiceIntent.ShowPending
        // Complete
        val completeStarts = listOf("complete", "finish", "mark", "done with")
        if (completeStarts.any { t.startsWith(it) } || t.contains("पूरा कर") || t.contains("पूर्ण कर")) {
            val fillers = setOf("complete", "finish", "mark", "as", "done", "with", "my", "the", "task", "completed")
            val q = tokens.filter { it !in fillers }.joinToString(" ")
            return VoiceIntent.Complete(q.ifBlank { text })
        }

        // Add task (default)
        val priority = when {
            Regex("\\b(critical|urgent|p1)\\b").containsMatchIn(t) -> 1
            Regex("\\b(high|p2)\\b").containsMatchIn(t) || t.contains("हाई") || t.contains("हाय") -> 2
            Regex("\\b(low|p4)\\b").containsMatchIn(t) || t.contains("लो ") -> 4
            Regex("\\b(optional|p5)\\b").containsMatchIn(t) -> 5
            else -> 3
        }
        val dayOffset = when {
            t.contains("tomorrow") || t.contains("कल") || t.contains("उद्या") -> 1
            t.contains("today") || t.contains("tonight") || t.contains("आज") || t.contains("आता") -> 0
            else -> null
        }
        val pm = t.contains("pm") || t.contains("evening") || t.contains("afternoon") ||
            t.contains("शाम") || t.contains("दोपहर") || t.contains("संध्याकाळी")
        val am = t.contains("am") && Regex("\\d\\s*am").containsMatchIn(t) ||
            t.contains("morning") || t.contains("सुबह") || t.contains("सकाळी")

        var hour: Int? = null
        var minute = 0
        Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)").find(t)?.let { m ->
            hour = m.groupValues[1].toInt(); minute = m.groupValues[2].toIntOrNull() ?: 0
            val isPm = m.groupValues[3] == "pm"
            if (isPm && hour!! < 12) hour = hour!! + 12
            if (!isPm && hour == 12) hour = 0
        }
        if (hour == null) {
            Regex("(?:at\\s+)(\\d{1,2})(?::(\\d{2}))?").find(t)?.let { m ->
                hour = m.groupValues[1].toInt(); minute = m.groupValues[2].toIntOrNull() ?: 0
                hour = adjustPeriod(hour!!, am, pm)
            }
        }
        if (hour == null) {
            Regex("(\\S+)\\s*(बजे|वाजता)").find(t)?.let { m ->
                val n = m.groupValues[1].toIntOrNull() ?: numberWords[m.groupValues[1]]
                if (n != null) hour = adjustPeriod(n, am, pm)
            }
        }
        if (hour != null && hour!! !in 0..23) hour = null

        val dueAt: Long? = if (dayOffset == null && hour == null) null else {
            val c = Calendar.getInstance().apply { timeInMillis = now }
            c.add(Calendar.DAY_OF_YEAR, dayOffset ?: 0)
            c.set(Calendar.HOUR_OF_DAY, hour ?: 18)
            c.set(Calendar.MINUTE, if (hour != null) minute else 0)
            c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            if (dayOffset == null && c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
            c.timeInMillis
        }

        val timeTokenRe = Regex("^\\d{1,2}(:\\d{2})?(am|pm)?$")
        val titleTokens = tokens.filterIndexed { i, tok ->
            val beforeClock = i + 1 < tokens.size && tokens[i + 1] in setOf("बजे", "वाजता")
            tok !in stop && !timeTokenRe.matches(tok) && !(beforeClock && numberWords.containsKey(tok))
        }
        val title = titleTokens.joinToString(" ").ifBlank { text }.replaceFirstChar { it.uppercase() }
        return VoiceIntent.AddTask(title, priority, dueAt)
    }

    private fun adjustPeriod(h: Int, am: Boolean, pm: Boolean): Int = when {
        pm && h < 12 -> h + 12
        am && h == 12 -> 0
        !am && !pm && h in 1..6 -> h + 12 // bare "at 4" almost always means afternoon
        else -> h
    }

    val supportedLanguages = listOf(
        "English (India)" to "en-IN", "Hindi" to "hi-IN", "Marathi" to "mr-IN", "Gujarati" to "gu-IN",
        "Tamil" to "ta-IN", "Telugu" to "te-IN", "Kannada" to "kn-IN", "Malayalam" to "ml-IN",
        "Bengali" to "bn-IN", "Punjabi" to "pa-IN", "Urdu" to "ur-IN", "Odia" to "or-IN",
        "Arabic" to "ar", "French" to "fr-FR", "Spanish" to "es-ES", "German" to "de-DE",
        "Italian" to "it-IT", "Portuguese" to "pt-PT", "Russian" to "ru-RU", "Japanese" to "ja-JP",
        "Korean" to "ko-KR", "Mandarin" to "zh-CN", "English (US)" to "en-US",
    )
}
