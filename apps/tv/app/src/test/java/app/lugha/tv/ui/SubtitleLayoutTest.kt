package app.lugha.tv.ui

import app.lugha.tv.link.SubItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLayoutTest {
    private fun item(text: String, y: Float, speaker: String? = "Cop") = SubItem(text, speaker, 0.35f, y, 0.3f, 0.03f, 1)

    @Test
    fun twoStackedSubtitlesDoNotCoverEachOther() {
        // Recorded case: "Cop: …" and "Jason: …" English lines 50 px apart, Arabic bubbles 90 px tall.
        val a = Rect(700, 820, 500, 90)
        val b = Rect(720, 870, 460, 90)
        val out = arrange(listOf(a, b), listOf(false, false), 2000, 1030, 6)
        assertEquals(a, out[0])
        assertFalse(out[0].overlaps(out[1], 0))
        assertTrue("the second line moves just below the first", out[1].top >= out[0].bottom)
    }

    @Test
    fun aLineThatWouldLeaveTheScreenMovesUpInstead() {
        val a = Rect(700, 930, 500, 90)
        val b = Rect(700, 935, 500, 90)
        val out = arrange(listOf(a, b), listOf(false, false), 2000, 1030, 6)
        assertFalse(out[0].overlaps(out[1], 0))
        assertTrue(out.all { it.top >= 0 && it.bottom <= 1030 })
    }

    @Test
    fun anEarlierLineGoesAboveTheCurrentOne() {
        val current = Rect(700, 850, 500, 90)
        val earlier = Rect(700, 850, 500, 90)
        val out = arrange(listOf(earlier, current), listOf(true, false), 2000, 1030, 6)
        assertEquals(current, out[1])
        assertTrue(out[0].bottom <= out[1].top)
    }

    @Test
    fun aReplacedLineStaysUntilReadThenGoes() {
        val hold = ReadingHold()
        val first = item("أوه! المشتبه فيه ترك مركبته!", 0.82f)
        val second = item("ازحف أسرع يا خوي.", 0.82f, "Jason")
        hold.update(listOf(first), 0)
        hold.update(listOf(second), 300) // the game replaced it after 0.3 s
        assertEquals(listOf(second to false, first to true), hold.visible(400))
        assertEquals(listOf(second to false), hold.visible(readMillis(first.text) + 1))
    }

    @Test
    fun onlyOneEarlierLineIsKeptAndHudWordsAreNot() {
        val hold = ReadingHold()
        val a = item("السطر الأول من الحوار هنا", 0.8f)
        val b = item("السطر الثاني من الحوار هنا", 0.8f)
        val c = item("السطر الثالث من الحوار هنا", 0.8f)
        val hud = item("هدد", 0.7f, null)
        hold.update(listOf(a, hud), 0)
        hold.update(listOf(b), 200)
        hold.update(listOf(c), 400)
        assertEquals(listOf(c to false, b to true), hold.visible(500))
    }

    @Test
    fun aLineBackOnScreenIsCurrentAgain() {
        val hold = ReadingHold()
        val a = item("السطر الأول من الحوار هنا", 0.8f)
        hold.update(listOf(a), 0)
        hold.update(emptyList(), 100)
        hold.update(listOf(a), 200)
        assertEquals(listOf(a to false), hold.visible(10_000))
    }

    @Test
    fun stackedDialogueBecomesOneBlockAndHudStaysApart() {
        // Recorded prison scene: Prisoner line over Lucia's, a HUD word to the right.
        val prisoner = SubItem("قلت لك ذاك الحقير الثاني، أنا ما سويت شيء.", "Prisoner", 0.308f, 0.702f, 0.384f, 0.013f, 1)
        val lucia = SubItem("إيه", "Lucia", 0.464f, 0.725f, 0.071f, 0.012f, 1)
        val hud = SubItem("تشغيل", null, 0.685f, 0.712f, 0.101f, 0.039f, 1)
        val s = scene(listOf(lucia to false, prisoner to false, hud to false))
        assertEquals(listOf(prisoner, lucia), s.block!!.lines.map { it.first })
        assertEquals(0.308f, s.block!!.x, 0.001f)
        assertEquals(0.737f, s.block!!.y + s.block!!.h, 0.001f)
        assertEquals(listOf(hud), s.hud.map { it.first })
    }

    @Test
    fun anEarlierLineSitsAtTheTopOfTheBlockAndTopTextIsNotDialogue() {
        val old = item("السطر الأول من الحوار هنا", 0.8f)
        val now = item("السطر الثاني من الحوار هنا", 0.8f)
        val tip = SubItem("اضغط مطولاً لتخفيف السرعة أثناء الهبوط", null, 0.01f, 0.2f, 0.2f, 0.06f, 2)
        val s = scene(listOf(now to false, old to true, tip to false))
        assertEquals(listOf(old to true, now to false), s.block!!.lines)
        assertEquals(listOf(tip), s.hud.map { it.first })
    }

    @Test
    fun historyKeepsRecentDialogueOnceNewestLast() {
        val h = History(max = 2)
        val a = item("السطر الأول من الحوار هنا", 0.8f)
        val b = item("السطر الثاني من الحوار هنا", 0.8f)
        val c = item("السطر الثالث من الحوار هنا", 0.8f)
        h.add(listOf(a, SubItem("هدد", null, 0.9f, 0.7f, 0.05f, 0.03f, 1)), 1)
        h.add(listOf(a, b), 2)
        h.add(listOf(c), 3)
        assertEquals(listOf(b, c), h.items)
        assertEquals(3L, h.changedAt)
    }

    // ---- Game style, from photos of real play (PS5, 2026-12-16) ----

    private fun game(kind: String, x: Float, y: Float, w: Float, h: Float, lines: Int = 1) = SubItem("بتوصلنا للغوص ولا لا؟", null, x, y, w, h, lines, kind = kind)

    @Test
    fun aSubtitleWhoseNameWasMissedIsNotAnObjective() {
        assertEquals("subtitle", gameKind(game("objective", 0.415f, 0.888f, 0.22f, 0.027f))) // "You gonna get us to the dive or not?"
        assertEquals("subtitle", gameKind(game("box", 0.4f, 0.888f, 0.2f, 0.027f))) // over a plain sky
        assertEquals("objective", gameKind(game("objective", 0.43f, 0.94f, 0.14f, 0.025f))) // "Get in Brian's truck"
        assertEquals("box", gameKind(game("box", 0.02f, 0.27f, 0.22f, 0.06f, 2)))
        assertEquals("prompt", gameKind(game("prompt", 0.4f, 0.888f, 0.2f, 0.02f)))
    }

    @Test
    fun theArabicKeepsOnePlaceForOneRowTwoRowsAndAStrayScrapAbove() {
        assertEquals(0.845f, subtitleBottom(game("subtitle", 0.4f, 0.888f, 0.2f, 0.027f)), 0.001f)
        assertEquals(0.845f, subtitleBottom(game("subtitle", 0.35f, 0.853f, 0.3f, 0.064f, 2)), 0.01f)
        assertEquals(0.845f, subtitleBottom(game("subtitle", 0.35f, 0.73f, 0.45f, 0.185f, 2)), 0.01f)
    }

    @Test
    fun linesSharingASpotStackUpward() {
        val now = Rect(700, 820, 500, 50)
        val before = Rect(500, 815, 900, 50)
        val out = stackUp(listOf(now, before, before), 6)
        assertEquals(now, out[0])
        for (a in out.indices) for (b in 0 until a) assertFalse(out[a].overlaps(out[b], 0))
        assertTrue(out[2].bottom <= out[1].top && out[1].bottom <= out[0].top)
    }

    // ---- Recorded in an hour of real play (PS5, 2026-12-16) ----

    private fun read(text: String, kind: String, speaker: String?, x: Float, y: Float, w: Float, h: Float, lines: Int = 1) = SubItem(text, speaker, x, y, w, h, lines, kind = kind)

    @Test
    fun scrapsOfThePictureAreNotDrawn() {
        val scraps = listOf(
            read("شمال", "subtitle", null, 0.17f, 0.894f, 0.01f, 0.016f), // the small map's "N"
            read("L35P", "subtitle", null, 0.49f, 0.758f, 0.07f, 0.087f), // a number plate
            read("d", "box", null, 0.62f, 0.804f, 0.02f, 0.018f),
            read("أنا", "box", null, 0.59f, 0.794f, 0.01f, 0.016f),
        )
        val lines = listOf(
            read("إيه", "objective", null, 0.46f, 0.892f, 0.07f, 0.021f),
            read("كينتون", "box", null, 0.82f, 0.913f, 0.04f, 0.019f), // the caller on the phone card
            read("كوكايين", "prompt", null, 0.21f, 0.964f, 0.05f, 0.021f),
        )
        assertEquals(lines.map { it.text }, GameSteady().update(scraps + lines, 0).map { it.text })
    }

    @Test
    fun aLineNeitherShiftsNorBouncesWhileItIsOnScreen() {
        val g = GameSteady()
        val text = "ماكل تاكو يا ورع؟ ولا أنت دايم كذا مليان هبال؟"
        val frames = listOf(
            read(text, "subtitle", "Local", 0.399f, 0.858f, 0.202f, 0.059f, 2),
            read(text, "subtitle", "Local", 0.399f, 0.828f, 0.202f, 0.088f, 3),
            read(text, "objective", null, 0.399f, 0.854f, 0.203f, 0.063f, 2),
            read(text, "subtitle", "Local", 0.399f, 0.794f, 0.241f, 0.129f, 5),
        )
        val out = frames.mapIndexed { n, f -> g.update(listOf(f), n * 200L).single() }
        assertEquals(setOf("Local"), out.map { it.speaker }.toSet())
        assertEquals(setOf("subtitle"), out.map { it.kind }.toSet())
        assertEquals(1, out.map { subtitleBottom(it) }.toSet().size)
        assertEquals(0.845f, subtitleBottom(out[0]), 0.001f)
    }

    @Test
    fun twoReadingsOfOneEnglishLineSettleOnOne() {
        val g = GameSteady()
        val a = read("وش قاعد تسوي أنت؟", "subtitle", "Local", 0.416f, 0.892f, 0.167f, 0.025f)
        val b = read("لوسيا، وش قاعدة تسوين؟", "objective", null, 0.415f, 0.892f, 0.169f, 0.025f)
        val shown = listOf(a, b, a, b, b).mapIndexed { n, f -> g.update(listOf(f), n * 150L).single().text }
        assertEquals(listOf(a.text, b.text, a.text, a.text, a.text), shown)
        assertEquals(setOf(b.text), g.dropped)
        // The next line has the same width by chance: it shows.
        val next = read("خلاص بنمشي الحين", "subtitle", "Local", 0.416f, 0.892f, 0.167f, 0.025f)
        assertEquals(next.text, g.update(listOf(next), 900).single().text)
    }

    @Test
    fun hintsAndMissionLinesKeepTheirOwnLook() {
        val card = app.lugha.tv.link.AreaStyle(place = "below", look = "card")
        assertTrue(card.instructions)
        assertEquals("box", gameKind(read("تلميحة: ركّز عشان تشوف", "subtitle", "Tip", 0.024f, 0.282f, 0.21f, 0.079f, 4).copy(area = card)))
        assertEquals("box", gameKind(read("فتش المنطقة عن أشياء ثمينة", "plain", null, 0.03f, 0.279f, 0.2f, 0.024f).copy(area = card)))
        assertEquals("objective", gameKind(read("اجلس على الـ كنبة", "box", null, 0.444f, 0.946f, 0.112f, 0.024f)))
        assertEquals("box", gameKind(read("كينتون", "subtitle", null, 0.82f, 0.913f, 0.04f, 0.019f)))
    }

    @Test
    fun signsAreNotKeptOnceTheirEnglishIsGone() {
        val hold = ReadingHold()
        hold.update(listOf(read("نوسترا سينيورا ديل أوسيو", "box", null, 0.6f, 0.777f, 0.15f, 0.029f)), 0)
        hold.update(emptyList(), 100)
        assertTrue(hold.visible(150).isEmpty())
    }
}
