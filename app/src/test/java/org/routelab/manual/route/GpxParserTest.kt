package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class GpxParserTest {
    @Test
    fun sampleImportsAsClosedTriangle() {
        val result = ok(java.io.File("../samples/triangle.gpx").readText())
        assertEquals(4, result.points.size)
        assertEquals(3, result.points.distinct().size)
        assertEquals(result.points.first(), result.points.last())
    }


    private fun ok(text: String) = GpxParser.parse(text) as GpxParser.Result.Ok

    @Test
    fun roundTripsGpxWriterOutput() {
        val pts = listOf(LatLng(25.0330, 121.5654), LatLng(25.0340, 121.5660), LatLng(25.0350, 121.5670))
        val result = ok(GpxWriter.write(pts, "A & B", 0L))
        assertEquals(3, result.points.size)
        pts.zip(result.points).forEach { (a, b) ->
            assertEquals(a.lat, b.lat, 1e-7)
            assertEquals(a.lon, b.lon, 1e-7)
        }
        assertEquals("A & B", result.name)
    }

    @Test
    fun prefersTrackPoints_overRoutePoints() {
        val gpx = """
            <gpx version="1.1"><rte>
              <rtept lat="1" lon="1"/><rtept lat="2" lon="2"/>
            </rte><trk><trkseg>
              <trkpt lon="121.5" lat="25.0"><ele>10</ele></trkpt>
              <trkpt lat='25.001' lon='121.5'></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()
        val result = ok(gpx)
        assertEquals(listOf(LatLng(25.0, 121.5), LatLng(25.001, 121.5)), result.points)
        assertNull(result.name)
    }

    @Test
    fun fallsBackToRoutePoints_andHandlesNamespacePrefix() {
        val gpx = """<g:gpx xmlns:g="http://www.topografix.com/GPX/1/1"><g:rte>
            <g:rtept lat="25.0" lon="121.5"/><g:rtept lat="25.002" lon="121.5"/></g:rte></g:gpx>"""
        assertEquals(2, ok(gpx).points.size)
    }

    @Test
    fun joinsSegments_skipsInvalidAndDuplicatePoints() {
        val gpx = """<gpx><trk>
            <trkseg><trkpt lat="25.0" lon="121.5"/><trkpt lat="25.0" lon="121.5"/></trkseg>
            <trkseg><trkpt lat="abc" lon="121.5"/><trkpt lat="95" lon="121.5"/>
            <trkpt lat="25.001" lon="121.5"/></trkseg></trk></gpx>"""
        assertEquals(listOf(LatLng(25.0, 121.5), LatLng(25.001, 121.5)), ok(gpx).points)
    }

    @Test
    fun errors() {
        assertEquals(
            GpxParser.Result.Error(GpxParser.Reason.NOT_GPX),
            GpxParser.parse("<kml><Placemark/></kml>"),
        )
        assertEquals(
            GpxParser.Result.Error(GpxParser.Reason.TOO_FEW_POINTS),
            GpxParser.parse("""<gpx><wpt lat="25" lon="121"/><trkpt lat="25" lon="121"/></gpx>"""),
        )
    }

    @Test
    fun downsamplesLongTracks_keepingEnds() {
        // 左右各偏 10 m 的鋸齒，簡化留得住每個點，才會走到抽樣。
        val n = GpxParser.MAX_POINTS * 2 + 1
        val body = (0 until n).joinToString("") { i ->
            val lon = if (i % 2 == 0) 121.5 else 121.5001
            """<trkpt lat="${25.0 + i * 0.0001}" lon="$lon"/>"""
        }
        val pts = ok("<gpx>$body</gpx>").points
        assertEquals(GpxParser.MAX_POINTS, pts.size)
        assertEquals(25.0, pts.first().lat, 1e-9)
        assertEquals(25.0 + (n - 1) * 0.0001, pts.last().lat, 1e-9)
    }

    @Test
    fun simplifiesStraightRuns_keepingCorners() {
        // 往北 100 個點，再往東 100 個點：只該剩起點、轉角、終點。
        val north = (0..100).map { i -> LatLng(25.0 + i * 0.00001, 121.5) }
        val east = (1..100).map { i -> LatLng(25.001, 121.5 + i * 0.00001) }
        val body = (north + east).joinToString("") { """<trkpt lat="${it.lat}" lon="${it.lon}"/>""" }
        val pts = ok("<gpx>$body</gpx>").points
        assertEquals(listOf(north.first(), north.last(), east.last()), pts)
    }

    @Test
    fun simplify_dropsOnlyPointsWithinTolerance() {
        val a = LatLng(25.0, 121.5)
        val b = LatLng(25.001, 121.5) // 約 111 m 外
        val nearLine = LatLng(25.0005, 121.500005) // 偏約 0.5 m
        val offLine = LatLng(25.0005, 121.50003) // 偏約 3 m
        assertEquals(listOf(a, b), GpxParser.simplify(listOf(a, nearLine, b), 1.0))
        assertEquals(listOf(a, offLine, b), GpxParser.simplify(listOf(a, offLine, b), 1.0))
        assertEquals(listOf(a, b), GpxParser.simplify(listOf(a, b), 1.0))
    }

    @Test
    fun simplify_handlesLongTrackWithoutStackOverflow() {
        val zigzag = (0 until 20_000).map { i -> LatLng(25.0 + i * 0.00001, if (i % 2 == 0) 121.5 else 121.50005) }
        assertEquals(zigzag.size, GpxParser.simplify(zigzag, 1.0).size)
    }

    @Test
    fun readLimited() {
        val bytes = "路線".toByteArray(Charsets.UTF_8)
        assertEquals("路線", GpxParser.readLimited(ByteArrayInputStream(bytes), bytes.size))
        assertNull(GpxParser.readLimited(ByteArrayInputStream(bytes), bytes.size - 1))
        assertTrue(GpxParser.readLimited(ByteArrayInputStream(ByteArray(0)), 10)!!.isEmpty())
    }
}
