package com.infiniteants.keyless.bubble

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import androidx.annotation.RequiresApi
import com.infiniteants.keyless.speech.Polish
import java.util.concurrent.Executors

/** Types text at the cursor of the focused field. Asking the other app can take a while, so it runs on its own thread. */
class Inserter(private val s: KeylessService) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    fun close() = io.shutdown()

    /** `done(null)`: the text is not in the field. Otherwise it is what was typed there. */
    fun insert(text: String, lang: String, editor: EditorInfo?, done: (String?) -> Unit) {
        io.execute {
            val typed = try {
                if (Build.VERSION.SDK_INT >= 33 && s.inputMethod?.currentInputConnection != null) type(text, lang, editor) else paste(text, lang)
            } catch (e: Exception) {
                Log.w("Keyless", "could not type", e)
                null
            }
            main.post { done(typed) }
        }
    }

    /** The way a keyboard does it (Android 13+). */
    @RequiresApi(33)
    private fun type(text: String, lang: String, editor: EditorInfo?): String? {
        val c = s.inputMethod?.currentInputConnection ?: return null
        val around = c.getSurroundingText(NEAR, 1, 0)
        val before = around?.run { this.text.subSequence(0, minOf(selectionStart, selectionEnd).coerceIn(0, this.text.length)) }
        val after = around?.run { this.text.subSequence(maxOf(selectionStart, selectionEnd).coerceIn(0, this.text.length), this.text.length) }
        val fitted = Polish.fit(text, lang, before, after, editor == null || editor.inputType == 0 || Fields.multiline(editor.inputType))
        c.commitText(fitted, 1, null)
        if (around == null) return fitted // the app doesn't say what is in its field; typing itself reports nothing
        val end = fitted.trimEnd().takeLast(12)
        repeat(8) {
            Thread.sleep(80)
            val now = c.getSurroundingText(NEAR, 0, 0)?.text ?: return fitted
            if (now.contains(end) || now.toString() != before.toString()) return fitted
        }
        return null
    }

    /** Android 11 and 12, or a field no keyboard is connected to. */
    private fun paste(text: String, lang: String): String? {
        val n = s.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
        if (!n.isEditable || n.isPassword) return null
        val old = if (n.isShowingHintText) "" else n.text?.toString().orEmpty()
        val a = n.textSelectionStart.let { if (it in 0..old.length) it else old.length }
        val b = n.textSelectionEnd.let { if (it in 0..old.length) it else old.length }
        val (from, to) = minOf(a, b) to maxOf(a, b)
        val fitted = Polish.fit(text, lang, old.substring(0, from), old.substring(to), n.isMultiLine)
        if (n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }) {
            val whole = old.substring(0, from) + fitted + old.substring(to)
            if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, whole) })) {
                n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, from + fitted.length)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, from + fitted.length)
                })
                return fitted
            }
        }
        copy(fitted)
        return if (n.performAction(AccessibilityNodeInfo.ACTION_PASTE)) fitted else null
    }

    fun copy(text: String) {
        val clip = ClipData.newPlainText("Dictation", text)
        // Not shown in Android's "copied" preview, which would cover the field.
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        s.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    private companion object {
        const val NEAR = 64
    }
}
