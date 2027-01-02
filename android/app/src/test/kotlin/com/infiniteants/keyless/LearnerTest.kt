package com.infiniteants.keyless

import android.app.Application
import com.infiniteants.keyless.bubble.Learner
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Corrections
import com.infiniteants.keyless.speech.Fix
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LearnerTest {
    private var watching = false
    private val learner = Learner { watching = it }

    @Before fun start() {
        val app = RuntimeEnvironment.getApplication()
        Settings.init(app)
        History.init(app)
        History.clear()
    }

    @After fun stop() = learner.close()

    private fun dictate(text: String, vararg field: String): String {
        val written = Corrections.apply(text, Corrections.active(Settings.fixes))
        History.add(written, "", "en", 1f)
        learner.expect(text)
        learner.saw("chat", written)
        learner.typed(written)
        field.forEach { learner.saw("chat", it) }
        return written
    }

    private fun leave() {
        learner.finish()
        ReflectionHelpers.getField<ExecutorService>(learner, "io").submit {}.get(9, TimeUnit.SECONDS)
    }

    private fun correct(text: String, now: String) {
        dictate(text, now)
        leave()
    }

    private fun correctTwice(text: String, now: String) = repeat(2) { correct(text, now) }

    @Test fun aNameWrittenInPiecesIsRightTheNextTime() {
        dictate("I work at next dash now.", "I work at next das now.", "I work at nexdas now.", "I work at Nexdash now.")
        leave()
        assertEquals("Is Nexdash open?", dictate("Is next dash open?"))
    }

    @Test fun aWordIsReplacedOnceItWasCorrectedTwice() {
        correct("Put it on versel now.", "Put it on Vercel now.")
        assertEquals("versel", dictate("versel"))
        correct("Is versel down?", "Is Vercel down?")
        assertEquals("Vercel", dictate("versel"))
    }

    @Test fun twoMishearingsOfOneNameCountTogether() {
        correct("Put it on Verssel now.", "Put it on Vercel now.")
        correct("Put it on Vassel now.", "Put it on Vercel now.")
        assertEquals("Vercel and Vercel", dictate("Verssel and Vassel"))
    }

    @Test fun aChangedMindIsNotAppliedToTheNextDictation() {
        correct("See you on Monday then.", "See you on Sunday then.")
        assertEquals("Monday is fine", dictate("Monday is fine"))
    }

    @Test fun aCorrectionCountsWhenTheMessageIsSent() {
        repeat(2) {
            dictate("Put it on versel now.", "Put it on Vercel now.", "", "Thanks!")
            leave()
        }
        assertEquals("Vercel", dictate("versel"))
    }

    @Test fun aWordDictatedAloneIsLearned() {
        repeat(2) {
            dictate("versel", "v", "V", "Vercel", "")
            leave()
        }
        assertEquals("Vercel", dictate("versel"))
    }

    @Test fun nothingIsReadOnceTheMessageIsSent() {
        for (sent in listOf("Thanks", "See you on Monday then.")) {
            dictate(sent, "")
            assertEquals(false, watching)
        }
        dictate("See you on Monday then.", "What about your mother?")
        assertEquals(false, watching)
    }

    @Test fun anotherFieldIsNotRead() {
        dictate("Put it on versel now.")
        learner.saw("another field", "Put it on Vercel now.")
        leave()
        assertEquals(emptyList<Fix>(), Settings.fixes)
    }

    @Test fun aWordThatIsUsuallyRightIsNotReplaced() {
        repeat(5) { correct("Ich weiß das nicht", "Ich weiß das nicht") }
        correctTwice("Ich glaube, das er kommt", "Ich glaube, dass er kommt")
        assertEquals("Ich mag das", dictate("Ich mag das"))
    }

    @Test fun aWordThatKeepsBeingCorrectedIsReplaced() {
        repeat(2) { correct("ഇത് നെക്സ്ദാശ് ആണ്", "ഇത് നെക്സ്ദാശ് ആണ്") }
        repeat(3) { correct("ഇത് നെക്സ്ദാശ് ആണ്", "ഇത് നെക്സ്ഡാഷ് ആണ്") }
        assertEquals("നെക്സ്ഡാഷ്", dictate("നെക്സ്ദാശ്"))
    }

    @Test fun undoingAReplacementForgetsOnlyThatOne() {
        correctTwice("Put it on versel now.", "Put it on Vercel now.")
        correctTwice("Put it on vassal now.", "Put it on Vercel now.")
        correct("Put it on vassal now.", "Put it on vassal now.")
        assertEquals("vassal", dictate("vassal"))
        assertEquals("Vercel", dictate("versel"))
    }

    @Test fun undoingAReplacementAtTheStartOfASentenceForgetsIt() {
        correctTwice("Put it their now.", "Put it there now.")
        assertEquals("There is a problem", dictate("Their is a problem", "Their is a problem"))
        leave()
        assertEquals(emptyList<Fix>(), Settings.fixes)
    }

    @Test fun aFieldThatHappensToHoldTheSameTextIsNotRead() {
        learner.expect("Put it on versel now.")
        learner.saw("chat", "•••")
        learner.typed("Put it on versel now.")
        learner.saw("another field", "Put it on versel now.")
        learner.saw("another field", "Put it on Vercel now.")
        leave()
        assertEquals(emptyList<Fix>(), Settings.fixes)
    }

    @Test fun correctingAReplacementChangesIt() {
        correctTwice("Put it on versel now.", "Put it on Versell now.")
        correctTwice("Put it on verzell now.", "Put it on Versell now.")
        correct("Put it on versel now.", "Put it on Vercel now.")
        assertEquals("Vercel", dictate("versel"))
        assertEquals("Versell", Settings.fixes.single { it.heard == "verzell" }.meant)
    }

    @Test fun learnedWordsStayOutOfTheAppsScreens() {
        correctTwice("Put it on versel now.", "Put it on Vercel now.")
        assertEquals(1, Settings.fixes.size)
        assertEquals(emptyList<String>(), Settings.all()["words"])
        assertEquals(false, Settings.all().toString().contains("versel", ignoreCase = true))
    }

    @Test fun hundredsOfLearnedWordsAreKept() {
        Settings.fixes = List(1_500) { Fix("heard$it", "Meant$it", times = 2) }
        correctTwice("Put it on versel now.", "Put it on Vercel now.")
        assertEquals("Vercel and Meant1499", dictate("versel and heard1499"))
    }

    @Test fun anAppThatDoesNotTellItsTextIsLeftAlone() {
        learner.expect("Put it on versel now.")
        learner.typed("Put it on versel now.")
        leave()
        assertEquals(emptyList<Fix>(), Settings.fixes)
    }
}
