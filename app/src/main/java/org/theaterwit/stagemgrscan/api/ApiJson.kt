package org.theaterwit.stagemgrscan.api

import kotlinx.serialization.json.Json

/**
 * The one Json configuration for the scanner API.
 *
 * - `ignoreUnknownKeys`: a newer server may add fields; the app must keep working.
 * - `explicitNulls = false`: optional request fields that are null are left out
 *   rather than sent as `null`.
 * - `coerceInputValues`: a `null` where the model has a default takes the default.
 */
val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
