package org.routelab.manual.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {

    @Test
    fun parse_validFormats_returnsLatLng() {
        val expected = LatLng(25.0330, 121.5654)

        assertEquals(expected, CoordinateParser.parse("25.0330, 121.5654"))
        assertEquals(expected, CoordinateParser.parse("25.0330,121.5654"))
        assertEquals(expected, CoordinateParser.parse("25.0330 121.5654"))
        assertEquals(expected, CoordinateParser.parse("  25.0330 ,  121.5654  "))
        assertEquals(expected, CoordinateParser.parse("25.0330，121.5654"))
        assertEquals(expected, CoordinateParser.parse("(25.0330, 121.5654)"))
    }

    @Test
    fun parse_negativeCoordinates_returnsLatLng() {
        assertEquals(LatLng(-33.8688, 151.2093), CoordinateParser.parse("-33.8688, 151.2093"))
    }

    @Test
    fun parse_boundaryValues_returnsLatLng() {
        assertEquals(LatLng(90.0, 180.0), CoordinateParser.parse("90, 180"))
        assertEquals(LatLng(-90.0, -180.0), CoordinateParser.parse("-90, -180"))
    }

    @Test
    fun parse_invalidInputs_returnsNull() {
        assertNull(CoordinateParser.parse(""))
        assertNull(CoordinateParser.parse("   "))
        assertNull(CoordinateParser.parse("25.0330"))
        assertNull(CoordinateParser.parse("1, 2, 3"))
        assertNull(CoordinateParser.parse("abc, 121"))
        assertNull(CoordinateParser.parse("90.0001, 0"))
        assertNull(CoordinateParser.parse("-90.0001, 0"))
        assertNull(CoordinateParser.parse("0, 180.0001"))
        assertNull(CoordinateParser.parse("0, -180.0001"))
        assertNull(CoordinateParser.parse("NaN, 0"))
        assertNull(CoordinateParser.parse("Infinity, 0"))
    }
}
