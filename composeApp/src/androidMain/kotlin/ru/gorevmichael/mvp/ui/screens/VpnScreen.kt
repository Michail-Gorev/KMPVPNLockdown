package ru.gorevmichael.mvp.ui.screens

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.gorevmichael.mvp.vpn.AutonomousVpnService
import ru.gorevmichael.mvp.ui.components.StatusBlock
import ru.gorevmichael.mvp.vpn.VpnController

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun VpnScreen(
    controller: VpnController,
    onRequestVpnPermission: () -> Unit,
    onCustomVpnConfig: (AutonomousVpnService.Companion.VpnConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    val status by controller.status.collectAsState()

    var serverAddress by remember { mutableStateOf("58.152.29.42") }
    var serverPort by remember { mutableStateOf("53") }

    Surface(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text("Автономный VPN", style = MaterialTheme.typography.headlineMedium)

            StatusBlock(status)

            Spacer(Modifier.height(8.dp))

            // Поля для кастомных настроек VPN
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Настройки VPN сервера", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = serverAddress,
                        onValueChange = { serverAddress = it },
                        label = { Text("Адрес сервера") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = serverPort,
                        onValueChange = { serverPort = it },
                        label = { Text("Порт") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = {
                    onRequestVpnPermission()
                    val config = AutonomousVpnService.Companion.VpnConfig(
                        serverAddress = serverAddress,
                        serverPort = serverPort.toIntOrNull() ?: 53,
                        blockAll = false
                    )
                    onCustomVpnConfig(config)
                    scope.launch { controller.connect(config) }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Connect (Кастомный сервер)")
            }

            Button(
                onClick = {
                    onRequestVpnPermission()
                    val config = AutonomousVpnService.Companion.VpnConfig(
                        serverAddress = serverAddress,
                        serverPort = serverPort.toIntOrNull() ?: 53,
                        blockAll = true
                    )
                    onCustomVpnConfig(config)
                    scope.launch { controller.enableBlocking(config) }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Полная блокировка трафика")
            }

            Button(
                onClick = {
                    scope.launch { controller.disconnect() }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Disconnect")
            }

            OutlinedButton(
                onClick = {
                    controller.openSystemVpnSettings()
                    controller.updateSystemVpnStatus()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Настройки Always-On VPN")
            }

            // Кнопка обновления статуса
            OutlinedButton(
                onClick = { controller.updateSystemVpnStatus() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Обновить статус")
            }
        }
    }
}