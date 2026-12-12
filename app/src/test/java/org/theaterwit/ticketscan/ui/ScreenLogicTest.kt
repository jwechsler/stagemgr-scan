package org.theaterwit.ticketscan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.theaterwit.ticketscan.pairing.PairingState
import org.theaterwit.ticketscan.scan.VerdictKind
import org.theaterwit.ticketscan.store.ScanRecord
import org.theaterwit.ticketscan.store.UploadState
import org.theaterwit.ticketscan.ui.common.DisplayTime
import org.theaterwit.ticketscan.ui.recent.RecentViewModel
import org.theaterwit.ticketscan.ui.recent.UploadLabel
import org.theaterwit.ticketscan.ui.scan.ScanGate
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/** Pure screen rules: navigation, the scan gate, Recent scans labels and display times. */
class ScreenLogicTest {
    private val paired = PairingState.Paired("Lobby phone 1", "https://tickets.example.org")

    // --- Navigator ---

    @Test
    fun `losing the pairing while scanning goes to Pair with the notice`() {
        for (from in listOf(Destination.SCAN, Destination.RECENT)) {
            assertEquals(NavState(Destination.PAIR, showUnpairedNotice = true), Navigator.onPairingChanged(NavState(from), PairingState.NotPaired))
        }
    }

    @Test
    fun `unpairing from Settings goes to Pair without the notice`() {
        assertEquals(NavState(Destination.PAIR), Navigator.onPairingChanged(NavState(Destination.SETTINGS), PairingState.NotPaired))
    }

    @Test
    fun `pairing goes from Pair to the Paired confirmation, clears the notice, then Start scanning opens Scan`() {
        val confirmed = Navigator.onPairingChanged(NavState(Destination.PAIR, true), paired)
        assertEquals(NavState(Destination.PAIRED), confirmed)
        assertEquals(NavState(Destination.SCAN), Navigator.startScanning(confirmed))
    }

    @Test
    fun `an unpaired phone cannot open other screens`() {
        assertEquals(NavState(Destination.PAIR), Navigator.open(NavState(Destination.PAIR), Destination.SETTINGS))
        assertEquals(NavState(Destination.PAIR), Navigator.initial(PairingState.NotPaired))
        assertEquals(NavState(Destination.SCAN), Navigator.initial(paired))
    }

    @Test
    fun `the Paired confirmation stays put while paired, ignores Start scanning elsewhere, and Back leaves the app`() {
        assertEquals(NavState(Destination.PAIRED), Navigator.onPairingChanged(NavState(Destination.PAIRED), paired))
        assertEquals(NavState(Destination.SCAN), Navigator.startScanning(NavState(Destination.SCAN)))
        assertEquals(NavState(Destination.PAIR, true), Navigator.startScanning(NavState(Destination.PAIR, true)))
        assertNull(Navigator.back(NavState(Destination.PAIRED)))
    }

    // --- ScanGate ---

    @Test
    fun `gate refuses while busy and the same text inside the cooldown`() {
        val gate = ScanGate()
        assertTrue(gate.accepts("a", 0))
        assertFalse(gate.started().accepts("b", 0))

        val dismissed = gate.started().dismissed("a", 1_000)
        assertFalse(dismissed.accepts("a", 1_000 + ScanGate.REPEAT_IGNORE_MS - 1))
        assertTrue(dismissed.accepts("a", 1_000 + ScanGate.REPEAT_IGNORE_MS))
        assertTrue(dismissed.accepts("b", 1_000))
    }

    // --- Recent scans labels ---

    private fun record(state: UploadState, serverResult: String? = null, isConflict: Boolean = false, serverMessage: String? = null) =
        ScanRecord(
            clientScanId = "id", scannedAt = Instant.EPOCH, tokenDigest = "d", ticketToken = null,
            verdictKind = VerdictKind.ADMITTED, headline = "Admitted", message = "Admitted", holderName = null,
            seatsLine = null, production = null, wasOffline = true, uploadState = state,
            serverResult = serverResult, serverMessage = serverMessage, isConflict = isConflict,
        )

    @Test
    fun `recent labels follow the upload state and show a disagreement in the server's terms`() {
        assertNull(RecentViewModel.uploadLabel(record(UploadState.NOT_NEEDED)))
        assertEquals(UploadLabel.Waiting, RecentViewModel.uploadLabel(record(UploadState.QUEUED)))
        assertEquals(UploadLabel.Uploaded, RecentViewModel.uploadLabel(record(UploadState.UPLOADED, "admitted")))
        assertEquals(
            UploadLabel.Disagreed("Already admitted"),
            RecentViewModel.uploadLabel(record(UploadState.UPLOADED, "already_admitted", isConflict = true)),
        )
        assertEquals(UploadLabel.Refused("bad"), RecentViewModel.uploadLabel(record(UploadState.REFUSED, serverMessage = "bad")))
    }

    // --- DisplayTime ---

    @Test
    fun `display times are in the phone's zone`() {
        val time = DisplayTime(ZoneId.of("America/Chicago"))

        assertEquals("7:02 PM", time.clock(Instant.parse("2026-12-13T01:02:00Z")))
        assertEquals("Sun Dec 13, 7:30 PM", time.performance(OffsetDateTime.parse("2026-12-14T01:30:00Z")))
    }
}
