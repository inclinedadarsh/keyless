package com.infiniteants.keyless

import com.infiniteants.keyless.bubble.Fields
import com.infiniteants.keyless.speech.Polish.clean
import com.infiniteants.keyless.speech.Polish.fit
import com.infiniteants.keyless.speech.Polish.join
import com.infiniteants.keyless.speech.Speech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolishTest {
    private fun c(s: String, lang: String = "en") = clean(s, lang, true)

    @Test fun fillers() {
        assertEquals("I think we should go.", c("Um, I think we should go."))
        assertEquals("I think, we should go.", c("I think, um, we should go."))
        assertEquals("I think we should go.", c("I uh think we should go."))
        assertEquals("We should go.", c("Uh we should go."))
        assertEquals("Let's go.", c("Let's go, um."))
        assertEquals("Yes. We can.", c("Yes. Um, we can."))
        assertEquals("", c("Um."))
        assertEquals("", c("Uh, um..."))
    }

    @Test fun wordsThatOnlyLookLikeFillers() {
        for (s in listOf("The umbrella is here.", "Her mum hums.", "I am err-prone.", "Uh-huh, sure.", "The museum."))
            assertEquals(s, c(s))
        assertEquals("Um dia bonito.", c("Um dia bonito.", "pt"))
        assertEquals("Um, no.", clean("Um, no.", "en", false))
    }

    @Test fun fillersGoOnlyFromTheEnglishPart() {
        val r = Speech.Result(listOf(Speech.Part("Um, hello.", "en"), Speech.Part("Wir gehen um acht.", "de")), 1f)
        assertEquals("Hello. Wir gehen um acht.", r.clean(true))
    }

    @Test fun textsInTwoLanguages() {
        assertEquals("Hello. Привет.", join(listOf("Hello." to "en", "Привет." to "ru")))
        assertEquals("早上好。你好", join(listOf("早上好。" to "zh-Hans", "你好" to "zh-Hans")))
        assertEquals("早上好。 Hello.", join(listOf("早上好。" to "zh-Hans", "Hello." to "en")))
        assertEquals("Hello.", join(listOf("" to "ru", "Hello." to "en")))
    }

    @Test fun marks() {
        assertEquals("The term \"bug\" is used", c("The term «bug» is used..."))
        assertEquals("«Привет»", c("«Привет»", "ru"))
    }

    @Test fun spacing() {
        assertEquals("Hello.", fit("Hello.", "en", null, null, true))
        assertEquals("Hello.", fit("Hello.", "en", "", "", true))
        assertEquals(" Next one.", fit("Next one.", "en", "Done.", "", true))
        assertEquals("Next one.", fit("Next one.", "en", "Done. ", "", true))
        assertEquals("Next one.", fit("Next one.", "en", "Done.\n", "", true))
        assertEquals("hello", fit("hello", "en", "(", ")", true))
        assertEquals("你好", fit("你好", "zh-Hans", "早", "上", true))
        assertEquals("Big ", fit("Big", "en", "", "dog", true))
    }

    @Test fun goingOnInsideASentence() {
        assertEquals(" and we left.", fit("And we left.", "en", "We ate", "", true))
        assertEquals(" Priya left.", fit("Priya left.", "en", "We ate,", "", true))
        assertEquals(" I left.", fit("I left.", "en", "We ate", "", true))
        assertEquals("The end.", fit("The end.", "en", "We ate.\n", "", true))
        assertEquals("the end.", fit("The end.", "en", "This is ", "", true))
    }

    @Test fun linesInASingleLineField() {
        assertEquals("One. Two.", fit("One.\n\nTwo.", "en", "", "", false))
        assertEquals("One.\n\nTwo.", fit("One.\n\nTwo.", "en", "", "", true))
    }

    @Test fun fields() {
        assertTrue(Fields.takesProse(0))
        assertTrue(Fields.takesProse(0x1))
        assertTrue(Fields.takesProse(0x1 or 0x4000 or 0x20000)) // a chat box
        assertTrue(Fields.takesProse(0x1 or 0x10)) // an address bar
        assertFalse(Fields.takesProse(0x81)) // password
        assertFalse(Fields.takesProse(0x91)) // visible password
        assertFalse(Fields.takesProse(0xe1)) // web password
        assertFalse(Fields.takesProse(0x2)) // number, PIN
        assertFalse(Fields.takesProse(0x3)) // phone
        assertTrue(Fields.multiline(0x20001))
        assertFalse(Fields.multiline(0x1))
    }
}
