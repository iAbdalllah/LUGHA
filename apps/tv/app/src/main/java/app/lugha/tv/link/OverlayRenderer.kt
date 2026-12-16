package app.lugha.tv.link

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.lugha.tv.R
import app.lugha.tv.ui.GameSteady
import app.lugha.tv.ui.History
import app.lugha.tv.ui.ReadingHold
import app.lugha.tv.ui.Rect
import app.lugha.tv.ui.arrange
import app.lugha.tv.ui.gameKind
import app.lugha.tv.ui.inSubtitleBand
import app.lugha.tv.ui.stackUp
import app.lugha.tv.ui.subtitleBottom
import app.lugha.tv.ui.scene

/**
 * Draws subtitles on the full-screen layer above the game:
 * - the dialogue as one block over the English subtitle area (lines stacked in reading order, speaker inline, an
 *   earlier line kept dimmed on top until it could be read) — so lines never cover each other;
 * - HUD prompts and menu items each over their own English, moved aside when they would touch the block;
 * - optionally a narrow, fading side panel with the recent dialogue.
 * "over" hides the English on plates; "above" puts the Arabic just above it.
 */
class OverlayRenderer(private val context: Context, private val layer: FrameLayout) {
    private val main = Handler(Looper.getMainLooper())
    private val hold = ReadingHold()
    private val steady = GameSteady()
    private val history = History()
    private var lastSid: Long? = null
    private var lastState: HubState? = null
    private val again = Runnable { lastState?.let { render(it, force = true) } }

    private val amber = Color.rgb(0xE9, 0xB4, 0x4C)
    private val dm get() = context.resources.displayMetrics

    /** Stacking areas: their recent lines (newest last) and when each arrived, so earlier ones stay above the newest. */
    private val stacks = mutableMapOf<String, MutableList<Pair<SubItem, Long>>>()

    /** Where each designed area's card is attached and its text size, so it stays put between frames. */
    private class Slot(val ax: Float, val ay: Float, val px: Float, val at: Long = System.currentTimeMillis())
    private val slots = mutableMapOf<String, Slot>()

    /** Pieces on screen keyed by their text, so a piece that stays is updated in place (no flicker, no re-fade). */
    private val views = mutableMapOf<String, View>()

    fun clear() {
        main.removeCallbacks(again)
        layer.removeAllViews()
        views.clear()
        hold.clear()
        steady.clear()
        stacks.clear()
        history.clear()
        slots.clear()
        lastSid = null
    }

    private var lastWipe = 0

    fun render(s: HubState, force: Boolean = false) {
        if (s.wipe != lastWipe) {
            lastWipe = s.wipe
            clear()
        }
        lastState = s
        main.removeCallbacks(again)
        val now = System.currentTimeMillis()
        val style = s.style
        val sub = s.subtitle
        val sent = when {
            sub == null -> emptyList()
            sub.items.isNotEmpty() -> sub.items
            // Older senders: one line at the style's position.
            else -> listOf(SubItem(sub.text, sub.speaker, (1f - style.maxWidth) / 2f, style.positionY - 0.025f, style.maxWidth, 0.05f, 1, marked = sub.marked))
        }
        // Plain boxes over English that has no translation yet: drawn as they are, never held or kept in the history.
        val (covers, rest0) = sent.partition { it.cover }
        // A game page's lines (map, menus, Wasted…): each in place of its English, never held or kept in the history.
        val (page0, items0) = rest0.partition { it.kind == "page" }
        val game = style.display == "game"
        // What has no Arabic in it (a button's letter, a weapon's code) is left to the game's own text.
        val pageLines = page0.filterNot { it.text.none { c -> c in '\u0621'..'\u064A' } }
        val items = if (game) steady.update(items0, now) else items0
        if (sub?.sid != lastSid || force) {
            if (sub?.sid != lastSid) {
                hold.update(items, now)
                if (game) hold.forget(steady.dropped)
                history.add(items, now)
            }
            lastSid = sub?.sid
        }
        val shownAll = if (style.readHold) hold.visible(now) else items.map { it to false }
        // Lines from reading areas the player designed go by their area's rules; the rest by the general ones.
        // History only: the dialogue goes to the side panel, but instruction areas (bottom hints, top-left box) still show.
        val (own, shown) = when {
            style.display == "history" -> shownAll.filter { it.first.area?.instructions == true } to emptyList()
            game -> emptyList<Pair<SubItem, Boolean>>() to emptyList()
            else -> shownAll.partition { it.first.area?.own == true }
        }
        val sc = if (style.display == "history" || game) app.lugha.tv.ui.Scene(null, emptyList()) else scene(shown)
        val (sw, sh) = dm.widthPixels to dm.heightPixels
        val gap = (sh * 0.006f).toInt()
        val above = style.display == "above"

        data class Piece(val key: String, val view: View, val want: Rect, val alpha: Float = 1f, val fadeMs: Int? = null)
        val pieces = mutableListOf<Piece>()

        sc.block?.let { b ->
            // The subtitle area's own size settings, when the player set them (font, box width and height).
            val ar = b.lines.firstNotNullOfOrNull { it.first.area }
            val px = (b.lineH * sh * 0.9f * style.fontScale * (ar?.font ?: 1f)).coerceIn(16f, 96f)
            val key = "block"
            val v = (views[key] as? LinearLayout) ?: LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            fillBlock(v, b.lines, px, style, ar?.boxH ?: 1f)
            val bw = ar?.boxW ?: 1f
            val maxW = (b.w * sw * 1.35f * bw).coerceAtLeast(sw * 0.25f).coerceAtMost(sw * 0.95f).toInt()
            v.minimumWidth = if (above || style.mode == "outline") 0 else ((b.w * sw * bw).toInt() + (px * 0.6f).toInt()).coerceAtMost(maxW)
            v.minimumHeight = if (above || style.mode == "outline") 0 else ((b.h * sh).toInt() + (px * 0.3f).toInt()).let { (it * (ar?.boxH ?: 1f)).toInt() }
            v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
            val w = v.measuredWidth
            val h = v.measuredHeight
            val cx = (b.x + b.w / 2f) * sw
            // Over: anchored to the bottom English line, growing upward. Above: just above the English.
            val top = if (above) (b.y * sh - gap - h) else ((b.y + b.h) * sh + px * 0.15f - h)
            pieces += Piece(key, v, Rect((cx - w / 2f).toInt(), top.toInt(), w, h))
        }
        for ((i, old) in sc.hud) {
            val lineH = i.h * sh / i.lines.coerceAtLeast(1)
            val px = (lineH * 0.9f * style.fontScale).coerceIn(18f, 84f)
            val maxW = (i.w * sw * 1.6f).coerceAtLeast(sw * 0.25f).coerceAtMost(sw * 0.9f).toInt()
            val key = "hud:" + i.text
            val v = (views[key] as? TextView) ?: TextView(context)
            plate(v, i, px, style)
            v.maxWidth = maxW
            val cover = !above && style.mode == "native"
            v.minWidth = if (cover) (i.w * sw).toInt().coerceAtMost(maxW) + 8 else 0
            v.minHeight = if (cover) (i.h * sh).toInt() + 4 else 0
            v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
            val w = v.measuredWidth
            val h = v.measuredHeight
            val cx = (i.x + i.w / 2f) * sw
            val top = if (above) (i.y * sh - gap - h) else ((i.y + i.h / 2f) * sh - h / 2f)
            pieces += Piece(key, v, Rect((cx - w / 2f).toInt(), top.toInt(), w, h), if (old) 0.6f else 1f)
        }
        // Areas the player designed: one card per area (its lines together), placed by the area's own rule and kept
        // steady — the text recogniser's boxes wobble a little every frame, so a card keeps its place, size and text
        // size until the English really moves (more than a few percent of the screen) or its size really changes.
        val fixedOwn = mutableListOf<Piece>()
        val movableOwn = mutableListOf<Piece>()
        for ((name, all) in own.groupBy { it.first.area!!.name.ifEmpty { it.first.text } }) {
            // Busy scenes (several people talking): only the newest lines, never a growing stack — an earlier line is
            // shown (dimmed) only while nothing new is on screen in this area.
            val current = all.filter { !it.second }
            val a0 = all.first().first.area!!
            // Stacking: the earlier lines stay above the newest (up to 3), like a chat log growing from the bottom.
            val list = if (a0.stack) {
                // Up to 3 lines from the last 12 s, oldest on top; a line already there is not repeated.
                val mem = stacks.getOrPut(name) { mutableListOf() }
                for ((i, _) in current) if (mem.none { it.first.text == i.text }) mem += i to now
                mem.removeAll { now - it.second > 12_000 }
                while (mem.size > 3) mem.removeAt(0)
                mem.map { (i, _) -> i to (current.none { it.first.text == i.text }) }.ifEmpty { all.takeLast(1) }
            } else (if (current.isEmpty()) all.take(1) else current).sortedBy { it.first.y }.takeLast(2)
            val a = list.first().first.area!!
            val place = if (a.place == "auto") "over" else a.place
            val its = list.filter { !it.second }.map { it.first }.ifEmpty { list.map { it.first } }
            val ux = its.minOf { it.x }; val uy = its.minOf { it.y }
            val ur = its.maxOf { it.x + it.w }; val ub = its.maxOf { it.y + it.h }
            val key = "area:$name"
            val slot = slots[key]
            val lineH = its.map { it.h / it.lines.coerceAtLeast(1) }.sorted().let { it[it.size / 2] } * sh
            // The dialogue area (subtitles) keeps one text size for the whole game: sizing it from each frame's English
            // made it jump whenever the recogniser read a line taller, merged two rows, or caught a speaker name.
            val dialogue = !a.instructions
            var px = when {
                // The player's own size (px on a 1080p picture) or the game's text height.
                a.sizePx != null -> a.sizePx * sh / 1080f * style.fontScale
                a.matchGame -> (lineH * 0.95f).coerceIn(12f, sh * 0.08f)
                dialogue -> (sh * 0.03f * style.fontScale * a.font).coerceIn(14f, sh * 0.06f)
                else -> (lineH * 0.9f * style.fontScale * a.font).coerceIn(14f, sh * 0.05f * a.font.coerceAtLeast(0.5f))
            }
            if ((!dialogue || a.matchGame) && slot != null && kotlin.math.abs(px - slot.px) / slot.px < 0.3f) px = slot.px
            val v = (views[key] as? LinearLayout) ?: LinearLayout(context)
            fillArea(v, list, a, px, style)
            // Width: the English (or the reading area / custom box), times the player's box width; never the whole screen.
            val englishW = (ur - ux) * sw
            val baseW = when {
                place == "custom" -> a.tw * sw
                a.rw > 0f && place != "over" -> maxOf(englishW, a.rw * sw * 0.5f)
                else -> englishW
            }
            // Dialogue: as wide as the reading area allows, so a short English line doesn't squeeze the Arabic onto two
            // lines; the card itself fits its text (a pill), whatever else the recogniser caught beside the subtitle.
            val maxW = if (dialogue) (maxOf(a.rw * sw, englishW, sw * 0.6f) * a.boxW).coerceIn(sw * 0.3f, sw * 0.9f).toInt()
                       else (baseW * a.boxW).coerceIn(sw * 0.12f, sw * 0.9f).toInt()
            // Over the English (or below a game box): as wide as it, so it lines up with what the game drew.
            v.minimumWidth = if (a.minBox && place == "over") (englishW * 1.04f).toInt().coerceAtMost(maxW)
                else if (!dialogue && (place == "over" || place == "below" || place == "above") && a.look != "subtitle" && a.look != "outline") (englishW * a.boxW).toInt().coerceAtMost(maxW) else 0
            // "At least the game's text": the box also covers the English's full height.
            v.minimumHeight = if (a.minBox && place == "over") ((ub - uy) * sh * 1.08f).toInt() else 0
            v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
            val w = v.measuredWidth
            val h = v.measuredHeight.coerceAtMost((sh * 0.3f).toInt())
            // The anchor point: where the card attaches (fractions of the screen), held while the English barely moves.
            var ax = when {
                place == "custom" -> when (a.align) { "right" -> a.tx + a.tw; "left" -> a.tx; else -> a.tx + a.tw / 2f }
                a.align == "right" -> ur
                a.align == "left" || place == "below" || place == "above" -> ux
                // Dialogue: centred on the reading area (the game centres its subtitles), not on whatever text was
                // caught — a menu or sign at one side pulled the card off centre.
                dialogue && a.rw > 0f -> a.rx + a.rw / 2f
                else -> (ux + ur) / 2f
            }
            var ay = when (place) {
                "custom" -> when (a.valign) { "top" -> a.ty; "center" -> a.ty + a.th / 2f; else -> a.ty + a.th }
                "below" -> ub
                "above" -> uy
                else -> ub
            }
            if (slot != null && kotlin.math.abs(ax - slot.ax) < 0.04f && kotlin.math.abs(ay - slot.ay) < 0.04f) { ax = slot.ax; ay = slot.ay }
            slots[key] = Slot(ax, ay, px)
            val hAlign = if (place == "custom") a.align else if (a.align == "right") "right" else if (a.align == "left" || place == "below" || place == "above") "left" else "center"
            val left = when (hAlign) { "right" -> ax * sw - w; "left" -> ax * sw; else -> ax * sw - w / 2f }
            val top = when (place) {
                "custom" -> when (a.valign) { "top" -> ay * sh; "center" -> ay * sh - h / 2f; else -> ay * sh - h }
                "below" -> ay * sh + gap
                "above" -> ay * sh - gap - h
                // Over: bottom-anchored on the English's last line, growing upward — the subtitle line stays put.
                else -> ay * sh + px * 0.2f - h
            }
            val r = Rect(left.toInt().coerceIn(0, (sw - w).coerceAtLeast(0)), top.toInt().coerceIn(0, (sh - h).coerceAtLeast(0)), w, h)
            val alpha = if (list.all { it.second }) 0.6f else 1f
            // Designed areas keep their place; only the general pieces make way around them.
            fixedOwn += Piece(key, v, r, alpha, a.fadeMs)
        }
        // A card whose area has nothing now: forget its slot after a while so the next line can settle afresh.
        slots.keys.retainAll(own.map { "area:" + it.first.area!!.name.ifEmpty { it.first.text } }.toSet() + slots.filter { now - it.value.at < 4000 }.keys)
        // Game style: every piece in the look of the game text it translates, beside its English (which stays).
        if (game) {
            val (messages, rest) = shownAll.partition { it.first.kind == "message" }
            val (talk, other) = rest.partition { it.first.kind in setOf("subtitle", "objective", "plain") }
            // Spoken lines and objectives never cover each other: the newest keeps its place (the lowest English row
            // first), the rest move up above it, an earlier line kept for reading on top.
            val stack = talk.sortedWith(compareBy({ it.second }, { it.first.kind != "subtitle" }, { -(it.first.y + it.first.h) })).map { (i, old) ->
                val (key, v, r) = gamePiece(i, style, sw, sh, gap)
                // Dimmed only next to a newer line: a frame the reader missed must not make the line flash.
                Piece(key, v, r, if (old && talk.any { !it.second && it.first.kind == "subtitle" }) 0.6f else 1f)
            }
            val lines = stackUp(stack.map { it.want }, gap)
            lines.forEachIndexed { n, r -> if (r.top >= 0) fixedOwn += stack[n].copy(want = r) }
            // Signs and prompts: each clear of the others, and none over a line being spoken.
            val labels = other.sortedBy { -it.first.y }.map { (i, old) ->
                val (key, v, r) = gamePiece(i, style, sw, sh, gap)
                Piece(key, v, r, if (old) 0.6f else 1f)
            }.filter { p -> lines.none { it.overlaps(p.want, 0) } }
            stackUp(labels.map { it.want }, 1).forEachIndexed { n, r -> if (r.top >= 0 && lines.none { it.overlaps(r, 0) }) fixedOwn += labels[n].copy(want = r) }
            // Phone messages, laid out like a chat beside the phone (the phone stays readable): a column on the side
            // with more room, a clear gap from the phone's frame, each bubble level with its English bubble and
            // stacked without overlapping; received messages on the column's left, sent ones on its right.
            if (messages.isNotEmpty()) {
                val left = messages.minOf { it.first.x } * sw
                val right = messages.maxOf { it.first.x + it.first.w } * sw
                val onLeft = left >= sw - right
                val frame = sw * 0.035f // the phone's frame and margin around its message text
                val column = messages.maxOf { (it.first.w * sw * 1.45f).coerceIn(sw * 0.19f, sw * 0.3f) } * style.fontScale.coerceIn(0.8f, 1.4f)
                val colLeft = if (onLeft) left - frame - column else right + frame
                // Sent by the player: a bubble in a different colour from most (the game's blue against white), or,
                // when all share one colour, one pushed to the right of the phone's column.
                fun far(a: Int, b: Int) = kotlin.math.abs(Color.red(a) - Color.red(b)) + kotlin.math.abs(Color.green(a) - Color.green(b)) + kotlin.math.abs(Color.blue(a) - Color.blue(b)) > 36
                val bgs = messages.mapNotNull { it.first.bg }
                val usual = bgs.groupBy { b -> bgs.count { !far(it, b) } }.maxByOrNull { it.key }?.value?.first()
                val twoColours = usual != null && bgs.any { far(it, usual) }
                var bottom = 0f
                for ((i, old) in messages.sortedBy { it.first.y }) {
                    val sent = if (twoColours) i.bg != null && far(i.bg, usual!!)
                        else (i.x * sw - left) > (right - left) * 0.25f && (right - (i.x + i.w) * sw) < (right - left) * 0.08f
                    val (key, v, r0) = gamePiece(i.copy(solid = sent), style, sw, sh, gap, column.toInt())
                    val x = if (sent) colLeft + column - r0.width else colLeft
                    val y = maxOf(i.y * sh, bottom + gap * 0.8f)
                    val r = Rect(x.toInt().coerceIn(0, (sw - r0.width).coerceAtLeast(0)), y.toInt().coerceIn(0, (sh - r0.height).coerceAtLeast(0)), r0.width, r0.height)
                    bottom = r.bottom.toFloat()
                    fixedOwn += Piece(key, v, r, if (old) 0.6f else 1f)
                }
            }
        }
        // A game page: each line's Arabic on a plate in the game's colours, over its English.
        // The big word (WASTED) keeps its English; its Arabic goes under it, and the reason and buttons make way.
        val bigScreen = pageLines.any { it.role == "title" }
        if (style.display != "history") pageLines.forEachIndexed { n, i ->
            // Known by its text, not its place in the list: a line read or missed above it must not make it blink.
            pagePiece(i, pageLines.take(n).count { it.text == i.text }, style, sw, sh).let { (k, v, r) -> if (bigScreen && i.role != "title") movableOwn += Piece(k, v, r, 1f, 250) else fixedOwn += Piece(k, v, r, 1f, 250) }
        }
        // Boxes over English with no translation yet (areas set to "box straight away"): just the plate, on the English.
        if (style.display != "history") covers.forEachIndexed { n, i ->
            val a = i.area
            val key = "cover:${a?.name ?: n}"
            val v = views[key] ?: View(context)
            val p = a?.bg ?: style.plateRgb
            val scale = sh / 1080f
            v.background = GradientDrawable().apply {
                setColor(Color.argb(((a?.opacity ?: style.bgOpacity.coerceAtLeast(0.85f)) * 255).toInt(), Color.red(p), Color.green(p), Color.blue(p)))
                cornerRadius = (a?.radius ?: 6f) * scale
            }
            val padX = sw * 0.006f; val padY = sh * 0.006f
            val r = Rect((i.x * sw - padX).toInt(), (i.y * sh - padY).toInt(), (i.w * sw + 2 * padX).toInt(), (i.h * sh + 2 * padY).toInt())
            fixedOwn += Piece(key, v, r, 1f, 0)
        }
        // The subtitle block and hand-placed areas stay put; everything else makes way for them.
        val blockPieces = pieces.take(if (sc.block != null) 1 else 0)
        val ordered = blockPieces + fixedOwn + movableOwn + pieces.drop(blockPieces.size)
        pieces.clear(); pieces += ordered
        val rects = arrange(pieces.map { it.want }, pieces.map { false }, sw, sh, gap, fixed = blockPieces.size + fixedOwn.size)

        // History panel.
        if (style.historySide != "off" && history.items.isNotEmpty()) {
            val v = (views["history"] as? LinearLayout) ?: LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            fillHistory(v, style, sh)
            val w = (sw * 0.22f).toInt()
            val unbound = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), unbound)
            // Too tall: drop the oldest lines rather than cutting off the newest at the bottom.
            while (v.childCount > 1 && v.measuredHeight > sh * 0.6f) {
                v.removeViewAt(0)
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), unbound)
            }
            val left = if (style.historySide == "left") (sw * 0.015f).toInt() else sw - w - (sw * 0.015f).toInt()
            val top = (sh * 0.45f - v.measuredHeight / 2f).toInt().coerceAtLeast((sh * 0.1f).toInt())
            // Bright for a few seconds after a new line, then it steps back so it doesn't pull the eye.
            // Bright for a few seconds after a new line, then it steps back — unless it is the only thing shown.
            val fresh = now - history.changedAt < 6000 || style.display == "history"
            put("history", v, Rect(left, top, w, v.measuredHeight), if (fresh) 0.92f else 0.38f, style.fadeMs * 2)
            if (fresh && style.display != "history") main.postDelayed(again, history.changedAt + 6000 - now + 20)
        }

        val keep = pieces.map { it.key }.toMutableSet().apply { if (style.historySide != "off" && history.items.isNotEmpty()) add("history") }
        views.keys.filter { it !in keep }.forEach { layer.removeView(views.remove(it)) }
        // Off unless asked for over adb (setprop log.tag.LughaDraw DEBUG): what came in and where it was drawn.
        if (Log.isLoggable("LughaDraw", Log.DEBUG)) {
            Log.d("LughaDraw", "sid=${sub?.sid} display=${style.display} " +
                sent.joinToString { "in[${it.kind} ${it.area?.name} ${it.speaker} x=%.3f y=%.3f w=%.3f h=%.3f n=${it.lines} '${it.text.take(40)}']".format(java.util.Locale.US, it.x, it.y, it.w, it.h) } +
                " => " + pieces.mapIndexed { n, p -> "${p.key.take(40)} ${rects[n]} a=${p.alpha}" }.joinToString())
        }
        pieces.forEachIndexed { n, p -> put(p.key, p.view, rects[n], p.alpha, p.fadeMs ?: style.fadeMs) }

        if (style.readHold) hold.nextExpiry()?.let { main.postDelayed(again, (it - now).coerceIn(50, 5000)) }
    }

    // ---- Game style ----

    /**
     * One piece in the look of the game text it translates ([SubItem.kind], sent by the phone), placed so the English
     * stays visible: a subtitle just above its English with the speaker in the game's colour; an objective beside it in
     * a frame; a copy of a hint or card box (its colours) right under the game's box; a label just left of a button
     * prompt; anything else above its English.
     */
    private fun gamePiece(i: SubItem, style: OverlayStyle, sw: Int, sh: Int, gap: Int, columnW: Int = 0): Triple<String, View, Rect> {
        val kind = i.kind ?: gameKind(i)
        val key = "g:$kind:${i.text}"
        val lineH = i.h * sh / i.lines.coerceAtLeast(1)
        val v = (views[key] as? TextView) ?: TextView(context)
        val shadow = Color.argb(230, 0, 0, 0)
        v.apply {
            typeface = typeface(style.font)
            textDirection = View.TEXT_DIRECTION_RTL
            includeFontPadding = false
            setLineSpacing(0f, 1.08f)
            background = null
            setPadding(0, 0, 0, 0)
            setShadowLayer(0f, 0f, 0f, 0)
        }
        val px: Float
        val maxW: Int
        when (kind) {
            "subtitle", "plain" -> {
                px = (sh * (if (kind == "subtitle") 0.03f else 0.026f) * style.fontScale).coerceIn(14f, sh * 0.06f)
                maxW = (sw * 0.7f).toInt()
                v.text = SpannableStringBuilder().apply {
                    i.speaker?.let {
                        append("‏").append(it).append(":‏ ")
                        setSpan(ForegroundColorSpan(i.nameColor?.let(::bright) ?: amber), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    append(KeywordColours.spans(i.text, i.marked))
                }
                v.setTextColor(Color.WHITE)
                v.gravity = Gravity.CENTER_HORIZONTAL
                v.setShadowLayer(px * 0.18f, 0f, px * 0.05f, shadow)
            }
            "objective" -> {
                // One size: the reader's height for this line changes from frame to frame.
                px = (sh * 0.026f * style.fontScale).coerceIn(sh * 0.02f, sh * 0.045f)
                maxW = (sw * 0.6f).toInt()
                v.text = KeywordColours.spans(i.text, i.marked)
                v.setTextColor(Color.WHITE)
                v.typeface = Typeface.create(typeface(style.font), Typeface.BOLD)
                v.gravity = Gravity.CENTER
                v.background = frame(px)
                v.setPadding((px * 0.7f).toInt(), (px * 0.32f).toInt(), (px * 0.7f).toInt(), (px * 0.32f).toInt())
            }
            "box" -> {
                px = (lineH * 0.92f * style.fontScale).coerceIn(14f, sh * 0.04f)
                maxW = ((i.w * sw) + px * 2).coerceAtLeast(sw * 0.2f).coerceAtMost(sw * 0.6f).toInt()
                val bg = i.bg ?: style.plateRgb
                v.text = KeywordColours.spans(i.text, i.marked)
                v.setTextColor(readable(i.fg, bg))
                v.gravity = Gravity.START
                v.background = GradientDrawable().apply {
                    setColor(Color.argb(240, Color.red(bg), Color.green(bg), Color.blue(bg)))
                    cornerRadius = px * 0.12f
                }
                v.setPadding((px * 0.55f).toInt(), (px * 0.35f).toInt(), (px * 0.55f).toInt(), (px * 0.35f).toInt())
            }
            "message" -> {
                // A phone message or post: a chat bubble in the game bubble's colours (slightly see-through, like the
                // phone's), placed by the caller; [SubItem.solid] here = sent by the player (tail on the right).
                // Bigger than the phone's own text, which is small on a TV.
                val bg = i.bg ?: Color.rgb(44, 44, 46)
                px = (sh * 0.024f * style.fontScale).coerceIn(12f, sh * 0.042f)
                maxW = if (columnW > 0) columnW else (sw * 0.24f).toInt()
                val tail = px * 0.45f
                v.text = KeywordColours.spans(i.text, i.marked)
                v.setTextColor(readable(i.fg, bg))
                v.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                v.setLineSpacing(0f, 1.15f)
                v.background = ChatBubble(Color.argb(235, Color.red(bg), Color.green(bg), Color.blue(bg)), px * 0.75f, tail, sent = i.solid)
                val padX = (px * 0.65f).toInt(); val padY = (px * 0.4f).toInt()
                if (i.solid) v.setPadding(padX, padY, padX + tail.toInt(), padY) else v.setPadding(padX + tail.toInt(), padY, padX, padY)
            }
            else -> { // prompt
                px = (lineH * 0.95f * style.fontScale).coerceIn(14f, sh * 0.035f)
                maxW = (sw * 0.3f).toInt()
                v.text = KeywordColours.spans(i.text, i.marked)
                v.setTextColor(Color.WHITE)
                v.typeface = Typeface.create(typeface(style.font), Typeface.BOLD)
                v.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                v.setShadowLayer(px * 0.22f, 0f, 0f, shadow)
            }
        }
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        v.minWidth = if (kind == "box") (i.w * sw + px * 1.1f).toInt().coerceAtMost(maxW) else 0
        v.maxWidth = maxW
        v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        val w = v.measuredWidth
        val h = v.measuredHeight
        val ex = i.x * sw; val ey = i.y * sh; val ew = i.w * sw; val eh = i.h * sh
        var left: Float
        var top: Float
        when (kind) {
            "box" -> {
                // Under the game's box (its plate reaches a little past the text), aligned with its reading edge.
                left = ex + ew + px * 0.55f - w
                top = ey + eh + px * 0.75f
                if (top + h > sh) top = ey - px * 0.75f - h
            }
            "prompt" -> {
                left = ex - gap * 2 - w
                top = ey + eh / 2f - h / 2f
            }
            "objective" -> {
                // Right beside its English, level with it: above it is where the game writes its subtitles.
                left = ex + ew + px * 0.8f
                top = ey + eh / 2f - h / 2f
                if (left + w > sw * 0.98f) left = ex - px * 0.8f - w
                if (left < 0) { left = ex + ew / 2f - w / 2f; top = minOf(ey - gap, 0.845f * sh) - h }
            }
            "message" -> { // the caller places message bubbles beside the phone
                left = ex
                top = ey
            }
            "subtitle" -> {
                // The game centres its subtitles; text caught beside one (a button, a sign) must not pull it aside.
                left = (if (i.inSubtitleBand()) sw / 2f else ex + ew / 2f) - w / 2f
                top = subtitleBottom(i) * sh - h
            }
            else -> {
                left = ex + ew / 2f - w / 2f
                top = ey - gap - h
            }
        }
        val r = Rect(left.toInt().coerceIn(0, (sw - w).coerceAtLeast(0)), top.toInt().coerceIn(0, (sh - h).coerceAtLeast(0)), w, h)
        return Triple(key, v, r)
    }

    /** A page line: as tall as its English, over it, aligned with the side of the screen it sits on. The big word of
     *  Wasted / Mission failed in its title font, larger, with no plate. */
    private fun pagePiece(i: SubItem, n: Int, style: OverlayStyle, sw: Int, sh: Int): Triple<String, View, Rect> {
        val key = "p:$n:${i.text}"
        val v = (views[key] as? TextView) ?: TextView(context)
        val title = i.role == "title"
        val eh = i.h * sh; val ew = i.w * sw; val ex = i.x * sw; val ey = i.y * sh
        // A paragraph (several English rows): wrapped inside the English's column, at its rows' size.
        val para = !title && i.lines > 1
        var px = ((if (para) eh / i.lines else eh) * (if (title) 0.85f else 0.92f) * style.fontScale).coerceIn(12f, sh * 0.16f)
        val bg = i.bg ?: Color.rgb(24, 24, 32)
        v.apply {
            typeface = typeface(i.font ?: style.font)
            textDirection = View.TEXT_DIRECTION_RTL
            includeFontPadding = false
            setLineSpacing(0f, 1.0f)
            text = KeywordColours.spans(i.text, i.marked)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
            maxLines = 2
            setTextColor(if (title) (i.fg ?: Color.WHITE) else readable(i.fg, bg))
            if (title) {
                // Under the English big word, in its colour, on the picture (no plate), with a soft dark edge.
                background = null
                setShadowLayer(px * 0.18f, 0f, px * 0.05f, Color.argb(220, 0, 0, 0))
                setPadding((px * 0.2f).toInt(), 0, (px * 0.2f).toInt(), (px * 0.15f).toInt())
                gravity = Gravity.CENTER
                maxLines = 1
            }
            // Opaque: the Arabic replaces the English. On a plate the game drew, its colour; on the picture, darker
            // (the big word of Wasted keeps the game's colour for its letters, on a dark band).
            if (!title) background = GradientDrawable().apply {
                setColor(when {
                    i.solid -> Color.rgb(Color.red(bg), Color.green(bg), Color.blue(bg))
                    else -> Color.rgb(Color.red(bg) * 2 / 3, Color.green(bg) * 2 / 3, Color.blue(bg) * 2 / 3)
                })
                cornerRadius = px * 0.1f
            }
            if (!title) {
                setShadowLayer(0f, 0f, 0f, 0)
                setPadding((px * 0.3f).toInt(), (px * 0.08f).toInt(), (px * 0.3f).toInt(), (px * 0.08f).toInt())
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            if (para) {
                maxLines = Int.MAX_VALUE
                gravity = Gravity.START or Gravity.TOP
                setLineSpacing(0f, 1.15f)
            }
        }
        if (para) {
            // Exactly the column's width; smaller letters (to 60%) when the Arabic runs much longer.
            val cw = (ew + px * 0.6f).toInt().coerceAtMost((sw * 0.95f).toInt())
            v.minWidth = cw; v.maxWidth = cw; v.minHeight = (eh * 1.05f).toInt()
            val first = px
            while (true) {
                v.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
                if (v.measuredHeight <= eh * 1.2f || px <= first * 0.6f) break
                px *= 0.92f
                v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
            }
            val w = v.measuredWidth; val h = v.measuredHeight
            val cx = ex + ew / 2f
            val left = if (cx >= sw * 0.6f) ex + ew + first * 0.3f - w else ex - first * 0.3f
            val top = ey - first * 0.15f
            return Triple(key, v, Rect(left.toInt().coerceIn(0, (sw - w).coerceAtLeast(0)), top.toInt().coerceIn(0, (sh - h).coerceAtLeast(0)), w, h))
        }
        val maxW = (ew * 1.8f).coerceAtLeast(px * 9f).coerceAtLeast(sw * 0.12f).coerceAtMost(sw * 0.9f).toInt()
        // At least the English's size, so none of it shows around the Arabic.
        v.minWidth = if (title) 0 else (ew + px * 0.6f).toInt().coerceAtMost(maxW)
        v.minHeight = if (title) 0 else (eh * 1.15f).toInt()
        v.maxWidth = maxW
        v.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        val w = v.measuredWidth; val h = v.measuredHeight
        val cx = ex + ew / 2f
        val left = when {
            title || (cx > sw * 0.4f && cx < sw * 0.6f) -> cx - w / 2f
            cx >= sw * 0.6f -> ex + ew + px * 0.3f - w // right side: keep the right edge
            else -> ex - px * 0.3f
        }
        val top = if (title) (i.below?.let { it * sh } ?: (ey + eh)) + sh * 0.005f else ey + eh / 2f - h / 2f
        return Triple(key, v, Rect(left.toInt().coerceIn(0, (sw - w).coerceAtLeast(0)), top.toInt().coerceIn(0, (sh - h).coerceAtLeast(0)), w, h))
    }

    /** The objective frame: a thin gradient border (pink → orange → blue) around a dark fill. */
    private fun frame(px: Float): android.graphics.drawable.Drawable {
        val edge = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.rgb(255, 63, 164), Color.rgb(255, 138, 92), Color.rgb(79, 195, 247))).apply {
            cornerRadius = px * 0.18f
        }
        val fill = GradientDrawable().apply { setColor(Color.argb(225, 14, 14, 20)); cornerRadius = px * 0.12f }
        val stroke = (px * 0.1f).toInt().coerceAtLeast(3)
        return android.graphics.drawable.LayerDrawable(arrayOf(edge, fill)).apply { setLayerInset(1, stroke, stroke, stroke, stroke) }
    }

    /** A speaker's colour light enough to read on the picture: the sample sometimes catches what is behind the name. */
    private fun bright(c: Int): Int {
        val l = (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f
        if (l >= 0.6f) return c
        val t = (0.6f - l) / (1f - l)
        fun up(v: Int) = (v + (255 - v) * t).toInt()
        return Color.rgb(up(Color.red(c)), up(Color.green(c)), up(Color.blue(c)))
    }

    /** The game's text colour when it reads on [bg]; otherwise white or near-black, whichever does. */
    private fun readable(fg: Int?, bg: Int): Int {
        fun lum(c: Int) = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255
        if (fg != null && kotlin.math.abs(lum(fg) - lum(bg)) > 0.4) return fg
        return if (lum(bg) > 0.6) Color.rgb(18, 18, 23) else Color.WHITE
    }

    /** Adds or moves a view to [r]; a new one fades in over [fadeMs]. */
    private fun put(key: String, v: View, r: Rect, alpha: Float, fadeMs: Int) {
        val lp = FrameLayout.LayoutParams(r.width, r.height, Gravity.LEFT or Gravity.TOP).apply { leftMargin = r.left; topMargin = r.top }
        if (v.parent == null) {
            views[key] = v
            layer.addView(v, lp)
            if (fadeMs > 0) { v.alpha = 0f; v.animate().alpha(alpha).setDuration(fadeMs.toLong()).start() } else v.alpha = alpha
        } else {
            v.layoutParams = lp
            v.animate().alpha(alpha).setDuration(250).start()
        }
    }

    private fun typeface(font: String, bold: Boolean = true): Typeface {
        val res = when (font) {
            "naskh" -> R.font.noto_naskh_arabic
            "kufi" -> R.font.noto_kufi_arabic
            "cairo" -> R.font.cairo
            "tajawal" -> R.font.tajawal_bold
            "ruqaa" -> R.font.aref_ruqaa
            "amiri" -> R.font.amiri_bold
            else -> 0
        }
        val base = if (res != 0) androidx.core.content.res.ResourcesCompat.getFont(context, res) ?: Typeface.DEFAULT else Typeface.DEFAULT
        if (!bold) return base
        return if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, 600, false) else Typeface.create(base, Typeface.BOLD)
    }

    /** "Lucia: إيه" with the name in amber, on one line, right to left. */
    private fun line(text: String, speaker: String?, marked: String? = null) = SpannableStringBuilder().apply {
        speaker?.let {
            append("‏").append(it).append(":‏ ")
            setSpan(ForegroundColorSpan(amber), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(0.8f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        append(KeywordColours.spans(text, marked))
    }

    /** Drawn straight on the picture (no plate to cover the English): the colour must adapt to what is behind it. */
    private fun onPicture(style: OverlayStyle) = style.mode == "outline" || style.display == "above" && style.mode == "native"

    /**
     * Native ("original"): the game's own text colour on its own plate; on the picture, the readable colour the sender
     * sampled for that spot (light on dark scenes, dark on bright ones). Box/outline: the chosen colour.
     */
    private fun textColor(style: OverlayStyle, i: SubItem?): Int = when {
        style.mode == "native" && style.display == "above" -> i?.toneFg ?: Color.WHITE
        style.mode == "native" -> i?.fg ?: Color.WHITE
        // A light box colour: dark text so it reads (box style only; outline sits on the picture).
        style.mode == "box" && lightPlate(style) -> Color.rgb(18, 18, 23)
        style.textColor == "yellow" -> Color.rgb(255, 219, 64)
        else -> Color.WHITE
    }

    private fun lightPlate(style: OverlayStyle): Boolean {
        val p = style.plateRgb
        return (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255 > 0.6
    }

    /** The outline/backdrop colour: the opposite of the text. */
    private fun edge(text: Int): Int {
        val l = (0.2126 * Color.red(text) + 0.7152 * Color.green(text) + 0.0722 * Color.blue(text)) / 255
        return if (l < 0.5) Color.WHITE else Color.BLACK
    }

    private fun TextView.base(px: Float, style: OverlayStyle, i: SubItem?) {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.CENTER
        setLineSpacing(0f, 1.08f)
        typeface = typeface(style.font)
        if (onPicture(style)) setShadowLayer(px * 0.16f, 0f, 0f, edge(textColor(style, i)))
        else setShadowLayer(if (style.mode == "box" && !lightPlate(style)) 4f else 0f, 0f, 2f, Color.argb(220, 0, 0, 0))
    }

    private fun background(style: OverlayStyle, i: SubItem?, px: Float) = if (onPicture(style)) {
        // A soft backdrop in the edge colour, as strong as the sampled spot needs (busy ground, mid-grey).
        val shade = if (style.mode == "native") i?.toneShade ?: 0.3f else (i?.toneShade ?: 0f)
        if (shade <= 0.02f) null else GradientDrawable().apply {
            val e = edge(textColor(style, i))
            setColor(Color.argb((shade * 255).toInt(), Color.red(e), Color.green(e), Color.blue(e)))
            cornerRadius = px * 0.3f
        }
    } else GradientDrawable().apply {
        val p = style.plateRgb
        setColor(i?.bg.takeIf { style.mode == "native" } ?: Color.argb((style.bgOpacity * 255).toInt(), Color.red(p), Color.green(p), Color.blue(p)))
        cornerRadius = if (style.mode == "native") 4f else px * 0.3f
    }

    /** One designed area: its lines on its look ("card": dark with an accent edge; "box"; "subtitle": on the picture;
     *  "outline": on the picture with a real outline, like the game's own subtitles), in the player's text look. */
    private fun fillArea(v: LinearLayout, lines: List<Pair<SubItem, Boolean>>, a: AreaStyle, px: Float, style: OverlayStyle) {
        v.removeAllViews()
        v.orientation = LinearLayout.HORIZONTAL
        v.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val look = if (a.look == "auto") (if (style.mode == "outline") "subtitle" else "box") else a.look
        val scale = px / 30f // the player's px values are for a 1080p picture, where text is about 30 px
        val k = context.resources.displayMetrics.heightPixels / 1080f
        val padV = a.pad?.let { (it * k).toInt() } ?: (px * 0.28f * a.boxH).toInt()
        val padH = a.pad?.let { (it * 1.6f * k).toInt() } ?: (px * 0.5f).toInt()
        val first = lines.firstOrNull { !it.second }?.first ?: lines.first().first
        val plate = a.bg ?: (if (look == "card") Color.rgb(20, 22, 27) else style.plateRgb)
        val fg = a.fg ?: when (look) {
            "card" -> Color.WHITE
            "subtitle" -> first.toneFg ?: Color.WHITE
            "outline" -> Color.WHITE
            else -> if ((0.2126 * Color.red(plate) + 0.7152 * Color.green(plate) + 0.0722 * Color.blue(plate)) / 255 > 0.6) Color.rgb(18, 18, 23) else Color.WHITE
        }
        v.background = when (look) {
            "card" -> GradientDrawable().apply {
                setColor(Color.argb(((a.opacity ?: 0.91f) * 255).toInt(), Color.red(plate), Color.green(plate), Color.blue(plate)))
                cornerRadius = a.radius?.let { it * k } ?: (px * 0.22f)
                setStroke(1, Color.argb(60, 255, 255, 255))
            }
            "box" -> GradientDrawable().apply {
                setColor(Color.argb(((a.opacity ?: style.bgOpacity) * 255).toInt(), Color.red(plate), Color.green(plate), Color.blue(plate)))
                cornerRadius = a.radius?.let { it * k } ?: (px * 0.3f)
            }
            else -> null
        }
        // The accent edge sits on the reading side (right, for Arabic).
        a.accent?.takeIf { look != "subtitle" && look != "outline" }?.let { c ->
            v.addView(View(context).apply { setBackgroundColor(c) }, LinearLayout.LayoutParams((px * 0.14f).toInt().coerceAtLeast(3), LinearLayout.LayoutParams.MATCH_PARENT))
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
        }
        val g = when (a.align) { "right" -> Gravity.RIGHT; "left" -> Gravity.LEFT; else -> Gravity.CENTER_HORIZONTAL }
        val face = typeface(a.typeface.ifEmpty { style.font }, a.bold)
        fun TextView.common(i: SubItem) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
            textDirection = View.TEXT_DIRECTION_RTL
            gravity = g
            setLineSpacing(0f, a.spacing)
            // Subtitles: 2 lines at most (busy scenes stay compact). Hints, cards and stacked lines keep their text.
            maxLines = if (look == "card" || look == "box" && a.place != "over" || a.stack) 5 else 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = face
        }
        for ((i, old) in lines) {
            val text = line(i.text, i.speaker, i.marked.takeIf { a.keys })
            val tv = TextView(context).apply {
                common(i)
                this.text = text
                setTextColor(fg)
                // Text on the picture: an outline for contrast, in the area's accent colour when it has one (a frame in
                // the game's own colours, like the reference's "Vice City" style).
                if (look == "subtitle") {
                    val acc = a.accent
                    if (acc != null && a.fg == null) {
                        // GTA VI style: the text in a sunset gradient from the accent to warm orange, dark outline.
                        setTextColor(Color.WHITE)
                        setShadowLayer(px * 0.2f, 0f, px * 0.04f, Color.argb(235, 12, 10, 28))
                        addOnLayoutChangeListener { tv, _, _, _, _, _, _, _, _ ->
                            (tv as TextView).paint.shader = android.graphics.LinearGradient(0f, 0f, tv.width.toFloat(), 0f,
                                intArrayOf(acc, Color.rgb(0xFF, 0x8A, 0x5C), Color.rgb(0xFF, 0xC8, 0x57)), null, android.graphics.Shader.TileMode.CLAMP)
                        }
                    } else setShadowLayer(px * 0.18f, 0f, 0f, edge(fg))
                }
                if (a.shadow) setShadowLayer(px * 0.16f, px * 0.05f, px * 0.07f, Color.argb(200, 0, 0, 0))
            }
            val row: View = if (look == "outline" && a.strokeW > 0f) {
                // The game's look: the same text drawn twice — a thick outline underneath, the filled text on top. The
                // outline copy drops the colour spans so keywords keep a dark edge like everything else.
                FrameLayout(context).apply {
                    addView(TextView(context).apply {
                        common(i)
                        this.text = SpannableStringBuilder(text).apply { getSpans(0, length, ForegroundColorSpan::class.java).forEach { removeSpan(it) } }
                        setTextColor(a.stroke)
                        paint.style = android.graphics.Paint.Style.STROKE
                        paint.strokeJoin = android.graphics.Paint.Join.ROUND
                        paint.strokeWidth = a.strokeW * 2f * scale.coerceAtLeast(0.6f)
                    }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
                    addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
                }
            } else tv
            row.alpha = if (old) (if (a.stack) 0.8f else 0.55f) else 1f
            col.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        v.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun fillBlock(v: LinearLayout, lines: List<Pair<SubItem, Boolean>>, px: Float, style: OverlayStyle, boxH: Float = 1f) {
        v.removeAllViews()
        v.gravity = Gravity.CENTER
        v.background = background(style, lines.lastOrNull { !it.second }?.first ?: lines.lastOrNull()?.first, px)
        v.setPadding((px * 0.5f).toInt(), (px * 0.18f * boxH).toInt(), (px * 0.5f).toInt(), (px * 0.18f * boxH).toInt())
        for ((i, old) in lines) {
            v.addView(TextView(context).apply {
                base(px, style, i)
                text = line(i.text, i.speaker, i.marked)
                setTextColor(textColor(style, i))
                alpha = if (old) 0.55f else 1f
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
    }

    private fun plate(v: TextView, i: SubItem, px: Float, style: OverlayStyle) = v.apply {
        base(px, style, i)
        this.text = line(i.text, null, i.marked)
        setTextColor(textColor(style, i))
        background = background(style, i, px)
        setPadding((px * 0.3f).toInt(), (px * 0.05f).toInt(), (px * 0.3f).toInt(), (px * 0.05f).toInt())
    }

    private fun fillHistory(v: LinearLayout, style: OverlayStyle, sh: Int) {
        v.removeAllViews()
        val p = style.plateRgb
        v.background = GradientDrawable().apply { setColor(Color.argb((style.bgOpacity.coerceIn(0.35f, 0.9f) * 200).toInt(), Color.red(p), Color.green(p), Color.blue(p))); cornerRadius = sh * 0.012f }
        val px = sh * 0.021f * style.fontScale.coerceIn(0.8f, 1.3f)
        v.setPadding((px * 0.8f).toInt(), (px * 0.6f).toInt(), (px * 0.8f).toInt(), (px * 0.6f).toInt())
        val items = history.items
        items.forEachIndexed { n, i ->
            v.addView(TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
                textDirection = View.TEXT_DIRECTION_RTL
                gravity = Gravity.START
                typeface = typeface(style.font)
                setLineSpacing(0f, 1.05f)
                text = line(i.text, i.speaker, i.marked)
                setTextColor(if (lightPlate(style)) Color.rgb(18, 18, 23) else Color.WHITE)
                // Older lines fade back; the newest is brightest.
                alpha = 0.45f + 0.55f * (n + 1) / items.size
                setPadding(0, (px * 0.25f).toInt(), 0, (px * 0.25f).toInt())
            })
        }
    }
}
