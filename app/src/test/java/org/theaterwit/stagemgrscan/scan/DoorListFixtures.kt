package org.theaterwit.stagemgrscan.scan

import org.theaterwit.stagemgrscan.api.ApiJson
import org.theaterwit.stagemgrscan.api.DocExamples
import org.theaterwit.stagemgrscan.api.DoorList
import java.time.OffsetDateTime

/**
 * Door lists in the contract's wire shape (`GET /door_list`), decoded through the app's
 * Json and [OfflineDoorList.fromWire], so the judge is tested on what the server sends.
 */
object DoorListFixtures {
    const val MATINEE_ID = 911L
    const val EVENING_ID = 912L
    val MATINEE_AT: OffsetDateTime = OffsetDateTime.parse("2026-12-12T14:00:00-06:00")
    val EVENING_AT: OffsetDateTime = OffsetDateTime.parse("2026-12-12T19:30:00-06:00")

    val ticketCode: TicketCode = TicketCode.parse(DocExamples.TICKET_TOKEN)!!
    val otherCode: TicketCode = TicketCode.parse(DocExamples.OTHER_TICKET_TOKEN)!!

    /** A reserved ticket entry for [code] in the contract's shape. */
    fun reservedTicket(
        code: TicketCode,
        status: String = "ready",
        performanceId: Long = EVENING_ID,
        performanceAt: String = EVENING_AT.toString(),
    ): String = """
        {
          "token_digest": "${code.digest}",
          "order_id": 4821,
          "performance_id": $performanceId,
          "performance_at": "$performanceAt",
          "holder_name": "Pat Example",
          "seating": "reserved",
          "seats": ["C-4", "C-5"],
          "status": "$status"
        }
    """

    /** A general admission entry: `ticket_count` in place of `seats`. */
    fun generalTicket(code: TicketCode, ticketCount: Int): String = """
        {
          "token_digest": "${code.digest}",
          "order_id": 4822,
          "performance_id": $EVENING_ID,
          "performance_at": "$EVENING_AT",
          "holder_name": "Sam Sample",
          "seating": "general",
          "ticket_count": $ticketCount,
          "status": "ready"
        }
    """

    fun doorList(vararg tickets: String, windowSeconds: Long = 5400, pretendTime: String? = null): OfflineDoorList =
        OfflineDoorList.fromWire(ApiJson.decodeFromString(DoorList.serializer(), doorListJson(*tickets, windowSeconds = windowSeconds, pretendTime = pretendTime)))

    /** The wire JSON; `pretend_time` is present only when [pretendTime] is given, as on the server. */
    fun doorListJson(vararg tickets: String, windowSeconds: Long = 5400, pretendTime: String? = null): String {
        val pretend = pretendTime?.let { "\"pretend_time\": \"$it\"," }.orEmpty()
        return """
            {
              $pretend
              "generated_at": "2026-12-12T17:00:00-06:00",
              "date": "2026-12-12",
              "admission_window_seconds": $windowSeconds,
              "performances": [
                { "id": $MATINEE_ID, "production": "Sample Production", "performance_at": "$MATINEE_AT",
                  "venue": "Main Stage", "counts": { "digital_orders": 10, "admitted": 0 } },
                { "id": $EVENING_ID, "production": "Sample Production", "performance_at": "$EVENING_AT",
                  "venue": "Main Stage", "counts": { "digital_orders": 41, "admitted": 3 } }
              ],
              "tickets": [${tickets.joinToString(",")}]
            }
        """
    }
}
