package com.infiniteants.keyless

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissingPackTest : DictationTest() {
    @Test fun aTakeGoesOnWhenTheOtherLanguageDoesNotLoad() {
        FakeEngine.missingPack = "ru"
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        t.say("ru", 5)
        t.pause(.5)
        t.say("en", 2)
        assertEquals("en en en ? ? ? ? ? en en", t.end())
    }

    @Test fun aLanguageThatDoesNotLoadIsTriedOnce() {
        FakeEngine.missingPack = "ru"
        val t = take("en", "ru")
        t.say("ru", 3)
        t.pause(.5)
        t.say("ru", 6)
        assertEquals(1, FakeEngine.started.count { it == "ru" })
    }

    @Test fun aTakeStartsInAnotherLanguageWhenTheLastOneDoesNotLoad() {
        lastDictationWasIn("ru")
        FakeEngine.missingPack = "ru"
        val t = take("en", "ru")
        t.say("en", 2)
        assertEquals("en en", t.end())
    }

    @Test fun aTakeFailsWhenItsOnlyLanguageDoesNotLoad() {
        FakeEngine.missingPack = "en"
        val t = take("en")
        t.say("en", 2)
        assertNull(t.end())
    }

    @Test fun aTakeGoesOnInTheOtherLanguageWhenTheFirstDoesNotLoadAgain() {
        FakeEngine.englishInOthers = "something"
        FakeEngine.misheardAs += List(99) { "ru" }
        val t = take("en", "ru")
        t.say("en", .5)
        FakeEngine.missingPack = "en"
        t.say("en", 2)
        assertEquals("something something something", t.end())
    }

    @Test fun theTextSoFarIsKeptWhenNoLanguageLoadsAnymore() {
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        FakeEngine.allPacksMissing = true
        t.say("ru", 3)
        assertEquals("en en en", t.end())
    }

    @Test fun aTakeGoesOnWithoutTheDetector() {
        lastDictationWasIn("uk")
        FakeEngine.detectorFails = true
        val t = take("en", "ru")
        t.say("en", 9)
        assertEquals(words("en", 9), shown.last())
        assertEquals(words("en", 9), t.end())
    }
}
