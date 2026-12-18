package org.routelab.manual.route

import org.routelab.manual.geo.GeoMath
import org.routelab.manual.geo.LatLng
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.cos
import kotlin.math.hypot

/**
 * 從 GPX 文字讀出要走的點：優先用軌跡點（trkpt），沒有就用路線點（rtept）。
 * 不依賴 Android 的 XML 解析器，方便單元測試，也不會處理外部實體。
 */
object GpxParser {

    sealed interface Result {
        data class Ok(val points: List<LatLng>, val name: String?) : Result
        data class Error(val reason: Reason) : Result
    }

    enum class Reason { NOT_GPX, TOO_FEW_POINTS }

    /**
     * 簡化後點數仍超過這個值時平均抽樣，保留起點與終點。
     * 路線會整條存進 SharedPreferences（「我的路線」最多 20 條），所以不能太大。
     */
    const val MAX_POINTS = 5_000

    /** 簡化軌跡時允許偏離原軌跡的距離（公尺）；1 m 以內的抖動走起來看不出差別。 */
    const val SIMPLIFY_METERS = 1.0

    /** 簡化前先平均抽樣到這個點數；簡化最差是點數平方的時間，要先設上限。 */
    private const val MAX_POINTS_BEFORE_SIMPLIFY = 20_000

    /** 相鄰兩點距離小於這個值（公尺）視為重複點。 */
    private const val DUPLICATE_METERS = 0.5

    private val pointTag = Regex("""<(?:[\w.-]+:)?(trkpt|rtept)\b([^>]*)>""", RegexOption.IGNORE_CASE)
    private val latAttr = Regex("""\blat\s*=\s*["']([^"']*)["']""")
    private val lonAttr = Regex("""\blon\s*=\s*["']([^"']*)["']""")
    private val nameTag = Regex("""<(?:[\w.-]+:)?name\b[^>]*>([^<]*)</(?:[\w.-]+:)?name>""", RegexOption.IGNORE_CASE)
    private val gpxRoot = Regex("""<(?:[\w.-]+:)?gpx\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result {
        if (!gpxRoot.containsMatchIn(text)) return Result.Error(Reason.NOT_GPX)

        val track = mutableListOf<LatLng>()
        val route = mutableListOf<LatLng>()
        for (m in pointTag.findAll(text)) {
            val attrs = m.groupValues[2]
            val lat = latAttr.find(attrs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: continue
            val lon = lonAttr.find(attrs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            val target = if (m.groupValues[1].equals("trkpt", ignoreCase = true)) track else route
            target.add(LatLng(lat, lon))
        }

        val deduped = dedupe(track.ifEmpty { route })
        val points = downsample(simplify(downsample(deduped, MAX_POINTS_BEFORE_SIMPLIFY), SIMPLIFY_METERS), MAX_POINTS)
        if (points.size < 2) return Result.Error(Reason.TOO_FEW_POINTS)

        val name = nameTag.find(text)?.groupValues?.get(1)?.let(::unescape)?.trim()?.takeIf { it.isNotEmpty() }
        return Result.Ok(points, name)
    }

    /** 讀入整個檔案（UTF-8）；超過 [maxBytes] 時回傳 null。 */
    fun readLimited(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun dedupe(points: List<LatLng>): List<LatLng> {
        val out = ArrayList<LatLng>(points.size)
        for (p in points) {
            if (out.isEmpty() || GeoMath.distance(out.last(), p) >= DUPLICATE_METERS) out.add(p)
        }
        return out
    }

    /**
     * Douglas–Peucker 簡化：去掉離前後點連線不到 [tolerance] 公尺的點，保留起點與終點。
     * 用堆疊取代遞迴，幾萬個點也不會 stack overflow。
     */
    internal fun simplify(points: List<LatLng>, tolerance: Double): List<LatLng> {
        if (points.size <= 2) return points
        // 以第一點為原點投影到平面（公尺），步行軌跡範圍內誤差可忽略。
        val lat0 = Math.toRadians(points[0].lat)
        val mPerDegLat = 111_320.0
        val mPerDegLon = 111_320.0 * cos(lat0)
        val xs = DoubleArray(points.size) { (points[it].lon - points[0].lon) * mPerDegLon }
        val ys = DoubleArray(points.size) { (points[it].lat - points[0].lat) * mPerDegLat }

        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        val stack = ArrayDeque<IntArray>()
        stack.addLast(intArrayOf(0, points.lastIndex))
        while (stack.isNotEmpty()) {
            val (first, last) = stack.removeLast()
            var maxDist = 0.0
            var maxIndex = -1
            for (i in first + 1 until last) {
                val d = segmentDistance(xs[i], ys[i], xs[first], ys[first], xs[last], ys[last])
                if (d > maxDist) {
                    maxDist = d
                    maxIndex = i
                }
            }
            if (maxIndex >= 0 && maxDist > tolerance) {
                keep[maxIndex] = true
                stack.addLast(intArrayOf(first, maxIndex))
                stack.addLast(intArrayOf(maxIndex, last))
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    /** 點 (px, py) 到線段 (ax, ay)–(bx, by) 的距離。 */
    private fun segmentDistance(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    private fun downsample(points: List<LatLng>, max: Int): List<LatLng> {
        if (points.size <= max) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return List(max) { i -> points[Math.round(i * step).toInt().coerceAtMost(points.lastIndex)] }
    }

    private fun unescape(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
