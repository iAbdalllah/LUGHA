package app.lugha.tv.link

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Choreographer
import app.lugha.tv.BuildConfig
import java.net.Inet4Address
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine

/** A translated piece and where its English is on screen (fractions, origin top-left); [lines] = English line count. */
data class SubItem(
    val text: String, val speaker: String?, val x: Float, val y: Float, val w: Float, val h: Float, val lines: Int,
    /** Native style: the game's background and text colours (ARGB), when the sender sampled them. */
    val bg: Int? = null, val fg: Int? = null,
    /** Readable text colour and backdrop strength (0–1) for where the Arabic goes, sampled by the sender. */
    val toneFg: Int? = null, val toneShade: Float? = null,
    /** The player's design for the reading area this line came from (null: the general style). */
    val area: AreaStyle? = null,
    /** Game style: what the English is — "subtitle", "objective", "box", "prompt", "message" (a phone message or post) or "plain" (null: not sent). */
    val kind: String? = null,
    /** The game drew a solid plate behind the English (a hint box, card or menu). */
    val solid: Boolean = false,
    /** The colour the game gives the speaker's name (ARGB), when sampled. */
    val nameColor: Int? = null,
    /** [text] with the game's keyword colours as ~x~…~s~ ("اركب ~o~الطيارة~s~"), when the line has any. */
    val marked: String? = null,
    /** No text: a plain box over the English, which has no translation (yet), when its area asks for one. */
    val cover: Boolean = false,
    /** A game page's line (kind "page"): its font ("kufi", "tajawal"…; null: the general one) and role ("title": the big word). */
    val font: String? = null,
    val role: String? = null,
    /** The big word's Arabic starts here (fraction of the screen) instead of right under its English. */
    val below: Float? = null,
)

/**
 * How one reading area's translation looks and where it goes (set per area by the player).
 * [place]: "auto" (the general rules), "over"/"below"/"above" the English, or "custom" = inside [tx],[ty],[tw],[th]
 * (fractions of the screen) at [valign]. [look]: "auto", "subtitle" (text on the picture), "box" (the general plate
 * colour) or "card" (a dark card with an [accent] edge, like game hints). [boxW] scales the box width, [boxH] its
 * height (padding), [font] the text size.
 */
data class AreaStyle(
    val name: String = "",
    val place: String = "auto",
    val tx: Float = 0f, val ty: Float = 0f, val tw: Float = 0f, val th: Float = 0f,
    val valign: String = "bottom",
    val look: String = "auto",
    val align: String = "center",
    val font: Float = 1f,
    val boxW: Float = 1f,
    val boxH: Float = 1f,
    val accent: Int? = null,
    val bg: Int? = null,
    /** The reading area itself (fractions of the screen; 0 = not sent by an older sender), to size and anchor steadily. */
    val rx: Float = 0f, val ry: Float = 0f, val rw: Float = 0f, val rh: Float = 0f,
    // ---- The player's text look (null / default: the look the TV picks) ----
    /** Font id ("": the general one), text colour, the game's keyword colours on or off. */
    val typeface: String = "", val fg: Int? = null, val keys: Boolean = true,
    /** Box opacity 0–1, inner padding and corner rounding (px at 1080p). */
    val opacity: Float? = null, val pad: Float? = null, val radius: Float? = null,
    /** Text size in px at 1080p; or as tall as the game's text. */
    val sizePx: Float? = null, val matchGame: Boolean = false, val bold: Boolean = true, val spacing: Float = 1.1f,
    /** Outline colour and thickness (px at 1080p) for text without a box; a soft shadow. */
    val stroke: Int = android.graphics.Color.BLACK, val strokeW: Float = 1.2f, val shadow: Boolean = false,
    /** Box at least as big as the English; lines stack up from the bottom; this area's fade-in (ms). */
    val minBox: Boolean = false, val stack: Boolean = false, val fadeMs: Int? = null,
) {
    /** Drawn by its own rules rather than the general subtitle block / HUD layout. */
    val own get() = place != "auto" || look != "auto" || rw > 0f || styled

    /** The player changed how this area's text looks. */
    val styled get() = typeface.isNotEmpty() || fg != null || !keys || opacity != null || pad != null || radius != null || sizePx != null ||
        matchGame || !bold || spacing != 1.1f || shadow || minBox || stack || fadeMs != null

    /** A designed area that is not the dialogue one (hints, prompts, mission text): still drawn in history-only
     *  display, and kept out of the history panel. */
    val instructions get() = own && !((place == "over" || place == "auto") && (look == "box" || look == "auto" || look == "outline"))
}

/** [items] place each piece over its English; empty = show [text] at the style's position. */
data class Subtitle(val sid: Long, val text: String, val speaker: String?, val receivedAt: Long, val items: List<SubItem> = emptyList(), val marked: String? = null)

data class HubState(
    val subtitle: Subtitle? = null,
    val history: List<Subtitle> = emptyList(),
    val connectedTo: String? = null,
    val pairingCode: String = "",
    val address: String? = null,
    val port: Int = Wire.DEFAULT_PORT,
    val lastLatencyMs: Long? = null,
    val pairingLockedUntil: Long = 0,
    val style: OverlayStyle = OverlayStyle(),
    val senders: List<PairedSender> = emptyList(),
    val justPaired: String? = null,
    /** Bumped when translation stops or the sender leaves: the overlay drops everything, history included. */
    val wipe: Int = 0,
)

/** Process-wide receiver state shared by the server, the overlay service and the UI. */
object LinkHub {
    lateinit var store: LinkStore
        private set
    private val _state = MutableStateFlow(HubState())
    val state: StateFlow<HubState> = _state
    private val main = Handler(Looper.getMainLooper())
    private const val HISTORY = 50

    val tvName: String
        get() = runCatching { Settings.Global.getString(appContext.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?: "${Build.MANUFACTURER} ${Build.MODEL}"

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        store = LinkStore(appContext)
        _state.update { it.copy(style = store.style, senders = store.senders, address = localAddress()) }
        newPairingCode()
    }

    fun newPairingCode() {
        val code = NativeLink.newPairingCode().trim('"')
        _state.update { it.copy(pairingCode = code) }
        // Debug builds log the code so automated tests can pair; release builds never do.
        if (BuildConfig.DEBUG) Log.i("LughaPair", "code=$code")
    }

    fun setPort(port: Int) = _state.update { it.copy(port = port, address = localAddress()) }

    fun localAddress(): String? = runCatching {
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()

    // ── called by the server ──
    fun onConnected(name: String?) = _state.update { it.copy(connectedTo = name ?: "…") }
    fun onDisconnected() = _state.update { it.copy(connectedTo = null, subtitle = null, wipe = it.wipe + 1) }
    fun onPairingLocked(until: Long) = _state.update { it.copy(pairingLockedUntil = until) }

    fun onPaired(sender: PairedSender) {
        store.addSender(sender)
        _state.update { it.copy(senders = store.senders, justPaired = sender.name) }
        newPairingCode()
    }

    fun renameSender(publicKey: String, name: String) {
        store.senders.firstOrNull { it.publicKey == publicKey && it.name != name }?.let { store.addSender(it.copy(name = name)) }
        _state.update { it.copy(senders = store.senders) }
    }

    fun show(sub: Subtitle) = _state.update { s ->
        s.copy(subtitle = sub, history = (listOf(sub) + s.history.filter { it.sid != sub.sid }).take(HISTORY))
    }

    fun clear() = _state.update { it.copy(subtitle = null) }

    /** Translation stopped (or the sender left): nothing stays on screen. */
    fun clearAll() = _state.update { it.copy(subtitle = null, wipe = it.wipe + 1) }
    fun latency(ms: Long) = _state.update { it.copy(lastLatencyMs = ms) }

    fun setStyle(style: OverlayStyle) {
        store.style = style
        _state.update { it.copy(style = style) }
    }

    fun removeSender(publicKey: String) {
        store.removeSender(publicKey)
        _state.update { it.copy(senders = store.senders) }
    }

    fun consumeJustPaired() = _state.update { it.copy(justPaired = null) }

    /** Resumes after the next frame has been drawn (used for "painted" acks). */
    suspend fun awaitFrame() = suspendCancellableCoroutine { cont ->
        main.post { Choreographer.getInstance().postFrameCallback { if (cont.isActive) cont.resume(Unit) } }
    }
}
