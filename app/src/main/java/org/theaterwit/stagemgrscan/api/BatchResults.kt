package org.theaterwit.stagemgrscan.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

/** `200` answer to `POST /scans/batch`: one item per scan sent, in order. */
@Serializable
internal data class BatchResponseWire(
    @SerialName("results") val results: List<JsonObject>,
)

/**
 * Turns the batch answer's untagged items into [BatchItemResult]s: an item with a
 * non-null `error` was refused, any other item is an outcome body.
 */
internal object BatchResults {
    private const val CLIENT_SCAN_ID = "client_scan_id"
    private const val ERROR = "error"
    private const val MESSAGE = "message"

    /** @throws SerializationException when an item has no id or is not an outcome. */
    fun parse(body: String): List<BatchItemResult> =
        ApiJson.decodeFromString(BatchResponseWire.serializer(), body).results.map(::parseItem)

    private fun parseItem(item: JsonObject): BatchItemResult {
        val clientScanId = item.stringOrNull(CLIENT_SCAN_ID)
            ?: throw SerializationException("Batch item without $CLIENT_SCAN_ID")
        val error = item.stringOrNull(ERROR)
        return if (error != null) {
            BatchItemResult.Refused(clientScanId, error, item.stringOrNull(MESSAGE))
        } else {
            BatchItemResult.Outcome(clientScanId, ApiJson.decodeFromJsonElement<ScanOutcome>(item))
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val value = this[key] ?: return null
        if (value is JsonNull) return null
        if (value !is JsonPrimitive || !value.isString) {
            throw SerializationException("Batch item field $key is not a string")
        }
        return value.content
    }
}
