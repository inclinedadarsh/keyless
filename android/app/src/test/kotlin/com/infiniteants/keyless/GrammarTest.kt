package com.infiniteants.keyless

import org.junit.Assert.assertEquals
import org.junit.Test

class GrammarTest : DictationTest() {
    @Test fun theLiveWordsAndTheTypedTextGetTheSameFix() {
        FakeEngine.grammarFix = "en en" to "fixed"
        val t = take("en")
        t.say("en", 2)
        assertEquals("fixed", shown.last())
        assertEquals("fixed", t.end())
    }

    @Test fun otherLanguagesAreLeftAlone() {
        FakeEngine.grammarFix = words("ru", 1) to "fixed"
        val t = take("ru")
        t.say("ru", 1)
        assertEquals(words("ru", 1), t.end())
    }

    @Test fun aGrammarFailureDoesNotLoseTheDictation() {
        FakeEngine.grammarFails = true
        val t = take("en")
        t.say("en", 2)
        assertEquals(words("en", 2), shown.last())
        assertEquals(words("en", 2), t.end())
    }
}
