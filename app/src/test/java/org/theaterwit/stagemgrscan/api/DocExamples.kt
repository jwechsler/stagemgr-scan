package org.theaterwit.stagemgrscan.api

/**
 * Example bodies copied verbatim from the server contract,
 * stagemgr `docs/manual/developer/scanner-api.md`. Tests check the app against these,
 * so when the contract changes, update them from the document, not from the app.
 */
object DocExamples {
    const val DEVICE_TOKEN = "EXAMPLE-device-token-not-a-real-one-000000"
    const val PAIRING_TOKEN = "EXAMPLEpair0"
    const val TICKET_TOKEN = "EXAMPLEticketTOKENnotREAL0000000"
    const val OTHER_TICKET_TOKEN = "EXAMPLEotherTOKENnotREAL00000000"
    const val TICKET_URL = "https://tickets.example.org/tickets/t/EXAMPLEticketTOKENnotREAL0000000"
    const val SERVER = "https://tickets.example.org/tickets/api/scanner/v1"
    const val CLIENT_SCAN_ID = "4f1c2a9e-0d7b-4e43-9a52-6b1f0c3d2e11"
    const val OTHER_CLIENT_SCAN_ID = "9b0e7d55-3c1a-4f7e-8d26-1a2b3c4d5e6f"
    const val SCANNED_AT = "2026-12-12T19:12:05-06:00"

    const val UNAUTHORIZED = """
{ "error": "unauthorized", "message": "This scanner is not paired or has been revoked." }
"""

    const val PAIRING_QR = """
{
  "v": 1,
  "server": "https://tickets.example.org/tickets/api/scanner/v1",
  "pairing_token": "EXAMPLEpair0"
}
"""

    const val PAIRING_REQUEST = """
{ "pairing_token": "EXAMPLEpair0" }
"""

    const val PAIRING_CREATED = """
{
  "device_token": "EXAMPLE-device-token-not-a-real-one-000000",
  "device": { "id": 7, "name": "Lobby phone 1" },
  "server_time": "2026-12-12T18:02:11-06:00"
}
"""

    /** The device is assigned to a venue. */
    const val PAIRING_CREATED_FOR_VENUE = """
{
  "device_token": "EXAMPLE-device-token-not-a-real-one-000000",
  "device": { "id": 7, "name": "Lobby phone 1", "venue": "Studio Two" },
  "server_time": "2026-12-12T18:02:11-06:00"
}
"""

    const val PAIRING_FAILED = """
{ "error": "pairing_failed", "message": "This pairing code is not valid. Ask an administrator for a new one." }
"""

    const val STATUS = """
{
  "device": { "id": 7, "name": "Lobby phone 1" },
  "server_time": "2026-12-12T18:02:40-06:00",
  "api_version": 1
}
"""

    /** The device is assigned to a venue. */
    const val STATUS_FOR_VENUE = """
{
  "device": { "id": 7, "name": "Lobby phone 1", "venue": "Studio Two" },
  "server_time": "2026-12-12T18:02:40-06:00",
  "api_version": 1
}
"""

    /** The device covers all venues. */
    const val STATUS_ALL_VENUES = """
{
  "device": { "id": 7, "name": "Lobby phone 1", "venue": null },
  "server_time": "2026-12-12T18:02:40-06:00",
  "api_version": 1
}
"""

    const val SCAN_REQUEST = """
{
  "ticket_token": "https://tickets.example.org/tickets/t/EXAMPLEticketTOKENnotREAL0000000",
  "client_scan_id": "4f1c2a9e-0d7b-4e43-9a52-6b1f0c3d2e11",
  "scanned_at": "2026-12-12T19:12:05-06:00"
}
"""

    const val ADMITTED_RESERVED = """
{
  "result": "admitted",
  "message": "Admitted",
  "order_id": 4821,
  "holder_name": "Pat Example",
  "seating": "reserved",
  "seats": ["C-4", "C-5"],
  "production": "Sample Production",
  "performance_at": "2026-12-12T19:30:00-06:00"
}
"""

    const val WRONG_PERFORMANCE_GENERAL = """
{
  "result": "wrong_performance",
  "message": "Ticket is for another performance: 12/13/2026 at 7:30PM",
  "order_id": 4822,
  "holder_name": "Sam Sample",
  "seating": "general",
  "ticket_count": 2,
  "production": "Sample Production",
  "performance_at": "2026-12-13T19:30:00-06:00"
}
"""

    /** A ticket for another venue, scanned by a device assigned to a venue. */
    const val WRONG_PERFORMANCE_OTHER_VENUE = """
{
  "result": "wrong_performance",
  "message": "Ticket is for another venue: Studio Two, 12/13/2026 at 7:30PM",
  "order_id": 4822,
  "holder_name": "Sam Sample",
  "seating": "general",
  "ticket_count": 2,
  "production": "Sample Production",
  "performance_at": "2026-12-13T19:30:00-06:00"
}
"""

    const val ALREADY_ADMITTED = """
{
  "result": "already_admitted",
  "message": "Already admitted",
  "order_id": 4821,
  "holder_name": "Pat Example",
  "seating": "reserved",
  "seats": ["C-4", "C-5"],
  "production": "Sample Production",
  "performance_at": "2026-12-12T19:30:00-06:00",
  "first_admitted_at": "2026-12-12T19:12:05-06:00",
  "first_admitted_via": "digital",
  "first_admitted_by": "Lobby phone 1"
}
"""

    const val NOT_VALID = """
{ "result": "not_valid", "message": "Not a valid ticket", "order_id": null }
"""

    const val BATCH_REQUEST = """
{
  "scans": [
    {
      "ticket_token": "EXAMPLEticketTOKENnotREAL0000000",
      "client_scan_id": "4f1c2a9e-0d7b-4e43-9a52-6b1f0c3d2e11",
      "scanned_at": "2026-12-12T19:12:05-06:00"
    },
    {
      "ticket_token": "EXAMPLEotherTOKENnotREAL00000000",
      "client_scan_id": "9b0e7d55-3c1a-4f7e-8d26-1a2b3c4d5e6f"
    }
  ]
}
"""

    const val BATCH_RESPONSE = """
{
  "results": [
    {
      "client_scan_id": "4f1c2a9e-0d7b-4e43-9a52-6b1f0c3d2e11",
      "result": "admitted",
      "message": "Admitted",
      "order_id": 4821,
      "holder_name": "Pat Example",
      "seating": "reserved",
      "seats": ["C-4", "C-5"],
      "production": "Sample Production",
      "performance_at": "2026-12-12T19:30:00-06:00"
    },
    {
      "client_scan_id": "9b0e7d55-3c1a-4f7e-8d26-1a2b3c4d5e6f",
      "error": "invalid",
      "message": "scanned_at is missing."
    }
  ]
}
"""

    const val DOOR_LIST = """
{
  "generated_at": "2026-12-12T17:00:00-06:00",
  "date": "2026-12-12",
  "admission_window_seconds": 5400,
  "performances": [
    {
      "id": 912,
      "production": "Sample Production",
      "performance_at": "2026-12-12T19:30:00-06:00",
      "venue": "Main Stage",
      "counts": { "digital_orders": 41, "admitted": 3 }
    }
  ],
  "tickets": [
    {
      "token_digest": "3b1f…e9a0",
      "order_id": 4821,
      "performance_id": 912,
      "performance_at": "2026-12-12T19:30:00-06:00",
      "holder_name": "Pat Example",
      "seating": "reserved",
      "seats": ["C-4", "C-5"],
      "status": "ready"
    }
  ]
}
"""

    /** The door list of a device assigned to a venue: only that venue's performances and tickets. */
    const val DOOR_LIST_FOR_VENUE = """
{
  "generated_at": "2026-12-12T17:00:00-06:00",
  "date": "2026-12-12",
  "admission_window_seconds": 5400,
  "venue": "Studio Two",
  "performances": [
    {
      "id": 913,
      "production": "Sample Production",
      "performance_at": "2026-12-12T19:30:00-06:00",
      "venue": "Studio Two",
      "counts": { "digital_orders": 12, "admitted": 0 }
    }
  ],
  "tickets": [
    {
      "token_digest": "7c2d…41b8",
      "order_id": 4830,
      "performance_id": 913,
      "performance_at": "2026-12-12T19:30:00-06:00",
      "holder_name": "Sam Sample",
      "seating": "general",
      "ticket_count": 2,
      "status": "ready"
    }
  ]
}
"""

    const val INVALID = """
{ "error": "invalid", "message": "ticket_token is missing." }
"""

    const val RATE_LIMITED = """
{ "error": "rate_limited", "message": "Too many requests. Wait a moment and try again." }
"""
}
