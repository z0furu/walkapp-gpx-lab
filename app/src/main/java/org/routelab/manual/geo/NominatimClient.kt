package org.routelab.manual.geo

import org.routelab.manual.route.defaultOsrmHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

const val NOMINATIM_USER_AGENT = "WalkAppGPXLab/1.0 (+https://github.com/z0furu/walkapp-gpx-lab)"

private const val MIN_REQUEST_INTERVAL_MS = 1_000L

data class Place(
    val name: String,
    val address: String,
    val point: LatLng,
)

class NominatimClient(
    private val http: OkHttpClient = defaultOsrmHttpClient(),
    private val baseUrl: String = "https://nominatim.openstreetmap.org/",
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()
    private var lastRequestAt: Long? = null

    suspend fun search(query: String): List<Place> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addQueryParameter("q", trimmed)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", "5")
            .addQueryParameter("accept-language", "zh-TW,en")
            .build()
        return parseNominatimResponse(fetch(url))
    }

    suspend fun reverse(point: LatLng): Place? {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("reverse")
            .addQueryParameter("lat", point.lat.toString())
            .addQueryParameter("lon", point.lon.toString())
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("zoom", "18")
            .addQueryParameter("accept-language", "zh-TW,en")
            .build()
        return parseNominatimReverse(fetch(url))
    }

    private suspend fun fetch(url: HttpUrl): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NOMINATIM_USER_AGENT)
            .build()

        return mutex.withLock {
            val prev = lastRequestAt
            if (prev != null) {
                val waitMs = (MIN_REQUEST_INTERVAL_MS - (clock() - prev))
                    .coerceIn(0, MIN_REQUEST_INTERVAL_MS)
                if (waitMs > 0) {
                    sleeper(waitMs)
                }
            }
            lastRequestAt = clock()
            withContext(Dispatchers.IO) {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Nominatim HTTP ${resp.code}")
                    resp.body?.string() ?: throw IOException("Nominatim empty body")
                }
            }
        }
    }
}

fun parseNominatimResponse(json: String): List<Place> {
    val root = Json.parseToJsonElement(json) as? JsonArray
        ?: throw IllegalStateException("Nominatim response is not a JSON array")
    return root.mapNotNull { element -> (element as? JsonObject)?.let(::placeFrom) }
}

fun parseNominatimReverse(json: String): Place? {
    val obj = Json.parseToJsonElement(json) as? JsonObject
        ?: throw IllegalStateException("Nominatim reverse response is not a JSON object")
    if (obj.containsKey("error")) return null
    val rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    val roadName = if (rawName.isEmpty()) roadNameFrom(obj) else null
    if (roadName != null) {
        val lat = (obj["lat"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null
        val lon = (obj["lon"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null
        val address = (obj["display_name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return Place(name = roadName, address = address, point = LatLng(lat, lon))
    }
    return placeFrom(obj)
}

private fun roadNameFrom(obj: JsonObject): String? {
    val addr = obj["address"] as? JsonObject ?: return null
    val road = (addr["road"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    if (road.isEmpty()) return null
    val houseNumber = (addr["house_number"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    return if (houseNumber.isEmpty()) road else "$road $houseNumber"
}

private fun placeFrom(obj: JsonObject): Place? {
    val lat = (obj["lat"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null
    val lon = (obj["lon"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null
    val address = (obj["display_name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    val name = rawName.ifEmpty { address.substringBefore(",").trim() }
    if (name.isEmpty()) return null
    return Place(name = name, address = address, point = LatLng(lat, lon))
}
