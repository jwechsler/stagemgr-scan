package org.theaterwit.stagemgrscan.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Minimum height of every button: easy to hit with a thumb in the dark. */
private val BUTTON_MIN_HEIGHT = 64.dp

/** A full-width, tall button with large text. [isProminent] false gives the outlined form. */
@Composable
fun BigButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    isProminent: Boolean = true,
) {
    val sized = modifier.fillMaxWidth().heightIn(min = BUTTON_MIN_HEIGHT)
    val text: @Composable () -> Unit = {
        Text(text = label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
    if (isProminent) {
        Button(onClick = onClick, modifier = sized, enabled = isEnabled) { text() }
    } else {
        OutlinedButton(onClick = onClick, modifier = sized, enabled = isEnabled) { text() }
    }
}
