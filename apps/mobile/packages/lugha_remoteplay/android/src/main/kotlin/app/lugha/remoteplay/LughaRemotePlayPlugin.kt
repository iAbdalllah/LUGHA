// LUGHA Remote Play (Android). AGPL-3.0 — see ../../../../../../LICENSE.
//
// Uses chiaki-ng's Kotlin binding (com.metallic.chiaki.lib, compiled from the submodule) for discovery, registration
// and the Remote Play session. The session's video decoder renders into an ImageReader instead of a screen; a few
// times a second the latest frame is read with ML Kit's on-device text recognizer, and the lines inside the subtitle
// area are sent to Dart. Nothing is displayed and no game audio is played (see SessionHost.mute).
package app.lugha.remoteplay

import android.graphics.ImageFormat
import android.graphics.Rect
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.metallic.chiaki.lib.Codec
import com.metallic.chiaki.lib.ConnectInfo
import com.metallic.chiaki.lib.ConnectVideoProfile
import com.metallic.chiaki.lib.ConnectedEvent
import com.metallic.chiaki.lib.ChiakiLog
import com.metallic.chiaki.lib.DiscoveryHost
import com.metallic.chiaki.lib.DiscoveryService
import com.metallic.chiaki.lib.DiscoveryServiceOptions
import com.metallic.chiaki.lib.LoginPinRequestEvent
import com.metallic.chiaki.lib.QuitEvent
import com.metallic.chiaki.lib.Regist
import com.metallic.chiaki.lib.RegistEventCanceled
import com.metallic.chiaki.lib.RegistEventFailed
import com.metallic.chiaki.lib.RegistEventSuccess
import com.metallic.chiaki.lib.RegistInfo
import com.metallic.chiaki.lib.Session
import com.metallic.chiaki.lib.Target
import com.metallic.chiaki.lib.VideoFPSPreset
import com.metallic.chiaki.lib.VideoResolutionPreset
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.net.InetSocketAddress

class LughaRemotePlayPlugin : FlutterPlugin, MethodChannel.MethodCallHandler, EventChannel.StreamHandler {
    private lateinit var channel: MethodChannel
    private lateinit var events: EventChannel
    private var sink: EventChannel.EventSink? = null
    private val main = Handler(Looper.getMainLooper())
    private var session: SessionHost? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel = MethodChannel(binding.binaryMessenger, "app.lugha/remoteplay").also { it.setMethodCallHandler(this) }
        events = EventChannel(binding.binaryMessenger, "app.lugha/remoteplay/events").also { it.setStreamHandler(this) }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        session?.stop()
        session = null
        channel.setMethodCallHandler(null)
        events.setStreamHandler(null)
    }

    override fun onListen(arguments: Any?, events: EventChannel.EventSink?) { sink = events }
    override fun onCancel(arguments: Any?) { sink = null }

    private fun emit(e: Map<String, Any?>) = main.post { sink?.success(e) }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        try {
            when (call.method) {
                "discover" -> discover(call.argument<Int>("timeoutMs") ?: 3000, result)
                "register" -> register(call, result)
                "wakeup" -> {
                    // The wake-up credential is the registration key, which the console sends as hex text
                    // (chiaki-ng's DiscoveryManager does the same).
                    val registKey = Base64.decode(call.argument<String>("registKey"), Base64.DEFAULT)
                    val text = String(registKey.takeWhile { it != 0.toByte() }.toByteArray(), Charsets.US_ASCII)
                    val credential = text.toULongOrNull(16) ?: run { result.error("bad_key", "Unreadable registration key", null); return }
                    // Fire-and-forget UDP packet; the PS5 shows up as ready in discovery a few seconds later.
                    DiscoveryService.wakeup(null, call.argument<String>("host")!!, credential, call.argument<Boolean>("ps5") ?: true)
                    result.success(null)
                }
                "start" -> {
                    session?.stop()
                    val area = areasOf(call)
                    session = SessionHost(
                        host = call.argument<String>("host")!!,
                        ps5 = call.argument<Boolean>("ps5") ?: true,
                        registKey = Base64.decode(call.argument<String>("registKey"), Base64.DEFAULT),
                        morning = Base64.decode(call.argument<String>("rpKey"), Base64.DEFAULT),
                        area = area,
                        fps = call.argument<Int>("fps") ?: 4,
                        height = call.argument<Int>("height") ?: 720,
                        emit = ::emit,
                    ).also { it.start() }
                    result.success(null)
                }
                "setArea" -> { session?.area = areasOf(call); result.success(null) }
                "setLoginPin" -> { session?.setLoginPin(call.argument<String>("pin") ?: ""); result.success(null) }
                // The newest frame as JPEG, for drawing reading areas on it (null until one arrived).
                "snapshot" -> {
                    val s = session ?: return result.success(null)
                    Thread { val jpg = s.snapshotJpeg(); main.post { result.success(jpg) } }.start()
                }
                "stop" -> { session?.stop(); session = null; result.success(null) }
                else -> result.notImplemented()
            }
        } catch (e: Exception) {
            result.error("remoteplay_error", e.message ?: e.toString(), null)
        }
    }

    /** "areas" (reading areas: text is read only inside them), else the single "area". */
    private fun areasOf(call: MethodCall): List<FloatArray> =
        call.argument<List<Map<String, Double>>>("areas")?.takeIf { it.isNotEmpty() }?.map { areaOf(it) }
            ?: listOf(areaOf(call.argument<Map<String, Double>>("area")))

    private fun areaOf(m: Map<String, Double>?) =
        if (m == null) floatArrayOf(0.08f, 0.70f, 0.84f, 0.26f)
        else floatArrayOf(m["x"]!!.toFloat(), m["y"]!!.toFloat(), m["w"]!!.toFloat(), m["h"]!!.toFloat())

    // ---- discovery ----

    private fun discover(timeoutMs: Int, result: MethodChannel.Result) {
        val found = linkedMapOf<String, DiscoveryHost>()
        val service = DiscoveryService(
            DiscoveryServiceOptions(16UL, 3UL, 500UL, InetSocketAddress("255.255.255.255", 987)),
        ) { hosts -> synchronized(found) { hosts.forEach { h -> h.hostAddr?.let { found[it] = h } } } }
        main.postDelayed({
            service.dispose()
            val list = synchronized(found) { found.values.toList() }.map { h ->
                mapOf(
                    "host" to h.hostAddr, "name" to h.hostName, "id" to h.hostId, "ps5" to h.isPS5, "app" to h.runningAppName,
                    "state" to when (h.state) { DiscoveryHost.State.READY -> "ready"; DiscoveryHost.State.STANDBY -> "standby"; else -> "unknown" },
                )
            }
            result.success(list)
        }, timeoutMs.toLong())
    }

    // ---- registration ----

    private fun register(call: MethodCall, result: MethodChannel.Result) {
        val accountId = Base64.decode(call.argument<String>("accountId"), Base64.DEFAULT)
        if (accountId.size != RegistInfo.ACCOUNT_ID_SIZE) {
            result.error("bad_account_id", "PSN account id must be 8 bytes", null); return
        }
        val pin = call.argument<String>("pin")!!.filter(Char::isDigit)
        val ps5 = call.argument<Boolean>("ps5") ?: true
        val host = call.argument<String>("host")!!
        val info = RegistInfo(if (ps5) Target.PS5_1 else Target.PS4_10, host, false, null, accountId, pin.toInt())
        val log = ChiakiLog(ChiakiLog.Level.INFO.value or ChiakiLog.Level.WARNING.value or ChiakiLog.Level.ERROR.value) { _, _ -> }
        var regist: Regist? = null
        var done = false
        regist = Regist(info, log) { ev ->
            main.post {
                if (done) return@post
                done = true
                when (ev) {
                    is RegistEventSuccess -> {
                        val h = ev.host
                        result.success(
                            mapOf(
                                "host" to host, "ps5" to h.target.isPS5, "nickname" to h.serverNickname,
                                "regist_key" to Base64.encodeToString(h.rpRegistKey, Base64.NO_WRAP),
                                "rp_key" to Base64.encodeToString(h.rpKey, Base64.NO_WRAP),
                                "mac" to h.serverMac.joinToString(":") { "%02x".format(it) },
                            ),
                        )
                    }
                    is RegistEventFailed -> result.error("regist_failed", "Registration failed — check the PIN and that this phone is on the same network as the PS5.", null)
                    is RegistEventCanceled -> result.error("regist_canceled", "Registration canceled", null)
                }
                regist?.dispose()
            }
        }
    }
}

/**
 * One Remote Play session whose frames are read, not shown.
 * [area] is (x, y, w, h) as fractions of the frame; it can change while running.
 */
private class SessionHost(
    host: String,
    ps5: Boolean,
    registKey: ByteArray,
    morning: ByteArray,
    @Volatile var area: List<FloatArray>,
    fps: Int,
    height: Int,
    private val emit: (Map<String, Any?>) -> Unit,
) {
    // 720p is plenty for subtitle text and keeps decoding and recognition light; 1080p reads small text better.
    private val profile = ConnectVideoProfile.preset(if (height == 1080) VideoResolutionPreset.RES_1080P else VideoResolutionPreset.RES_720P, VideoFPSPreset.FPS_30, Codec.CODEC_H264)
    private val session = Session(ConnectInfo(ps5, host, registKey, morning, profile), null, false)
    private val thread = HandlerThread("lugha-rp-frames").also { it.start() }
    private val handler = Handler(thread.looper)
    private val reader = ImageReader.newInstance(profile.width, profile.height, ImageFormat.YUV_420_888, 3)
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val intervalMs = 1000L / fps.coerceIn(1, 10)
    @Volatile private var busy = false
    @Volatile private var lastRun = 0L
    private var lastLines: List<String> = emptyList()
    // The whole-screen text (ML Kit reads it all anyway), sent about once a second for telling game pages apart.
    private var lastScan: List<String> = emptyList()
    private var lastScanAt = 0L

    fun start() {
        session.eventCallback = { e ->
            when (e) {
                is ConnectedEvent -> emit(mapOf("type" to "connected"))
                is LoginPinRequestEvent -> emit(mapOf("type" to "pin", "incorrect" to e.pinIncorrect))
                is QuitEvent -> emit(mapOf("type" to "stopped", "reason" to (e.reasonString ?: e.reason.toString()), "error" to e.reason.isError))
                else -> {}
            }
        }
        reader.setOnImageAvailableListener({ r -> onFrame(r) }, handler)
        session.setSurface(reader.surface)
        val err = session.start()
        if (!err.isSuccess) {
            emit(mapOf("type" to "stopped", "reason" to err.toString(), "error" to true))
        }
    }

    private fun onFrame(r: ImageReader) {
        val image = r.acquireLatestImage() ?: return
        val now = System.currentTimeMillis()
        if (busy || now - lastRun < intervalMs) { image.close(); return }
        busy = true
        lastRun = now
        val (w, h) = image.width to image.height
        // Keep a copy of the frame for snapshots (the area editor shows the picture), at most about once a second.
        if (now - lastCopy > 1000) {
            lastCopy = now
            runCatching { lastFrame = Triple(nv21(image), w, h) }
        }
        val boxes = area.map { a -> Rect((a[0] * w).toInt(), (a[1] * h).toInt(), ((a[0] + a[2]) * w).toInt(), ((a[1] + a[3]) * h).toInt()) }
        recognizer.process(InputImage.fromMediaImage(image, 0))
            .addOnSuccessListener { text ->
                // Lines whose centre falls inside a reading area, top to bottom, each with its area and box.
                val found = text.textBlocks.flatMap { it.lines }
                    .mapNotNull { l ->
                        val b = l.boundingBox ?: return@mapNotNull null
                        val n = boxes.indexOfFirst { it.contains(b.centerX(), b.centerY()) }
                        val t = l.text.trim()
                        if (n < 0 || t.isEmpty()) null else Triple(t, n, b)
                    }
                    .sortedBy { it.third.top }
                if (now - lastScanAt >= 900) {
                    lastScanAt = now
                    val all = text.textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { b -> l.text.trim().takeIf { it.isNotEmpty() }?.let { it to b } } }
                        .sortedBy { it.second.top }
                    val sl = all.map { it.first }
                    if (sl != lastScan) {
                        lastScan = sl
                        emit(mapOf("type" to "screen", "lines" to sl,
                            "boxes" to all.map { (_, b) -> listOf(b.left / w.toDouble(), b.top / h.toDouble(), b.width() / w.toDouble(), b.height() / h.toDouble()) }))
                    }
                }
                val lines = found.map { it.first }
                if (lines != lastLines) {
                    lastLines = lines
                    emit(mapOf("type" to "text", "lines" to lines, "areas" to found.map { it.second },
                        "boxes" to found.map { (_, _, b) -> listOf(b.left / w.toDouble(), b.top / h.toDouble(), b.width() / w.toDouble(), b.height() / h.toDouble()) }))
                }
            }
            .addOnCompleteListener {
                image.close()
                busy = false
            }
    }

    @Volatile private var lastFrame: Triple<ByteArray, Int, Int>? = null
    private var lastCopy = 0L

    fun snapshotJpeg(): ByteArray? {
        val (nv, w, h) = lastFrame ?: return null
        val out = java.io.ByteArrayOutputStream()
        android.graphics.YuvImage(nv, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), 70, out)
        return out.toByteArray()
    }

    /** YUV_420_888 (any strides) → NV21. */
    private fun nv21(image: android.media.Image): ByteArray {
        val w = image.width
        val h = image.height
        val out = ByteArray(w * h * 3 / 2)
        val y = image.planes[0]
        var pos = 0
        for (row in 0 until h) {
            val buf = y.buffer
            val start = row * y.rowStride
            for (col in 0 until w) out[pos++] = buf.get(start + col * y.pixelStride)
        }
        val u = image.planes[1]
        val v = image.planes[2]
        for (row in 0 until h / 2) {
            for (col in 0 until w / 2) {
                out[pos++] = v.buffer.get(row * v.rowStride + col * v.pixelStride)
                out[pos++] = u.buffer.get(row * u.rowStride + col * u.pixelStride)
            }
        }
        return out
    }

    fun setLoginPin(pin: String) = session.setLoginPin(pin)

    fun stop() {
        session.eventCallback = null
        session.stop()
        session.setSurface(null)
        session.dispose()
        reader.close()
        recognizer.close()
        thread.quitSafely()
    }
}
