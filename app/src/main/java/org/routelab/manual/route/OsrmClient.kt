package org.routelab.manual.route

import org.routelab.manual.geo.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

fun defaultOsrmHttpClient(): OkHttpClient =
    OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

class OsrmClient(
    private val http: OkHttpClient = defaultOsrmHttpClient(),
    private val baseUrl: String = "https://routing.openstreetmap.de/routed-foot/",
) {
    suspend fun footRoute(points: List<LatLng>): List<LatLng> {
        val coords = points.joinToString(";") { "${it.lon},${it.lat}" }
        val req = Request.Builder()
            .url("${baseUrl}route/v1/foot/$coords?overview=full&geometries=geojson")
            .build()
        val body = withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("OSRM HTTP ${resp.code}")
                resp.body?.string() ?: throw IOException("OSRM empty body")
            }
        }
        return parseOsrmResponse(body)
    }
}

fun parseOsrmResponse(json: String): List<LatLng> {
    val root = Json.parseToJsonElement(json).jsonObject
    val code = root["code"]?.jsonPrimitive?.content
    check(code == "Ok") { "OSRM code: $code" }
    val route = (root["routes"] as? JsonArray)?.firstOrNull()?.jsonObject
        ?: throw IllegalStateException("OSRM no routes")
    val coords = route["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
        ?: throw IllegalStateException("OSRM no geometry")
    return coords.map {
        val pair = it.jsonArray
        val lon = pair[0].jsonPrimitive.doubleOrNull ?: throw IllegalStateException("bad lon")
        val lat = pair[1].jsonPrimitive.doubleOrNull ?: throw IllegalStateException("bad lat")
        LatLng(lat, lon)
    }
}
