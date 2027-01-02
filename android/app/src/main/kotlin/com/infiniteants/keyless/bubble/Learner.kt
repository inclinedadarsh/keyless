package com.infiniteants.keyless.bubble

import android.util.Log
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Corrections
import com.infiniteants.keyless.speech.Fix
import java.util.concurrent.Executors

class Learner(private val watch: (Boolean) -> Unit) {
    private class Edit(val said: String, val before: String, val at: IntRange, val now: String)

    private val io = Executors.newSingleThreadExecutor()
    private var said = ""
    private var typed: String? = null
    private var source: Any? = null
    private var field: String? = null
    private var before: String? = null
    private var at = IntRange.EMPTY

    var watching = false
        private set

    fun expect(said: String) {
        finish()
        this.said = said
        watching = true
        watch(true)
    }

    fun typed(text: String) {
        if (!watching) return
        typed = text.trim()
        field?.let { saw(source, it) }
    }

    fun saw(from: Any?, text: String) {
        if (!watching || text.length > LONGEST_FIELD) return
        val typed = typed
        val before = before
        if (typed == null) {
            source = from
            field = text
        } else if (before == null) {
            val start = text.lastIndexOf(typed)
            if (start < 0 || (source != null && from != source)) return
            source = from
            field = text
            this.before = text
            at = start until start + typed.length
        } else if (from == source) {
            if (Corrections.isSameText(before, text, at)) field = text else finish()
        }
    }

    fun finish() {
        if (!watching) return
        watching = false
        watch(false)
        val before = before
        val now = field
        val edit = if (before == null || now == null || now == before) null else Edit(said, before, at, now)
        typed = null
        source = null
        field = null
        this.before = null
        if (edit == null) return
        io.execute {
            try {
                learn(edit)
            } catch (e: Exception) {
                Log.w("Keyless", "could not learn from a correction", e)
            }
        }
    }

    fun close() {
        finish()
        io.shutdown()
    }

    private fun learn(e: Edit) {
        val changes = Corrections.between(e.before, e.now, e.at)
        if (changes.isEmpty()) return
        val texts = History.all().map { it["text"] as String }
        Settings.fixes = changes.fold(Settings.fixes) { fixes, c -> with(c, fixes, e.said, texts) }.take(MOST)
    }

    private fun with(c: Corrections.Change, fixes: List<Fix>, said: String, texts: List<String>): List<Fix> {
        val applied = fixes.filter { it.meant.equals(c.heard, ignoreCase = true) && Corrections.contains(said, it.heard) }
        val undone = applied.filter { it.heard.equals(c.meant, ignoreCase = true) }
        if (undone.isNotEmpty()) return fixes - undone.toSet()
        if (applied.isNotEmpty()) return applied.map { it.copy(meant = c.meant, times = it.times + 1) } + (fixes - applied.toSet())
        if (!Corrections.contains(said, c.heard)) return fixes
        val known = fixes.firstOrNull { it.heard.equals(c.heard, ignoreCase = true) }
        val times = 1 + (known?.takeIf { it.meant == c.meant }?.times ?: 0)
        return listOf(Fix(c.heard, c.meant, times, texts.count { Corrections.contains(it, c.heard) })) + (fixes - setOfNotNull(known))
    }

    private companion object {
        const val MOST = 2_000
        const val LONGEST_FIELD = 20_000
    }
}
