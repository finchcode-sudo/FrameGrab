package com.finchcode.framegrab.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions

// ---------------------------------------------------------------- video info

data class VideoInfo(
    val uri: Uri,
    val name: String,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val durationMs: Long,
    val fps: Float,
    val frameCount: Int,
    val indexable: Boolean,
    /** Presentation time (µs) of every video frame, sorted. Null if it could not be read. */
    val ptsUs: LongArray? = null,
) {
    val baseName: String
        get() = name.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(60).ifBlank { "video" }

    val fpsLabel: String
        get() = if (abs(fps - fps.roundToInt()) < 0.05f) fps.roundToInt().toString()
        else String.format(Locale.US, "%.2f", fps)

    /** Real presentation time of [frame] in µs (works for variable-frame-rate videos). */
    fun timeUs(frame: Int): Long {
        val f = frame.coerceIn(0, frameCount - 1)
        val p = ptsUs
        return if (p != null && f < p.size) p[f] else (f * 1_000_000.0 / fps).toLong()
    }

    fun timeOf(frame: Int): Long = timeUs(frame) / 1000

    /** The frame the player shows at [us]: the last frame whose time is <= [us]. */
    fun frameAtUs(us: Long): Int {
        val p = ptsUs
        if (p == null || p.isEmpty()) return ((us * fps) / 1_000_000.0).roundToInt().coerceIn(0, frameCount - 1)
        var lo = 0
        var hi = p.size - 1
        var ans = 0
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            if (p[m] <= us) { ans = m; lo = m + 1 } else hi = m - 1
        }
        return ans.coerceIn(0, frameCount - 1)
    }

    fun frameAt(ms: Long): Int = frameAtUs(ms * 1000)

    companion object {
        fun load(ctx: Context, uri: Uri, nameOverride: String?): VideoInfo {
            val r = MediaMetadataRetriever()
            r.setDataSource(ctx, uri)
            fun meta(k: Int) = r.extractMetadata(k)
            val rawW = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dur = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val fc = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()
            r.release()
            require(dur > 0 && rawW > 0) { "无法读取视频" }

            var fps = 0f
            var pts: LongArray? = null
            runCatching {
                val ex = MediaExtractor()
                ex.setDataSource(ctx, uri, null)
                var vt = -1
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    if (vt < 0 && f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                        vt = i
                        if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            fps = runCatching { f.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                                .getOrElse { f.getFloat(MediaFormat.KEY_FRAME_RATE) }
                        }
                    }
                }
                if (vt >= 0) {
                    ex.selectTrack(vt)
                    var arr = LongArray(4096)
                    var n = 0
                    while (true) {
                        val t = ex.sampleTime
                        if (t < 0) break
                        if (n == arr.size) arr = arr.copyOf(n * 2)
                        arr[n++] = t
                        if (!ex.advance()) break
                    }
                    if (n > 1) {
                        val a = arr.copyOf(n)
                        a.sort()
                        pts = a
                    }
                }
                ex.release()
            }
            if (fc != null && fc > 0) {
                val est = fc * 1000f / dur
                if (fps <= 0f || abs(est - fps) > 1.5f) fps = est
            }
            if (fps <= 0f) fps = 30f
            var count = if (fc != null && fc > 0) fc else max(1, (dur * fps / 1000f).toInt())
            pts?.let { p ->
                count = p.size
                val span = p[p.size - 1] - p[0]
                if (span > 0) fps = (p.size - 1) * 1_000_000f / span
            }

            val swap = rot % 180 != 0
            return VideoInfo(
                uri = uri,
                name = nameOverride ?: displayName(ctx, uri),
                width = if (swap) rawH else rawW,
                height = if (swap) rawW else rawH,
                rotation = rot,
                durationMs = dur,
                fps = fps,
                frameCount = count,
                indexable = (fc != null && fc > 0) || pts != null,
                ptsUs = pts,
            )
        }

        private fun displayName(ctx: Context, uri: Uri): String {
            runCatching {
                ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.let { return it }
                }
            }
            return uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
        }
    }
}

// ---------------------------------------------------------------- frame source

/** Something that can hand out the picture of a given frame. */
interface FrameProvider {
    /** Full-resolution picture of [frame]. */
    fun full(frame: Int): Bitmap?

    /** Picture of [frame] with its longest side = [side]. */
    fun small(frame: Int, side: Int): Bitmap?
}

class FrameSource(ctx: Context, private val info: VideoInfo) : Closeable, FrameProvider {
    private val r = MediaMetadataRetriever().apply { setDataSource(ctx, info.uri) }
    // separate decoder for the timeline thumbnails so they never queue behind seeks
    private val rt = MediaMetadataRetriever().apply { setDataSource(ctx, info.uri) }
    private val thumbLock = Any()
    @Volatile private var closed = false

    private fun us(frame: Int) = info.timeUs(frame)

    /** Full-resolution frame at the nominal time of [frame] (time based, so variable-frame-rate videos stay in sync). */
    @Synchronized
    override fun full(frame: Int): Bitmap? = fullAt(us(frame.coerceIn(0, info.frameCount - 1)))

    /** Full-resolution frame that the player shows at [ms] (the frame covering that instant). */
    @Synchronized
    fun fullAtTime(ms: Long): Bitmap? = full(info.frameAt(ms))

    private fun fullAt(us: Long): Bitmap? {
        if (closed) return null
        return try {
            r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: Exception) {
            null
        }
    }

    /** Small exact frame, longest side = [side]. */
    @Synchronized
    override fun small(frame: Int, side: Int): Bitmap? {
        if (closed) return null
        val (w, h) = fit(side)
        return try {
            r.getScaledFrameAtTime(us(frame.coerceIn(0, info.frameCount - 1)), MediaMetadataRetriever.OPTION_CLOSEST, w, h)
        } catch (_: Exception) {
            null
        }
    }

    /** Fast keyframe thumbnail (nearest sync frame, no decoding up to the exact frame). */
    fun thumb(timeUs: Long, side: Int): Bitmap? {
        val (w, h) = fit(side)
        synchronized(thumbLock) {
            if (closed) return null
            return try {
                rt.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun fit(side: Int): Pair<Int, Int> =
        if (info.width >= info.height) side to max(1, side * info.height / info.width)
        else max(1, side * info.width / info.height) to side

    private fun fixRotation(b: Bitmap): Bitmap {
        if (info.rotation % 180 == 0 || info.width == info.height) return b
        // getFrameAtIndex may return an unrotated frame on some devices
        if (b.width == info.height && b.height == info.width) {
            val m = Matrix().apply { postRotate(info.rotation.toFloat()) }
            val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
            if (out !== b) b.recycle()
            return out
        }
        return b
    }

    override fun close() {
        closed = true
        synchronized(this) { runCatching { r.release() } }
        synchronized(thumbLock) { runCatching { rt.release() } }
    }
}

// ---------------------------------------------------------------- settings

enum class ImgFormat(val label: String, val ext: String, val mime: String) {
    JPG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp"),
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var format: ImgFormat
        get() = runCatching { ImgFormat.valueOf(sp.getString("format", "JPG")!!) }.getOrDefault(ImgFormat.JPG)
        set(v) = sp.edit().putString("format", v.name).apply()
    var quality: Int
        get() = sp.getInt("quality", 95)
        set(v) = sp.edit().putInt("quality", v).apply()
    var scale: Int
        get() = sp.getInt("scale", 100)
        set(v) = sp.edit().putInt("scale", v).apply()
    var subfolder: Boolean
        get() = sp.getBoolean("subfolder", true)
        set(v) = sp.edit().putBoolean("subfolder", v).apply()

    companion object {
        const val FOLDER = "FrameGrab"
    }
}

// ---------------------------------------------------------------- saving

object Saver {
    private class Counting(out: OutputStream) : FilterOutputStream(out) {
        var count = 0L
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
    }

    /** Returns saved uri + size in bytes. */
    fun save(ctx: Context, bmp: Bitmap, fileBase: String, prefs: Prefs, sub: String): Pair<Uri, Long>? {
        val fmt = prefs.format
        val scale = prefs.scale
        val out = if (scale in 1..99)
            Bitmap.createScaledBitmap(bmp, max(1, bmp.width * scale / 100), max(1, bmp.height * scale / 100), true)
        else bmp
        val dir = Environment.DIRECTORY_PICTURES + "/" + Prefs.FOLDER + if (prefs.subfolder) "/$sub" else ""
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileBase.${fmt.ext}")
            put(MediaStore.Images.Media.MIME_TYPE, fmt.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, dir)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            var size = 0L
            cr.openOutputStream(uri)!!.use { os ->
                val c = Counting(os)
                val cf = when (fmt) {
                    ImgFormat.JPG -> Bitmap.CompressFormat.JPEG
                    ImgFormat.PNG -> Bitmap.CompressFormat.PNG
                    ImgFormat.WEBP -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
                    else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                }
                out.compress(cf, prefs.quality, c)
                c.flush()
                size = c.count
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            cr.update(uri, values, null, null)
            uri to size
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            null
        } finally {
            if (out !== bmp) out.recycle()
        }
    }
}

// ---------------------------------------------------------------- planning

data class Params(
    val intervalIdx: Int = 3,
    val perSecond: Int = 5,
    val count: Int = 20,
    val smart: Int = 10,
    val diversity: Int = 1,
    val facePref: Boolean = true,
    val burstIdx: Int = 0,
) {
    val intervalSec: Float get() = INTERVALS[intervalIdx.coerceIn(0, INTERVALS.lastIndex)]
    val burstSec: Float get() = BURSTS[burstIdx.coerceIn(0, BURSTS.lastIndex)]

    companion object {
        val INTERVALS = listOf(0.1f, 0.25f, 0.5f, 1f, 2f, 3f, 5f, 10f, 15f, 30f, 60f)
        val BURSTS = listOf(0.25f, 0.5f, 1f, 2f)
        val COUNTS = listOf(5, 10, 20, 30, 50, 100, 200, 300)
        val SMARTS = listOf(5, 10, 20, 30, 50)
        val PER_SEC = listOf(1, 2, 3, 5, 10, 15, 24, 30, 60)
    }
}

object Planner {
    private const val CAP = 10_000

    fun plan(mode: Mode, p: Params, info: VideoInfo, start: Int, end: Int, cur: Int): List<Int> {
        val last = info.frameCount - 1
        val s = start.coerceIn(0, last)
        val e = end.coerceIn(s, last)
        return when (mode) {
            Mode.MANUAL -> listOf(cur.coerceIn(0, last))
            Mode.SMART -> emptyList()
            Mode.INTERVAL -> byTime(s, e, info, p.intervalSec * 1000.0)
            Mode.PER_SECOND ->
                if (p.perSecond >= info.fps.roundToInt()) (s..e).toList().take(CAP)
                else byTime(s, e, info, 1000.0 / p.perSecond)
            Mode.COUNT -> {
                val n = p.count
                if (e == s || n <= 1) listOf(s)
                else {
                    val t0 = info.timeUs(s)
                    val t1 = info.timeUs(e)
                    (0 until n).map { info.frameAtUs(t0 + (t1 - t0) * it / (n - 1)).coerceIn(s, e) }.distinct()
                }
            }
            Mode.BURST -> {
                val c = cur.coerceIn(0, last)
                val tc = info.timeUs(c)
                val w = (p.burstSec * 1_000_000).toLong()
                var lo = c
                while (lo > 0 && info.timeUs(lo - 1) >= tc - w) lo--
                var hi = c
                while (hi < last && info.timeUs(hi + 1) <= tc + w) hi++
                (lo..hi).toList()
            }
        }
    }

    /** One frame every [stepMs] of real video time (the frame the player shows at that time). */
    private fun byTime(s: Int, e: Int, info: VideoInfo, stepMs: Double): List<Int> {
        val out = ArrayList<Int>()
        val t0 = info.timeUs(s)
        val t1 = info.timeUs(e)
        var i = 0
        while (out.size < CAP) {
            val t = t0 + (i * stepMs * 1000).toLong()
            if (t > t1) break
            val idx = info.frameAtUs(t).coerceIn(s, e)
            if (out.isEmpty() || out.last() != idx) out += idx
            i++
        }
        return out
    }
}

// ---------------------------------------------------------------- smart pick

object Smart {
    /** Picks the sharpest, least-similar frames in [range]; optionally prefers open eyes and smiles. */
    fun pick(
        src: FrameProvider,
        range: IntRange,
        count: Int,
        diversity: Int,
        facePref: Boolean,
        progress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): List<Int> {
        val total = range.last - range.first + 1
        val k = min(total, max(count * 6, 60)).coerceAtMost(300)
        val cands = (0 until k).map { range.first + (it.toLong() * (total - 1) / max(1, k - 1)).toInt() }.distinct()
        data class C(val idx: Int, val sharp: Double, val face: Float, val hash: Long)

        val detector: FaceDetector? = if (facePref) runCatching {
            FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                    .build(),
            )
        }.getOrNull() else null

        val scored = ArrayList<C>()
        try {
            for ((i, idx) in cands.withIndex()) {
                if (cancelled()) return emptyList()
                val b = src.small(idx, 320)
                if (b != null) {
                    val face = if (detector != null) faceScore(detector, b) else 0.5f
                    scored += C(idx, sharpness(b), face, dhash(b))
                    b.recycle()
                }
                progress((i + 1f) / cands.size)
            }
        } finally {
            detector?.close()
        }
        if (scored.isEmpty()) return emptyList()

        val maxSharp = scored.maxOf { it.sharp }.coerceAtLeast(1e-6)
        fun score(c: C): Double {
            val sh = Math.sqrt(c.sharp / maxSharp)
            return if (detector != null) sh * 0.5 + c.face * 0.5 else sh
        }

        val sorted = scored.sortedByDescending { score(it) }
        val ths = when (diversity) {
            0 -> intArrayOf(4, 2, 0, -1)
            2 -> intArrayOf(16, 12, 8, 4, 0, -1)
            else -> intArrayOf(9, 6, 3, 0, -1)
        }
        val picked = ArrayList<C>()
        for (th in ths) {
            picked.clear()
            for (c in sorted) {
                if (picked.size >= count) break
                if (picked.all { java.lang.Long.bitCount(it.hash xor c.hash) > th }) picked += c
            }
            if (picked.size >= min(count, sorted.size)) break
        }
        return picked.map { it.idx }.sorted()
    }

    private fun faceScore(d: FaceDetector, b: Bitmap): Float {
        val faces = try {
            Tasks.await(d.process(InputImage.fromBitmap(b, 0)))
        } catch (_: Exception) {
            return 0.5f
        }
        if (faces.isEmpty()) return 0.5f
        return faces.map { f ->
            val l = f.leftEyeOpenProbability ?: 0.5f
            val r = f.rightEyeOpenProbability ?: 0.5f
            val sm = f.smilingProbability ?: 0.3f
            min(l, r) * 0.65f + sm * 0.35f
        }.average().toFloat()
    }

    private fun gray(b: Bitmap, w: Int, h: Int): IntArray {
        val s = Bitmap.createScaledBitmap(b, w, h, true)
        val px = IntArray(w * h)
        s.getPixels(px, 0, w, 0, 0, w, h)
        if (s !== b) s.recycle()
        for (i in px.indices) {
            val c = px[i]
            px[i] = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
        }
        return px
    }

    private fun sharpness(b: Bitmap): Double {
        val w = 160
        val h = max(3, 160 * b.height / max(1, b.width))
        val g = gray(b, w, h)
        var sum = 0.0
        var sq = 0.0
        var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (4 * g[i] - g[i - 1] - g[i + 1] - g[i - w] - g[i + w]).toDouble()
            sum += l; sq += l * l; n++
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return sq / n - mean * mean
    }

    private fun dhash(b: Bitmap): Long {
        val g = gray(b, 9, 8)
        var h = 0L
        var bit = 0
        for (y in 0 until 8) for (x in 0 until 8) {
            if (g[y * 9 + x] > g[y * 9 + x + 1]) h = h or (1L shl bit)
            bit++
        }
        return h
    }
}

// ---------------------------------------------------------------- motion photo

object MotionPhoto {
    /** Extracts the embedded MP4 of a motion photo into the cache, or null. */
    fun extract(ctx: Context, uri: Uri): File? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val head = String(bytes, 0, min(bytes.size, 512 * 1024), Charsets.ISO_8859_1)
        var start = -1
        Regex("MicroVideoOffset=\"(\\d+)\"").find(head)?.let {
            start = bytes.size - it.groupValues[1].toInt()
        }
        if (!isFtyp(bytes, start)) {
            val m = Regex("Item:Semantic=\"MotionPhoto\"[^>]*?Item:Length=\"(\\d+)\"").find(head)
                ?: Regex("Item:Length=\"(\\d+)\"[^>]*?Item:Semantic=\"MotionPhoto\"").find(head)
            if (m != null) start = bytes.size - m.groupValues[1].toInt()
        }
        if (!isFtyp(bytes, start)) start = findFtyp(bytes)
        if (start <= 0) return null
        val f = File(ctx.cacheDir, "motion_${System.currentTimeMillis()}.mp4")
        f.outputStream().use { it.write(bytes, start, bytes.size - start) }
        return f
    }

    private fun isFtyp(b: ByteArray, s: Int): Boolean =
        s > 0 && s + 8 <= b.size &&
            b[s + 4] == 'f'.code.toByte() && b[s + 5] == 't'.code.toByte() &&
            b[s + 6] == 'y'.code.toByte() && b[s + 7] == 'p'.code.toByte()

    private fun findFtyp(b: ByteArray): Int {
        for (i in 1024 until b.size - 8) {
            if (isFtyp(b, i)) {
                val size = ((b[i].toInt() and 0xFF) shl 24) or ((b[i + 1].toInt() and 0xFF) shl 16) or
                    ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF)
                if (size in 8..512) return i
            }
        }
        return -1
    }
}

// ---------------------------------------------------------------- sessions

data class Session(
    val id: String,
    val video: String,
    val mode: String,
    val created: Long,
    val items: List<String>,
    val bytes: Long,
) {
    companion object {
        fun new(video: String, mode: Mode) = Session(
            id = System.currentTimeMillis().toString() + (100..999).random(),
            video = video, mode = mode.name, created = System.currentTimeMillis(),
            items = emptyList(), bytes = 0,
        )
    }
}

object Sessions {
    private fun dir(ctx: Context) = File(ctx.filesDir, "sessions").apply { mkdirs() }

    @Synchronized
    fun save(ctx: Context, s: Session) {
        val o = JSONObject()
            .put("id", s.id).put("video", s.video).put("mode", s.mode)
            .put("created", s.created).put("bytes", s.bytes)
            .put("items", JSONArray(s.items))
        File(dir(ctx), "${s.id}.json").writeText(o.toString())
    }

    fun load(ctx: Context, id: String): Session? = runCatching {
        parse(File(dir(ctx), "$id.json").readText())
    }.getOrNull()

    fun all(ctx: Context): List<Session> =
        dir(ctx).listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { parse(it.readText()) }.getOrNull() }
            .sortedByDescending { it.created }

    fun delete(ctx: Context, id: String) {
        File(dir(ctx), "$id.json").delete()
    }

    private fun parse(t: String): Session {
        val o = JSONObject(t)
        val a = o.getJSONArray("items")
        return Session(
            o.getString("id"), o.getString("video"), o.getString("mode"),
            o.getLong("created"), List(a.length()) { a.getString(it) }, o.optLong("bytes"),
        )
    }
}

// ---------------------------------------------------------------- formatting

fun clock(ms: Long): String {
    val t = max(0L, ms)
    return String.format(Locale.US, "%d:%02d.%03d", t / 60000, (t / 1000) % 60, t % 1000)
}

fun duration(ms: Long): String {
    val s = max(0L, ms) / 1000
    return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
    else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

fun clock1(ms: Long): String {
    val t = max(0L, ms)
    return String.format(Locale.US, "%d:%02d.%d", t / 60000, (t / 1000) % 60, (t % 1000) / 100)
}
