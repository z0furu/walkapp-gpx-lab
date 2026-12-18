package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxWriterTest {

    // 2026-12-11T02:15:00Z
    private val time = 1_796_955_300_000L

    @Test
    fun write_fullDocument() {
        val gpx = GpxWriter.write(
            listOf(LatLng(25.0478, 121.517), LatLng(25.04805, 121.51732)),
            "WalkApp GPX Lab 路線 0.04 km",
            time,
        )
        val expected = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="WalkApp GPX Lab" xmlns="http://www.topografix.com/GPX/1/1">
              <metadata>
                <name>WalkApp GPX Lab 路線 0.04 km</name>
                <time>2026-12-11T02:15:00Z</time>
              </metadata>
              <trk>
                <name>WalkApp GPX Lab 路線 0.04 km</name>
                <trkseg>
                  <trkpt lat="25.0478000" lon="121.5170000"/>
                  <trkpt lat="25.0480500" lon="121.5173200"/>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent() + "\n"
        assertEquals(expected, gpx)
    }

    @Test
    fun write_escapesName() {
        val gpx = GpxWriter.write(listOf(LatLng(0.0, 0.0)), "A & B <\"C\"> 'D'", time)
        assertTrue(gpx.contains("<name>A &amp; B &lt;&quot;C&quot;&gt; &apos;D&apos;</name>"))
    }

    @Test
    fun write_formatsNegativeCoordinates() {
        val gpx = GpxWriter.write(listOf(LatLng(-33.8688197, -70.1234567)), "x", time)
        assertTrue(gpx.contains("<trkpt lat=\"-33.8688197\" lon=\"-70.1234567\"/>"))
    }

    @Test
    fun write_epochTimeIsUtc() {
        val gpx = GpxWriter.write(listOf(LatLng(0.0, 0.0)), "x", 0L)
        assertTrue(gpx.contains("<time>1970-01-01T00:00:00Z</time>"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun write_emptyPoints_throws() {
        GpxWriter.write(emptyList(), "x", time)
    }

    @Test
    fun escape_plainTextUnchanged() {
        assertEquals("台北 101", GpxWriter.escape("台北 101"))
    }
}
