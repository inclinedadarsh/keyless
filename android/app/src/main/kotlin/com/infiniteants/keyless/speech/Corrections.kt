package com.infiniteants.keyless.speech

import android.icu.text.Transliterator
import java.lang.Character.UnicodeScript

data class Fix(val heard: String, val meant: String, val times: Int = 1, val seen: Int = 0) {
    internal val isLikely get() = times * 2 > seen
}

object Corrections {
    class Change(val heard: String, val meant: String)

    private class Word(val text: String, val from: Int, val to: Int)

    private class Gap(val from: Int, val to: Int, val newFrom: Int, val newTo: Int)

    private val UNSPACED = setOf(
        UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA,
        UnicodeScript.THAI, UnicodeScript.LAO, UnicodeScript.KHMER, UnicodeScript.MYANMAR,
    )
    private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)
    private const val JOINERS = "-._&@"
    private const val ENDS = ".?!…\n।؟。？！"
    private const val MOST_WORDS = 400
    private const val LONGEST_CHANGE = 12
    private const val SHORTEST = 3
    private const val LONG_NAME = 6
    private const val NEARLY_SAME = .25
    private const val SURE_AFTER = 2
    private const val MOST_WORDS_IN_A_NAME = 3
    private const val ALIKE = .5
    private const val SOUNDS_ALIKE = .34
    private val SOUNDS = listOf("bfpvw", "cgjkqsxz", "dt", "lr", "mn")
    private val MALAYALAM_ENDINGS = mapOf('ൺ' to "ണ്", 'ൻ' to "ന്", 'ർ' to "ര്", 'ൽ' to "ല്", 'ൾ' to "ള്", 'ൿ' to "ക്")

    private val latin by lazy { Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower") }

    fun active(fixes: List<Fix>): List<Fix> {
        val timesMeant = fixes.groupingBy { it.meant }.fold(0) { n, f -> n + f.times }
        return fixes.filter { f ->
            val times = if (isName(f.meant)) timesMeant.getValue(f.meant) else f.times
            f.isLikely && (times >= SURE_AFTER || isName(f.meant) && isInPieces(f))
        }
    }

    private fun isName(word: String) = word.any { it.isUpperCase() }

    private fun isInPieces(f: Fix): Boolean {
        val (a, b) = listOf(f.heard, f.meant).map { w -> w.lowercase().filter { isWord(it) } }
        return words(f.heard).size > words(f.meant).size && words(f.meant).size == 1 && b.length >= LONG_NAME && distance(a, b) <= NEARLY_SAME * maxOf(a.length, b.length)
    }

    fun apply(text: String, active: List<Fix>): String {
        if (active.isEmpty()) return text
        val longestFirst = active.sortedByDescending { it.heard.length }.groupBy { it.heard[0].lowercaseChar() }
        val out = StringBuilder()
        var at = 0
        while (at < text.length) {
            val fix = longestFirst[text[at].lowercaseChar()]?.firstOrNull { isAt(text, at, it.heard) }
            if (fix == null) {
                out.append(text[at++])
                continue
            }
            val opens = text[at].isUpperCase() && startsSentence(text, at) && fix.meant.none { it.isUpperCase() }
            out.append(if (opens) fix.meant.replaceFirstChar { it.uppercaseChar() } else fix.meant)
            at += fix.heard.length
        }
        return out.toString()
    }

    fun contains(text: String, word: String) = text.indices.any { isAt(text, it, word) }

    fun isSameText(before: String, now: String, typed: IntRange): Boolean {
        val old = words(before)
        if (now.isBlank()) return false
        val gaps = gaps(old, words(now)) ?: return false
        val ours = old.indices.filter { old[it].from in typed }
        val lost = gaps.sumOf { g -> ours.count { it in g.from until g.to } }
        return ours.size <= 2 || lost * 3 <= ours.size * 2
    }

    fun between(before: String, now: String, typed: IntRange): List<Change> {
        val texts = Texts(before, now, words(before), words(now))
        val gaps = gaps(texts.old, texts.new).orEmpty()
        return gaps.filter { it.from < it.to && it.newFrom < it.newTo && texts.old[it.from].from in typed && texts.old[it.to - 1].from in typed }.flatMap { changes(texts, it) }
    }

    private class Texts(val before: String, val now: String, val old: List<Word>, val new: List<Word>) {
        fun heard(g: Gap) = before.substring(old[g.from].from, old[g.to - 1].to)

        fun meant(g: Gap) = now.substring(new[g.newFrom].from, new[g.newTo - 1].to)
    }

    private fun changes(t: Texts, g: Gap): List<Change> {
        if (g.to - g.from > LONGEST_CHANGE || g.newTo - g.newFrom > LONGEST_CHANGE) return emptyList()
        if ((g.from until g.to).any { isUnspaced(t.old[it].text[0]) }) return listOfNotNull(unspacedChange(t, g))
        val spans = (g.from until g.to).flatMap { a -> (a + 1..minOf(g.to, a + MOST_WORDS_IN_A_NAME)).map { a to it } }
        val newSpans = (g.newFrom until g.newTo).flatMap { a -> (a + 1..minOf(g.newTo, a + MOST_WORDS_IN_A_NAME)).map { a to it } }
        val (best, difference) = spans.flatMap { (a, b) -> newSpans.map { (c, d) -> Gap(a, b, c, d) } }
            .map { it to difference(t.heard(it), t.meant(it)) }.minBy { it.second }
        if (difference > 1) return emptyList()
        val left = Gap(g.from, best.from, g.newFrom, best.newFrom)
        val right = Gap(best.to, g.to, best.newTo, g.newTo)
        return listOf(left, right).filter { it.from < it.to && it.newFrom < it.newTo }.flatMap { changes(t, it) } + listOfNotNull(change(t, best))
    }

    private fun unspacedChange(t: Texts, g: Gap): Change? {
        if (g.to - g.from > 1) return if (difference(t.heard(g), t.meant(g)) <= 1) change(t, g) else null
        val inside = touches(t.old, g.from - 1) && touches(t.new, g.newFrom - 1) && touches(t.old, g.to - 1) && touches(t.new, g.newTo - 1)
        if (!inside || inLatin(t.heard(g)) != inLatin(t.meant(g))) return null
        return change(t, Gap(g.from - 1, g.to + 1, g.newFrom - 1, g.newTo + 1))
    }

    private fun change(t: Texts, g: Gap): Change? {
        val heard = t.heard(g)
        val meant = t.meant(g)
        val opens = startsSentence(t.now, t.new[g.newFrom].from) || startsSentence(t.before, t.old[g.from].from)
        val onlyCapital = heard.equals(meant, ignoreCase = true) && heard.drop(1) == meant.drop(1)
        return if (opens && onlyCapital) null else Change(heard, meant)
    }

    private fun difference(heard: String, meant: String): Double {
        val (a, b) = listOf(heard, meant).map { inLatin(it) }
        if (heard.none { it.isLetter() } || meant.none { it.isLetter() } || a.length < SHORTEST || b.length < 2) return Double.MAX_VALUE
        if (script(heard) == script(meant)) return distance(a, b) / (ALIKE * maxOf(a.length, b.length))
        if ((a + b).any { script(it) !in setOf(UnicodeScript.LATIN, UnicodeScript.COMMON) }) return if (meant[0].isUpperCase()) 1.0 else Double.MAX_VALUE
        val (c, d) = listOf(a, b).map { sounds(it) }
        return if (c.isEmpty() || d.isEmpty()) Double.MAX_VALUE else distance(c, d) / (SOUNDS_ALIKE * maxOf(c.length, d.length))
    }

    private fun inLatin(word: String): String {
        val spelled = word.map { MALAYALAM_ENDINGS[it] ?: it.toString() }.joinToString("")
        return latin.transliterate(spelled).filter { it.isLetterOrDigit() }
    }

    private fun sounds(latin: String) = latin.mapNotNull { c -> SOUNDS.firstOrNull { c in it }?.first() }.joinToString("")

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            row = next
        }
        return row.last()
    }

    private fun gaps(old: List<Word>, new: List<Word>): List<Gap>? {
        val shorter = minOf(old.size, new.size)
        val head = (0 until shorter).firstOrNull { old[it].text != new[it].text } ?: shorter
        val tail = (0 until shorter - head).firstOrNull { old[old.lastIndex - it].text != new[new.lastIndex - it].text } ?: (shorter - head)
        val a = old.subList(head, old.size - tail)
        val b = new.subList(head, new.size - tail)
        if (a.size > MOST_WORDS || b.size > MOST_WORDS) return null
        val common = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            common[i][j] = if (a[i].text == b[j].text) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
        }
        val out = ArrayList<Gap>()
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            val (from, newFrom) = i to j
            while ((i < a.size || j < b.size) && !(i < a.size && j < b.size && a[i].text == b[j].text)) {
                if (j == b.size || (i < a.size && common[i + 1][j] >= common[i][j + 1])) i++ else j++
            }
            if (i > from || j > newFrom) out += Gap(head + from, head + i, head + newFrom, head + j)
            while (i < a.size && j < b.size && a[i].text == b[j].text) {
                i++
                j++
            }
        }
        return out
    }

    private fun words(text: String): List<Word> {
        val out = ArrayList<Word>()
        var from = -1
        fun close(to: Int) {
            if (from >= 0) out += Word(text.substring(from, to), from, to)
            from = -1
        }
        for ((i, c) in text.withIndex()) {
            val alone = isUnspaced(c) && c.category !in MARKS
            if (alone || (from >= 0 && !isMark(c) && isUnspaced(text[from]))) close(i)
            val joins = c in JOINERS && from >= 0 && i + 1 < text.length && isWord(text[i + 1])
            if (isWord(c) || joins) {
                if (from < 0) from = i
            } else {
                close(i)
            }
        }
        close(text.length)
        return out
    }

    private fun touches(words: List<Word>, left: Int) =
        left >= 0 && left + 1 < words.size && words[left].to == words[left + 1].from && isUnspaced(words[left].text[0]) && isUnspaced(words[left + 1].text[0])

    private fun isAt(text: String, at: Int, word: String): Boolean {
        if (!text.regionMatches(at, word, 0, word.length, ignoreCase = true)) return false
        val end = at + word.length
        return !(at > 0 && joined(text[at - 1], text[at])) && !(end < text.length && joined(text[end - 1], text[end]))
    }

    private fun joined(a: Char, b: Char) = isMark(b) || (isWord(a) && isWord(b) && !isUnspaced(a) && !isUnspaced(b))

    private fun startsSentence(text: String, at: Int): Boolean {
        val last = text.substring(0, at).trimEnd(' ', '"', '(', '“', '«').lastOrNull() ?: return true
        return last in ENDS
    }

    private fun isWord(c: Char) = c.isLetterOrDigit() || isMark(c)

    private fun isMark(c: Char) = c.category in MARKS || c == '\u200c' || c == '\u200d'

    private fun isUnspaced(c: Char) = script(c) in UNSPACED

    private fun script(word: String) = script(word.first { it.isLetter() })

    private fun script(c: Char) = UnicodeScript.of(c.code)
}
