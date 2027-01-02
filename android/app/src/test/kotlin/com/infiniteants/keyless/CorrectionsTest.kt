package com.infiniteants.keyless

import android.app.Application
import com.infiniteants.keyless.speech.Corrections
import com.infiniteants.keyless.speech.Fix
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CorrectionsTest {
    private fun learned(before: String, now: String) = Corrections.between(before, now, before.indices).map { it.heard to it.meant }

    private fun assertLearned(before: String, now: String, vararg pairs: Pair<String, String>) = assertEquals("$before / $now", pairs.toList(), learned(before, now))

    @Test fun aRespelledWordIsLearnedInManyLanguages() {
        assertLearned("I deployed it on versel today.", "I deployed it on Vercel today.", "versel" to "Vercel")
        assertLearned("Ich habe es auf Versel gestellt.", "Ich habe es auf Vercel gestellt.", "Versel" to "Vercel")
        assertLearned("Мы используем супабись каждый день.", "Мы используем Supabase каждый день.", "супабись" to "Supabase")
        assertLearned("ഞാൻ അത് വെർസൽ ആപ്പിൽ ഇട്ടു", "ഞാൻ അത് Vercel ആപ്പിൽ ഇട്ടു", "വെർസൽ" to "Vercel")
        assertLearned("मैंने इसे वर्सेल पर डाला", "मैंने इसे Vercel पर डाला", "वर्सेल" to "Vercel")
        assertLearned("Я выложил это на версель вчера", "Я выложил это на Vercel вчера", "версель" to "Vercel")
        assertLearned("وضعته على فيرسل اليوم", "وضعته على Vercel اليوم", "فيرسل" to "Vercel")
        assertLearned("นี่คือเวอร์เซลครับ", "นี่คือVercelครับ", "เวอร์เซล" to "Vercel")
        assertLearned("הפרויקט נמצא על ורסל עכשיו", "הפרויקט נמצא על Vercel עכשיו", "ורסל" to "Vercel")
        assertLearned("நான் வெர்சல் பயன்படுத்துகிறேன்", "நான் Vercel பயன்படுத்துகிறேன்", "வெர்சல்" to "Vercel")
        assertLearned("ഞാൻ നെക്സ്ഡാഷ് ഓഫീസിലാണ്", "ഞാൻ Nexdash ഓഫീസിലാണ്", "നെക്സ്ഡാഷ്" to "Nexdash")
        assertLearned("나는 버셀 써요", "나는 Vercel 써요", "버셀" to "Vercel")
        assertLearned("我用维塞尔部署", "我用Vercel部署", "维塞尔" to "Vercel")
        assertLearned("ខ្ញុំប្រើ វើសែល ថ្ងៃនេះ", "ខ្ញុំប្រើ Vercel ថ្ងៃនេះ", "វើសែល" to "Vercel")
        assertLearned("これはバーセルです", "これはVercelです", "バーセル" to "Vercel")
        assertLearned("ഞാൻ ആൽവിൻ ആണ്", "ഞാൻ alwin ആണ്", "ആൽവിൻ" to "alwin")
        assertLearned("എന്റെ പേര് ആൽവിൻ പോൾ", "എന്റെ പേര് അൽവിൻ പോൾ", "ആൽവിൻ" to "അൽവിൻ")
    }

    @Test fun namesAsTheModelMisheardThemAreLearned() {
        val misheard = listOf(
            "Verssel" to "Vercel", "Vassel" to "Vercel", "Vessel" to "Vercel", "Super Base" to "Supabase", "Next Dash" to "Nexdash", "Nextash" to "Nexdash",
            "Cubanites" to "Kubernetes", "Cuban Eats" to "Kubernetes", "Postgust" to "Postgres", "postcurs" to "Postgres", "Elwin" to "Alwin",
        )
        for ((heard, meant) in misheard) {
            assertLearned("I moved it over to $heard this morning.", "I moved it over to $meant this morning.", heard to meant)
        }
    }

    @Test fun aNameSplitInTwoIsLearnedAsOne() {
        assertLearned("Open ver sell now.", "Open Vercel now.", "ver sell" to "Vercel")
        assertLearned("I like next js a lot", "I like Next.js a lot", "next js" to "Next.js")
    }

    @Test fun oneCorrectedCharacterKeepsItsNeighbours() {
        assertLearned("我叫王小明先生", "我叫王晓明先生", "王小明" to "王晓明")
    }

    @Test fun aWordOnItsOwnIsLearned() = assertLearned("versel", "Vercel", "versel" to "Vercel")

    @Test fun aChangedMindIsNotLearned() {
        assertLearned("See you on Monday then.", "See you on Tuesday then.")
        assertLearned("That was a good idea.", "That was a great idea.")
        assertLearned("I saw a cat there", "I saw an elephant there")
        assertLearned("ഞാൻ ഇന്ന് വരാം", "ഞാൻ നാളെ വരാം")
        assertLearned("ഞാൻ ഇന്ന് വരാം", "ഞാൻ today വരാം")
        assertLearned("ഞാൻ നാളെ വരാം", "ഞാൻ tomorrow വരാം")
        assertLearned("मैं घर जा रहा हूँ", "मैं home जा रहा हूँ")
        assertLearned("Я иду домой сейчас", "Я иду home сейчас")
        assertLearned("He is at home", "He is it home")
        assertLearned("这是他", "这是她")
        assertLearned("Meet at 5 pm", "Meet at 6 pm")
    }

    @Test fun addedAndRemovedWordsAreNotLearned() {
        assertLearned("I like it", "I like it very much")
        assertLearned("I really like it", "I like it")
        assertLearned("the end", "The end")
        assertLearned("yes, no", "yes no!")
    }

    @Test fun aWordAddedBetweenOthersIsNotLearned() {
        assertLearned("I like it", "I r like it")
        assertLearned("the dog bowl", "the dog's bowl")
        assertLearned("I can do it", "I can't do it")
        assertLearned("ഞാൻ വരാം", "ഞാൻ നാളെ വരാം")
        assertLearned("मैं आऊंगा", "मैं कल आऊंगा")
        assertLearned("我去学校", "我今天去学校")
    }

    @Test fun wordsAddedNextToACorrectionAreLeftOut() {
        assertLearned("versel is down", "So Vercel is down", "versel" to "Vercel")
        assertLearned("on versel now", "on the Vercel now", "versel" to "Vercel")
        assertLearned("use super base daily", "use the Supabase daily", "super base" to "Supabase")
        assertLearned("Put it on versel", "Put it on Vercel today", "versel" to "Vercel")
        assertLearned("Put it on versel.", "Put it on Vercel. Thanks", "versel" to "Vercel")
    }

    @Test fun anotherCharacterWithAnotherSoundIsNotLearned() {
        assertLearned("我今天去学校", "我明天去学校")
        assertLearned("私は行きたい", "私が行きたい")
        assertLearned("这是他的书", "这是我的书")
    }

    @Test fun anotherTextIsRecognised() {
        fun same(now: String) = "I deployed it on versel today.".let { Corrections.isSameText(it, now, it.indices) }
        assertEquals(false, same("Are you coming home for dinner?"))
        assertEquals(false, same(""))
        assertEquals(true, same("I deployed it on ver today."))
    }

    @Test fun onlyWhatWasDictatedCounts() {
        val before = "my freind uses versel daily"
        val now = "my friend uses Vercel daily"
        assertEquals(listOf("versel"), Corrections.between(before, now, 10 until before.length).map { it.heard })
    }

    @Test fun learnedWordsAreWrittenTheRightWay() {
        val fixes = listOf(Fix("versel", "Vercel"), Fix("ver sell", "Vercel"), Fix("വെർസൽ", "Vercel"), Fix("バーセル", "Vercel"), Fix("nextdash", "nexdash"))
        assertEquals("Vercel's app, on Vercel.", Corrections.apply("Versel's app, on ver sell.", fixes))
        assertEquals("Universel and versels stay.", Corrections.apply("Universel and versels stay.", fixes))
        assertEquals("ഇത് Vercel ആണ്", Corrections.apply("ഇത് വെർസൽ ആണ്", fixes))
        assertEquals("ഇത് വെർസൽി ആണ്", Corrections.apply("ഇത് വെർസൽി ആണ്", fixes))
        assertEquals("これはVercelです", Corrections.apply("これはバーセルです", fixes))
        assertEquals("Nexdash is nexdash", Corrections.apply("Nextdash is nextdash", fixes))
        assertEquals("iPhone or Nexdash", Corrections.apply("Eyephone or nextdash", listOf(Fix("eyephone", "iPhone"), Fix("nextdash", "Nexdash"))))
        assertEquals(listOf("super base"), Corrections.active(listOf(Fix("versel", "Vercel"), Fix("super base", "Supabase"), Fix("in to", "into"), Fix("every day", "everyday"), Fix("their", "there"), Fix("they're", "there"), Fix("you are", "your"))).map { it.heard })
        assertEquals("", Corrections.apply("", fixes))
    }
}
