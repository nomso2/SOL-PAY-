package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PaymentStatus
import com.example.solana.SolanaConstants
import com.example.ui.SolPayUiState
import com.example.ui.components.OfflineQrScannerBox
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.formatCountdown
import com.example.ui.components.openDevnetExplorer
import com.example.ui.components.shortenAddress
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningViolet

@Composable
fun ReceiveScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onQrDetected: (String) -> Unit,
    onClearScanned: () -> Unit,
    onUnlockWithCode: (String) -> Unit,
    onRelayPayment: (String) -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var fiveDigitCode by remember(state.scannedQrPayload?.paymentId) { mutableStateOf("") }
    var manualPayload by remember { mutableStateOf("") }
    var showPasteFallback by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Receive SOL",
            subtitle = null,
            isOnline = state.isOnline,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SolPayBannerHost(
                bannerMessage = state.bannerMessage,
                errorMessage = state.errorMessage,
                onDismiss = onDismissBanner
            )

            val accepted = state.lastReceivedPayment
            val scanned = state.scannedQrPayload

            when {
                accepted != null -> {
                    // Accepted Offline Payment (RECEIVED - WAITING TO RELAY or CONFIRMED)
                    val isConfirmed = accepted.status == PaymentStatus.CONFIRMED
                    SolPayCard(highlighted = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isConfirmed) SolMintAccent else SolLavender
                                    )
                                    Text(
                                        text = if (isConfirmed) "Confirmed on Devnet" else "Accepted Offline",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                }
                                PaymentStatusPill(accepted.status)
                            }

                            if (!isConfirmed) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = ElevatedVaultCard,
                                    border = BorderStroke(1.dp, SolLavender.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Waiting to relay on Devnet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextLavender,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            DetailRow("Amount", "${SolanaConstants.formatSol(accepted.amountLamports)} SOL")
                            DetailRow("From", shortenAddress(accepted.senderAddress))
                            DetailRow("To", shortenAddress(accepted.receiverAddress))
                            accepted.nonceAccountAddress?.let {
                                DetailRow("Durable Nonce", shortenAddress(it))
                            }
                            accepted.signature?.let {
                                DetailRow("Signature", shortenAddress(it))
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (!isConfirmed) {
                                SolPayPrimaryButton(
                                    text = if (state.isOnline) "Submit to Network (Relay)" else "Waiting for Internet to Relay",
                                    icon = Icons.Filled.CloudUpload,
                                    enabled = state.isOnline,
                                    onClick = { onRelayPayment(accepted.paymentId) },
                                    testTag = "receive_relay_button"
                                )
                            } else if (!accepted.signature.isNullOrBlank()) {
                                SolPayPrimaryButton(
                                    text = "View on Solana Devnet Explorer",
                                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                                    onClick = { openDevnetExplorer(context, accepted.signature) },
                                    testTag = "receive_explorer_button"
                                )
                            }

                            SolPaySecondaryButton(
                                text = "Scan Another Payment",
                                icon = Icons.Filled.QrCodeScanner,
                                onClick = onClearScanned
                            )
                        }
                    }
                }

                scanned != null -> {
                    // Option B: 5-Digit Single-Use Code Unlock Step (No password/fingerprint required for receiver!)
                    SolPayCard(highlighted = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Enter 5-Digit Code",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )

                            DetailRow("Amount", "${SolanaConstants.formatSol(scanned.amountLamports)} SOL")
                            DetailRow("From", shortenAddress(scanned.senderAddress))
                            DetailRow("To", shortenAddress(scanned.receiverAddress))
                            DetailRow("Nonce Account", shortenAddress(scanned.nonceAccount))
                            DetailRow("Code Expires In", formatCountdown(scanned.expiresAtMs, state.currentTimeMs))

                            SolPayTextField(
                                value = fiveDigitCode,
                                onValueChange = { input ->
                                    val digits = input.filter { it.isDigit() }.take(5)
                                    fiveDigitCode = digits
                                },
                                label = "5-Digit Code",
                                placeholder = "e.g. 48291",
                                keyboardType = KeyboardType.Number,
                                testTag = "receive_five_digit_code_input"
                            )

                            SolPayPrimaryButton(
                                text = "Unlock & Accept Payment",
                                icon = Icons.Filled.Key,
                                enabled = fiveDigitCode.length == 5,
                                onClick = { onUnlockWithCode(fiveDigitCode) },
                                testTag = "receive_unlock_button"
                            )

                            SolPaySecondaryButton(
                                text = "Cancel & Scan Again",
                                onClick = onClearScanned
                            )
                        }
                    }
                }

                else -> {
                    // Option A: Live Offline CameraX QR Scanner + Paste Payload Fallback
                    OfflineQrScannerBox(
                        onQrScanned = { text -> onQrDetected(text) }
                    )

                    SolPayCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Paste QR Payload",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (showPasteFallback) "OPEN" else "OPTIONAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningViolet,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (!showPasteFallback) {
                                SolPaySecondaryButton(
                                    text = "Paste QR Payload from Clipboard",
                                    icon = Icons.Filled.ContentPaste,
                                    onClick = {
                                        val clip = clipboard.getText()?.text.orEmpty()
                                        if (clip.isNotBlank()) {
                                            manualPayload = clip
                                            onQrDetected(clip)
                                        } else {
                                            showPasteFallback = true
                                        }
                                    },
                                    testTag = "receive_paste_clipboard_button"
                                )
                            } else {
                                SolPayTextField(
                                    value = manualPayload,
                                    onValueChange = { manualPayload = it },
                                    label = "Sol Pay QR Payload JSON",
                                    placeholder = "{\"v\":1,\"app\":\"solpay-devnet\",...}",
                                    singleLine = false,
                                    testTag = "receive_manual_payload_input"
                                )
                                SolPayPrimaryButton(
                                    text = "Load Payment & Enter 5-Digit Code",
                                    enabled = manualPayload.isNotBlank(),
                                    onClick = { onQrDetected(manualPayload) },
                                    testTag = "receive_load_payload_button"
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
