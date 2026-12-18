package org.routelab.manual.steps

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 各個 Store 共用的 JSON 設定：讀取時忽略不認識的欄位。 */
internal val storageJson = Json { ignoreUnknownKeys = true }

/** 讀出 [key] 存的 JSON。沒有資料、空字串或格式錯誤時回傳 null。 */
internal inline fun <reified T> KeyValueStorage.readJson(key: String): T? {
    val raw = getString(key)
    if (raw.isNullOrBlank()) return null
    return try {
        storageJson.decodeFromString<T>(raw)
    } catch (_: Exception) {
        null
    }
}

internal inline fun <reified T> KeyValueStorage.writeJson(key: String, value: T) {
    putString(key, storageJson.encodeToString(value))
}
