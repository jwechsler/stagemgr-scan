package org.theaterwit.stagemgrscan.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The JSON text of the pairing QR shown in admin. Holds a secret, so toString hides it. */
@Serializable
data class PairingPayload(
    @SerialName("v") val version: Int? = null,
    @SerialName("server") val server: String? = null,
    @SerialName("pairing_token") val pairingToken: String? = null,
) {
    override fun toString(): String = "PairingPayload(version=$version, server=$server, pairingToken=<hidden>)"
}

/** Body of `POST /pairing`. */
@Serializable
data class PairingRequest(
    @SerialName("pairing_token") val pairingToken: String,
) {
    override fun toString(): String = "PairingRequest(pairingToken=<hidden>)"
}

@Serializable
data class DeviceInfo(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String,
    /**
     * The venue an administrator assigned this device to; null when it covers all venues.
     * A server from before device venues leaves the key out, which reads the same.
     */
    @SerialName("venue") val venue: String? = null,
)

/** `201` answer to `POST /pairing`. The device token is returned once and never again. */
@Serializable
data class PairingResponse(
    @SerialName("device_token") val deviceToken: String,
    @SerialName("device") val device: DeviceInfo,
    @SerialName("server_time") val serverTime: String? = null,
) {
    override fun toString(): String =
        "PairingResponse(deviceToken=<hidden>, device=$device, serverTime=$serverTime)"
}

/** `200` answer to `GET /status`. */
@Serializable
data class StatusResponse(
    @SerialName("device") val device: DeviceInfo,
    @SerialName("server_time") val serverTime: String? = null,
    @SerialName("api_version") val apiVersion: Int? = null,
    /** Development servers only: the frozen "now" the server judges scans against; null otherwise. */
    @SerialName("pretend_time") val pretendTime: String? = null,
)

/** The envelope every error response carries. `message` is written for an usher. */
@Serializable
data class ErrorEnvelope(
    @SerialName("error") val error: String? = null,
    @SerialName("message") val message: String? = null,
)
