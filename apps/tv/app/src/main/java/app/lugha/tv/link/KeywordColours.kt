package app.lugha.tv.link

import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.text.withStyle

/**
 * The game's keyword colours on the Arabic: the phone sends the line also as "اركب ~o~الطيارة~s~" (the codes the
 * game itself uses), and the coloured words are drawn in that colour. Without codes the plain text is used.
 */
object KeywordColours {
    /** Game colour code → colour, tuned to read on dark plates and on the picture. */
    private val palette = mapOf(
        'o' to Color.rgb(0xFF, 0xA2, 0x4A), // orange: objective targets
        'b' to Color.rgb(0x5C, 0xB8, 0xFF), // blue: people and places to go
        'y' to Color.rgb(0xFF, 0xD5, 0x4A),
        'r' to Color.rgb(0xFF, 0x5C, 0x5C),
        'g' to Color.rgb(0x6F, 0xDC, 0x8C),
        'p' to Color.rgb(0xB1, 0x8C, 0xFF),
        'q' to Color.rgb(0xFF, 0x7A, 0xC8),
        'c' to Color.rgb(0xBD, 0xBD, 0xBD),
        'f' to Color.rgb(0x7F, 0xD3, 0xFF),
    )

    private val code = Regex("~([a-z])~")

    /** [marked] as runs of (text, colour or null); null when it has no codes or doesn't spell [plain]. */
    fun runs(plain: String, marked: String?): List<Pair<String, Int?>>? {
        if (marked.isNullOrEmpty() || !marked.contains('~')) return null
        val out = mutableListOf<Pair<String, Int?>>()
        var colour: Int? = null
        var at = 0
        for (m in code.findAll(marked)) {
            if (m.range.first > at) out += marked.substring(at, m.range.first) to colour
            at = m.range.last + 1
            val c = m.groupValues[1][0]
            colour = if (c == 's') null else palette[c]
        }
        if (at < marked.length) out += marked.substring(at) to colour
        // The phone joins pieces and adds counters the same way for both; anything else: trust the plain text.
        return out.takeIf { r -> r.joinToString("") { it.first } == plain }
    }

    /** [plain] with the words [marked] colours in their colour (for the overlay's TextViews). */
    fun spans(plain: String, marked: String?): CharSequence {
        val r = runs(plain, marked) ?: return plain
        val out = SpannableStringBuilder()
        for ((t, c) in r) {
            val start = out.length
            out.append(t)
            if (c != null) out.setSpan(ForegroundColorSpan(c), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }

    /** The same for Compose text (the app's own screen). */
    fun annotated(plain: String, marked: String?): androidx.compose.ui.text.AnnotatedString =
        androidx.compose.ui.text.buildAnnotatedString {
            val r = runs(plain, marked)
            if (r == null) append(plain)
            else for ((t, c) in r) {
                if (c == null) append(t)
                else withStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color(c))) { append(t) }
            }
        }
}
