package ru.gorevmichael.mvp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import ru.gorevmichael.mvp.vpn.models.VpnStatus


@Composable
fun StatusBlock(status: VpnStatus) {

    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {

        StatusRow("Connected", status.isConnected)
        StatusRow("Blocking mode", status.isBlockingMode)
        StatusRow("Always On", status.isAlwaysOn)
        StatusRow("Lockdown Enabled", status.isLockdownEnabled)
    }
}

@Composable
fun StatusRow(label: String, value: Boolean) {

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label)

        Text(
            text = if (value) "YES" else "NO",
            color = if (value)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.error
        )
    }
}
