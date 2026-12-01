package com.compsavvy.priorivio

import com.compsavvy.priorivio.domain.VoiceIntent
import com.compsavvy.priorivio.domain.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VoiceParserTest {
    // Wed 2 Dec 2026, 08:00 local
    private val now = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 2, 8, 0, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun at(dayOffset: Int, hour: Int) = Calendar.getInstance().apply {
        timeInMillis = now; add(Calendar.DAY_OF_YEAR, dayOffset)
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test fun addHighPriorityMeetingTomorrow() {
        val r = VoiceParser.parse("Add a high-priority meeting tomorrow at 10 AM", now) as VoiceIntent.AddTask
        assertEquals("Meeting", r.title)
        assertEquals(2, r.priority)
        assertEquals(at(1, 10), r.dueAt)
    }

    @Test fun remindMeToday4pm() {
        val r = VoiceParser.parse("Remind me to call the client at 4 PM", now) as VoiceIntent.AddTask
        assertEquals("Call client", r.title)
        assertEquals(3, r.priority)
        assertEquals(at(0, 16), r.dueAt)
    }

    @Test fun showPending() = assertEquals(VoiceIntent.ShowPending, VoiceParser.parse("Show my pending tasks", now))
    @Test fun nextAction() = assertEquals(VoiceIntent.NextAction, VoiceParser.parse("What should I do next?", now))
    @Test fun focus25() = assertEquals(VoiceIntent.StartFocus(25), VoiceParser.parse("Start a 25-minute focus session", now))

    @Test fun completeByName() {
        val r = VoiceParser.parse("Complete my website design task", now) as VoiceIntent.Complete
        assertEquals("website design", r.query)
    }

    @Test fun hindiReminder() {
        val r = VoiceParser.parse("कल सुबह दस बजे मीटिंग का रिमाइंडर लगाओ।", now) as VoiceIntent.AddTask
        assertEquals("मीटिंग", r.title)
        assertEquals(at(1, 10), r.dueAt)
    }

    @Test fun marathiReminder() {
        val r = VoiceParser.parse("उद्या सकाळी दहा वाजता मीटिंगची आठवण करून दे", now) as VoiceIntent.AddTask
        assertEquals(at(1, 10), r.dueAt)
    }

    @Test fun emptyIsUnknown() = assertTrue(VoiceParser.parse("   ", now) is VoiceIntent.Unknown)
}
