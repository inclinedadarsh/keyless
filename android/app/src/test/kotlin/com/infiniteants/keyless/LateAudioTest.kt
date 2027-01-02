package com.infiniteants.keyless

import com.infiniteants.keyless.speech.Speech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LateAudioTest : DictationTest() {
    private fun piece() = FloatArray(FakeEngine.RATE / 20) { FakeEngine.voice("en") }

    @Test fun whatIsStillWaitingWhenTheTakeEndsSkipsTheLiveWords() {
        val t = take("en")
        t.say("en", 1)
        FakeEngine.late.clear()
        FakeEngine.slowness = 200
        repeat(20) { Speech.feed(t, piece()) }
        assertEquals(words("en", 2), t.end())
        assertTrue("${FakeEngine.late}", FakeEngine.late.count { !it } <= 1)
        assertTrue(FakeEngine.late.last())
    }

    @Test fun audioInTimeGetsLiveWords() {
        val t = take("en")
        FakeEngine.late.clear()
        t.say("en", 1)
        assertFalse(FakeEngine.late.last())
        t.end()
    }
}
