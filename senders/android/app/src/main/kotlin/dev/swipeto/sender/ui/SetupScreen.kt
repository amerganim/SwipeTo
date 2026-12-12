package dev.swipeto.sender.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.swipeto.sender.MainViewModel

/**
 * After the walkthrough: what sending from Gallery, YouTube and other apps needs, each grant with
 * its own button. Can be skipped; Settings and the home screen offer it again.
 */
@Composable
fun SetupScreen(engine: MainViewModel, onDone: () -> Unit) {
    val (status, refresh) = rememberSetupStatus(engine)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(12.dp))
                Text("Send from any app", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "SwipeTo works best when it can follow what you watch in Gallery, YouTube and your browser. " +
                        "Turn these on once; you can change them any time in Settings.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                LinearProgressIndicator(
                    progress = { status.done / status.essentials.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
                Text("${status.done} of ${status.essentials.size} ready", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PermissionChecklist(engine, status, refresh)
                Text(
                    "Everything stays on your Wi-Fi. SwipeTo never uploads your videos or photos anywhere.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().testTag("setup-done")) {
                Text(if (status.complete) "Done" else "Continue")
            }
            if (!status.complete) {
                TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
            }
        }
    }
}
