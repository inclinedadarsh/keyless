package com.infiniteants.keyless

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityEvent
import com.infiniteants.keyless.bubble.Bubble
import com.infiniteants.keyless.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveWordsScrollTest {
    class PlainService : AccessibilityService() {
        override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit
        override fun onInterrupt() = Unit
    }

    private object Nobody : Bubble.Listener {
        override fun onStart(held: Boolean) = true
        override fun onDone() = Unit
        override fun onCancel() = Unit
    }

    private class Lines(val lastVisible: Int, val last: Int)

    private fun show(words: String): Lines {
        val service = Robolectric.buildService(PlainService::class.java).create().get()
        Settings.init(service)
        val bubble = Bubble(service, Nobody)
        bubble.listening()
        bubble.setPreview(words)
        val root = overlays(service).last()
        val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        root.measure(any, any)
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        val card = texts(root).single { it.text.toString() == words }
        card.viewTreeObserver.dispatchOnPreDraw()
        val bottom = card.scrollY + card.height - card.paddingTop - card.paddingBottom
        return Lines(card.layout.getLineForVertical(bottom - 1), card.layout.lineCount - 1)
    }

    @Test fun theNewestLineIsInSightOnceTheCardIsFull() {
        val lines = show((1..80).joinToString(" ") { "word$it" })
        assertTrue("the text must not fit", lines.last >= 4)
        assertEquals(lines.last, lines.lastVisible)
    }

    @Test fun aShortTextIsShownWhole() {
        val lines = show("Hello")
        assertEquals(0, lines.last)
        assertEquals(0, lines.lastVisible)
    }
}
