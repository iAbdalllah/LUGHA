package app.lugha.tv.ui

import app.lugha.tv.link.SubItem

/** A bubble's rectangle on the TV, in pixels. */
data class Rect(val left: Int, val top: Int, val width: Int, val height: Int) {
    val right get() = left + width
    val bottom get() = top + height
    fun overlaps(o: Rect, gap: Int) = left < o.right + gap && o.left < right + gap && top < o.bottom + gap && o.top < bottom + gap
    fun movedTo(top: Int) = copy(top = top)
}

/**
 * Places the bubbles so none covers another. Current lines go first, each over its English, top to bottom; a bubble
 * that would land on one already placed moves just below it (an older line, just above), and the other way when that
 * runs off the screen.
 *
 * @param wanted each bubble centred where its English is
 * @param old true for a line kept up for reading after its English left the screen
 */
fun arrange(wanted: List<Rect>, old: List<Boolean>, screenW: Int, screenH: Int, gap: Int, fixed: Int = 0): List<Rect> {
    val clamp = { r: Rect ->
        r.copy(left = r.left.coerceIn(0, (screenW - r.width).coerceAtLeast(0)), top = r.top.coerceIn(0, (screenH - r.height).coerceAtLeast(0)))
    }
    // The first [fixed] rects (the subtitle block) stay where they are; the rest make way for them.
    val order = (0 until fixed).toList() + (fixed until wanted.size).sortedWith(compareBy({ old[it] }, { wanted[it].top }))
    val placed = mutableListOf<Rect>()
    val out = arrayOfNulls<Rect>(wanted.size)
    for (k in order) {
        val start = clamp(wanted[k])
        fun slide(down: Boolean): Rect? {
            var r = start
            repeat(placed.size + 1) {
                val hit = placed.filter { it.overlaps(r, gap) }.let { hits ->
                    if (down) hits.maxByOrNull { it.bottom } else hits.minByOrNull { it.top }
                } ?: return r
                r = r.movedTo(if (down) hit.bottom + gap else hit.top - gap - r.height)
                if (r.top < 0 || r.bottom > screenH) return null
            }
            return null
        }
        val r = if (k < fixed) start else slide(down = !old[k]) ?: slide(down = old[k]) ?: start
        out[k] = r
        placed += r
    }
    return out.map { it!! }
}

/**
 * Game style: the kind a piece is drawn as. Centred text in the game's subtitle band (80–93.5% of the height) is spoken,
 * even when the reader missed the speaker's name (a short line then looked like an objective) or the picture behind it
 * was plain enough to pass for a hint box. Mission hints sit lower (from 94%); button prompts keep their kind.
 */
fun gameKind(i: SubItem): String {
    val kind = i.kind ?: if (i.speaker != null) "subtitle" else "plain"
    val cx = i.x + i.w / 2f
    val cy = i.y + i.h / 2f
    return when {
        kind == "prompt" || kind == "message" -> kind
        i.inSubtitleBand() -> "subtitle"
        // "Tip: …" in the hint card at the top left: "Tip" was read as a speaker.
        kind == "subtitle" && i.area?.instructions == true && cy < 0.7f -> "box"
        // The same card in a frame where its plate didn't look plain.
        kind == "plain" && i.area?.instructions == true && i.x < 0.06f && cy in 0.2f..0.5f -> "box"
        // The caller's name on the phone card at the right, taken for a subtitle in some frames.
        kind == "subtitle" && i.speaker == null && cx > 0.6f -> "box"
        // "Sit on the couch": a mission hint under the subtitles, with or without a plain picture behind it.
        (kind == "box" || kind == "plain") && cy > 0.935f && kotlin.math.abs(cx - 0.5f) < 0.1f -> "objective"
        else -> kind
    }
}

/**
 * Game style: text caught in the picture that is not worth drawing (recorded in real play): with no Arabic in it (a
 * number plate, a button's letter), on the small map (its "N" for north, over and over), or a speck the size of one
 * letter near the subtitles.
 */
fun isScrap(i: SubItem): Boolean {
    if (i.text.none { it in '\u0621'..'\u064A' }) return true
    if (i.speaker != null || i.kind == "prompt" || i.kind == "message" || i.y + i.h / 2f < 0.74f) return false
    return i.x + i.w < 0.2f || (i.w < 0.028f && i.x < 0.78f)
}

/** Over the middle of the screen, with its last row where the game draws subtitles. */
fun SubItem.inSubtitleBand(): Boolean {
    val lastRow = y + h - h / lines.coerceAtLeast(1) / 2f
    return x < 0.5f && x + w > 0.5f && kotlin.math.abs(x + w / 2f - 0.5f) < 0.2f && lastRow in 0.8f..0.935f
}

/** The bottom edge (fraction of the screen) of the Arabic for a subtitle: one steady place just above the game's two
 *  subtitle rows, whether the English has one row or two; higher only for a taller English. A scrap read above the
 *  subtitle (a sign, a logo) stretches its box and counts as a row, so a third row only counts for a long line. */
fun subtitleBottom(i: SubItem): Float {
    if (!i.inSubtitleBand()) return i.y - 0.006f
    val rows = i.lines.coerceIn(1, if (i.text.length >= 85 && i.h >= 0.095f) 3 else 2)
    return minOf(0.845f, i.y + i.h - minOf(i.h, 0.027f + (rows - 1) * 0.036f) - 0.006f)
}

/**
 * Game style: the same line keeps the same look while it is on screen, though the reader sees it a little differently
 * in every frame (recorded in real play):
 * - a speaker's name once read stays, so the line doesn't shift sideways when a frame misses it;
 * - the tightest English box stays while the subtitle's last row does, so the line doesn't bounce;
 * - two translations taking turns for the same English ("A", "B", "A") settle on one.
 */
class GameSteady {
    private class Known(val item: SubItem, val at: Long)
    private class Spot(var item: SubItem, var at: Long) { val texts = linkedMapOf(item.text to item); var pinned: SubItem? = null }

    private val known = HashMap<String, Known>()
    private val spots = mutableListOf<Spot>()

    /** Texts that lost to the other reading of the same English: not to be kept on screen as an earlier line. */
    val dropped = mutableSetOf<String>()

    fun update(items: List<SubItem>, now: Long): List<SubItem> {
        dropped.clear()
        known.values.removeAll { now - it.at > 6000 }
        spots.removeAll { now - it.at > 3000 }
        return items.filterNot(::isScrap).map { settle(it.copy(kind = gameKind(it)), now) }.map { steady(it, now) }.distinctBy { it.kind to it.text }
    }

    fun clear() { known.clear(); spots.clear(); dropped.clear() }

    private fun near(a: Float, b: Float, by: Float) = kotlin.math.abs(a - b) < by

    private fun settle(i: SubItem, now: Long): SubItem {
        if (i.kind == "prompt" || i.kind == "message") return i
        val s = spots.firstOrNull { near(it.item.x, i.x, 0.012f) && near(it.item.w, i.w, 0.012f) && near(it.item.y + it.item.h, i.y + i.h, 0.02f) }
        if (s == null) { spots += Spot(i, now); return i }
        s.at = now
        val before = s.item
        s.item = i
        val pinned = s.pinned
        if (i.text !in s.texts && pinned != null) { // a new line of the same width
            s.pinned = null
            s.texts.clear()
        }
        val back = i.text in s.texts && i.text != before.text
        s.texts[i.text] = if (i.speaker == null) s.texts[i.text] ?: i else i
        if (back && s.pinned == null) {
            val all = s.texts.values
            s.pinned = all.firstOrNull { it.speaker != null } ?: all.firstOrNull { a -> a.text != i.text && a.text.contains(i.text) } ?: i
        }
        val p = s.pinned ?: return i
        dropped += s.texts.keys - p.text
        return if (p.text == i.text) i else p.copy(x = i.x, y = i.y, w = i.w, h = i.h, lines = i.lines)
    }

    private fun steady(i: SubItem, now: Long): SubItem {
        if (i.kind != "subtitle") return i
        val k = known[i.text]?.item
        var out = i
        if (k != null) {
            if (k.speaker != null && (i.speaker == null || i.speaker == k.speaker)) out = out.copy(speaker = k.speaker, nameColor = k.nameColor ?: i.nameColor)
            if (k.h <= i.h && near(k.y + k.h, i.y + i.h, 0.015f)) out = out.copy(x = k.x, y = k.y, w = k.w, h = k.h, lines = k.lines)
        }
        known[i.text] = Known(out, now)
        return out
    }
}

/**
 * Places lines that share a spot, each clear of the others: the first of [wanted] stays, the next ones move up until
 * they touch none of those placed before (nothing moves down, where the English is).
 */
fun stackUp(wanted: List<Rect>, gap: Int): List<Rect> {
    val placed = mutableListOf<Rect>()
    for (w in wanted) {
        var r = w
        while (true) {
            val hit = placed.filter { it.overlaps(r, gap - 1) }.minByOrNull { it.top } ?: break
            r = r.movedTo(hit.top - gap - r.height)
        }
        placed += r
    }
    return placed
}

/** How long a line stays up at least, so it can be read: longer text, longer time. */
fun readMillis(text: String): Long = (900L + 55L * text.length).coerceIn(1500L, 5000L)

/**
 * Keeps a dialogue line on screen until it could be read, even when the game already replaced it, without filling the
 * screen: at most [maxOld] earlier lines stay, dimmed, next to the current ones. HUD words (short, no speaker) are not
 * kept: they come and go with the game.
 */
class ReadingHold(private val maxOld: Int = 1) {
    private class Entry(var item: SubItem, val since: Long, var goneAt: Long?)

    private val entries = LinkedHashMap<String, Entry>()

    // In game style signs, hints and prompts go with their English: kept, they covered the next one.
    private fun SubItem.isDialogue() = (kind == null || kind == "subtitle") && (speaker != null || text.length >= 14)

    fun update(items: List<SubItem>, now: Long) {
        val keys = items.map { it.text }.toSet()
        for ((k, e) in entries) if (k !in keys && e.goneAt == null) e.goneAt = now
        for (i in items) {
            val e = entries[i.text]
            if (e == null) entries[i.text] = Entry(i, now, null) else { e.item = i; e.goneAt = null }
        }
        prune(now)
    }

    private fun keep(e: Entry, now: Long) = e.goneAt == null || (e.item.isDialogue() && now < e.since + readMillis(e.item.text))

    private fun prune(now: Long) {
        entries.entries.removeAll { !keep(it.value, now) }
        // Only the newest earlier lines stay.
        val old = entries.values.filter { it.goneAt != null }.sortedByDescending { it.goneAt }
        old.drop(maxOld).forEach { e -> entries.values.remove(e) }
    }

    /** What to show now: (item, isOld), current lines first. */
    fun visible(now: Long): List<Pair<SubItem, Boolean>> {
        prune(now)
        val current = entries.values.filter { it.goneAt == null }.map { it.item to false }
        val old = entries.values.filter { it.goneAt != null }.sortedByDescending { it.goneAt }.map { it.item to true }
        return current + old
    }

    /** When the next earlier line runs out of time (to redraw then), or null when none is waiting. */
    fun nextExpiry(): Long? = entries.values.filter { it.goneAt != null }.minOfOrNull { it.since + readMillis(it.item.text) }

    /** Takes [texts] off at once (another reading of a line that is on screen). */
    fun forget(texts: Set<String>) { entries.keys.removeAll(texts) }

    fun clear() = entries.clear()
}

/** A dialogue line: spoken text (a speaker, or a sentence) in the lower half, where games draw subtitles. */
fun isDialogue(i: SubItem) = (i.speaker != null || i.text.length >= 14) && i.y + i.h / 2f >= 0.5f

/** The subtitle block: every dialogue line on one plate over the English subtitle area. */
data class Block(val lines: List<Pair<SubItem, Boolean>>, val x: Float, val y: Float, val w: Float, val h: Float) {
    /** One English line's height (fraction of the screen), to size the Arabic like the game's text. */
    val lineH: Float get() = lines.filter { !it.second }.map { it.first.h / it.first.lines.coerceAtLeast(1) }.sorted().let { if (it.isEmpty()) h else it[it.size / 2] }
}

/** What to draw: the subtitle block (or null) and the other pieces (HUD prompts, menus, signs), each over its English. */
data class Scene(val block: Block?, val hud: List<Pair<SubItem, Boolean>>)

/** Splits what is shown into the subtitle block and the rest. Lines in the block keep screen order; earlier lines first. */
fun scene(shown: List<Pair<SubItem, Boolean>>): Scene {
    val (talk, hud) = shown.partition { isDialogue(it.first) }
    if (talk.isEmpty()) return Scene(null, hud)
    val current = talk.filter { !it.second }.ifEmpty { talk }
    val left = current.minOf { it.first.x }
    val top = current.minOf { it.first.y }
    val right = current.maxOf { it.first.x + it.first.w }
    val bottom = current.maxOf { it.first.y + it.first.h }
    val ordered = talk.filter { it.second } + talk.filter { !it.second }.sortedBy { it.first.y }
    return Scene(Block(ordered, left, top, right - left, bottom - top), hud)
}

/**
 * Recent dialogue for the side panel: newest last, each sentence once, at most [max] lines. Items are split into their
 * lines first, because the sender merges a speaker's lines into one paragraph that changes as it grows ("A", then
 * "A\nB", or a speaker name read on its own line) — comparing whole items let the same sentence in again and again.
 */
class History(private val max: Int = 8) {
    private val lines = ArrayDeque<SubItem>()
    var changedAt = 0L
        private set

    fun add(items: List<SubItem>, now: Long) {
        for (i in items.filter { isDialogue(it) && it.area?.instructions != true }) {
            for (raw in i.text.split('\n')) {
                val text = raw.trim()
                val key = norm(text)
                // A lone word is a speaker name or a HUD scrap ("Cal", "Right"), not a sentence.
                if (key.length < 6 || !text.contains(' ')) continue
                val same = lines.indexOfFirst { val k = norm(it.text); k == key || k.contains(key) || key.contains(k) }
                if (same >= 0) {
                    // The longer reading wins (the line finished typing in, or the OCR got more of it), in place.
                    if (key.length > norm(lines[same].text).length) { lines[same] = i.copy(text = text); changedAt = now }
                    continue
                }
                lines.addLast(i.copy(text = text))
                while (lines.size > max) lines.removeFirst()
                changedAt = now
            }
        }
    }

    /** Letters and digits only, so punctuation and spacing differences between two readings don't count. */
    private fun norm(s: String) = s.filter { it.isLetterOrDigit() }

    val items: List<SubItem> get() = lines.toList()
    fun clear() = lines.clear()
}
