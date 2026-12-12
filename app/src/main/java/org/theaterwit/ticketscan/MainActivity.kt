package org.theaterwit.ticketscan

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.theaterwit.ticketscan.ui.TicketScanApp
import org.theaterwit.ticketscan.ui.theme.TicketScanTheme

/** The app's only screen host; [TicketScanApp] decides what it shows. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light icons on the black background, whatever the phone's own theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as TicketScanApplication).container
        setContent {
            TicketScanTheme {
                TicketScanApp(container)
            }
        }
    }
}
