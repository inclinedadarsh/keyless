package com.infiniteants.keyless

import com.infiniteants.keyless.speech.Speech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseTest : DictationTest() {
    @Test fun threeSecondsWithoutAWordIsAPause() {
        val t = take("en")
        t.say("en", 1)
        t.pause(2.9)
        assertEquals(0, pauses)
        t.pause(.1)
        assertTrue(pauses > 0)
    }

    @Test fun threeSecondsAreAPauseEvenWhenNothingWasSaid() {
        val t = take("en")
        t.pause(2.9)
        assertEquals(0, pauses)
        t.pause(.1)
        assertTrue(pauses > 0)
    }

    @Test fun aSlowPhoneDoesNotStopSomeoneWhoTalksAgain() {
        val t = take("en")
        whileThePhoneIsBusy {
            t.say("en", 1)
            t.pause(3)
            t.say("en", .5)
        }
        assertEquals(0, pauses)
        assertEquals("en en", t.end())
    }

    @Test fun aSoftVoiceIsHeardOutWhileItsWordsKeepComing() {
        val t = take("en")
        t.saySoftly("en", 6)
        assertEquals(0, pauses)
        t.pause(3)
        assertTrue(pauses > 0)
    }

    @Test fun aFinishedTakeReportsNoPause() {
        val t = take("en")
        whileThePhoneIsBusy {
            t.say("en", 1)
            t.pause(5)
            Speech.end(t) {}
        }
        assertEquals(0, pauses)
    }
}
