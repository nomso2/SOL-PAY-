package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PaymentStatus
import com.example.solana.SolanaConstants
import com.example.solana.SolanaPublicKey
import com.example.ui.SolPayUiState
import com.example.ui.components.AuthGateDialog
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.QrCodeFrame
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.copyToClipboard
import com.example.ui.components.formatCountdown
import com.example.ui.components.shortenAddress
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.ErrorContainerPlum
import com.example.ui.theme.ErrorPinkPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurpleDeep
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningViolet
import com.example.vault.SolPayQrPayload

@Composable
fun SendScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onOpenNonces: () -> Unit,
    onVerifyPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onVerifyBiometric: (() -> Unit, (String) -> Unit) -> Unit,
    onConfirmOfflineSign: (receiverAddress: String, amountSol: Double, nonceAddress: String) -> Unit,
    onRegenerateCode: (paymentId: String) -> Unit,
    onPayloadCopied: () -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val profile = state.profile ?: return

    var receiverAddress by remember { mutableStateOf(state.savedAddresses.firstOrNull()?.address.orEmpty()) }
    var amountText by remember { mutableStateOf("") }
    var showAuthGate by remember { mutableStateOf(false) }
    var isAuthenticatedForConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toDoubleOrNull()
    val validAddress = SolanaPublicKey.isValid(receiverAddress)
    val validAmount = parsedAmount != null && parsedAmount > 0.0
    val nextNonce = state.nextReadyNonce

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Send SOL",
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
                errorMessage = localError ?: state.errorMessage,
                onDismiss = {
                    localError = null
                    onDismissBanner()
                }
            )

            val activePayment = state.activeSendPayment
            if (activePayment != null) {
                // STEP 6: Display Sender QR + Unique 5-Digit Code + 15-min Countdown
                val qrPayload = SolPayQrPayload(
                    paymentId = activePayment.paymentId,
                    txBase64 = activePayment.signedTxBase64,
                    senderAddress = activePayment.senderAddress,
                    receiverAddress = activePayment.receiverAddress,
                    amountLamports = activePayment.amountLamports,
                    nonceAccount = activePayment.nonceAccountAddress.orEmpty(),
                    codeHash = activePayment.codeHash.orEmpty(),
                    expiresAtMs = activePayment.codeExpiresAtMs ?: 0L
                ).toJsonString()

                val isPending = activePayment.status == PaymentStatus.PENDING
                val countdown = formatCountdown(activePayment.codeExpiresAtMs, state.currentTimeMs)

                SolPayCard(highlighted = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Offline Payment Ready",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            PaymentStatusPill(activePayment.status)
                        }

                        QrCodeFrame(content = qrPayload, sizeDp = 230)

                        // Prominent Single-Use 5-Digit Code Card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ElevatedVaultCard,
                            border = BorderStroke(1.2.dp, SolLavender.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "SINGLE-USE 5-DIGIT CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = activePayment.fiveDigitCode?.toCharArray()?.joinToString("  ") ?: "-----",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                    letterSpacing = 4.sp,
                                    color = TextPrimary,
                                    modifier = Modifier.testTag("sender_five_digit_code")
                                )
                                Text(
                                    text = if (isPending) "Expires in $countdown" else "Code no longer active",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPending) WarningViolet else ErrorPinkPurple
                                )
                            }
                        }

                        Text(
                            text = "Share QR and 5-digit code with receiver.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextLavender,
                            textAlign = TextAlign.Center
                        )

                        DetailRow("Amount", "${SolanaConstants.formatSol(activePayment.amountLamports)} SOL")
                        DetailRow("Receiver", shortenAddress(activePayment.receiverAddress))
                        DetailRow("Nonce Used", shortenAddress(activePayment.nonceAccountAddress.orEmpty()))

                        if (isPending) {
                            SolPaySecondaryButton(
                                text = "Regenerate 5-Digit Code",
                                icon = Icons.Filled.Refresh,
                                onClick = { onRegenerateCode(activePayment.paymentId) },
                                testTag = "regenerate_code_button"
                            )
                        }

                        SolPaySecondaryButton(
                            text = "Copy QR Payload (Single-Device Demo)",
                            icon = Icons.Filled.ContentCopy,
                            onClick = {
                                copyToClipboard(context, "Sol Pay Offline QR", qrPayload)
                                onPayloadCopied()
                            },
                            testTag = "copy_qr_payload_button"
                        )

                        SolPayPrimaryButton(
                            text = "Done",
                            onClick = onBack,
                            testTag = "send_done_button"
                        )
                    }
                }
            } else if (isAuthenticatedForConfirm && parsedAmount != null && nextNonce != null) {
                // STEP 3: Confirmation screen (only shown AFTER auth succeeds)
                SolPayCard(highlighted = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WifiOff,
                                contentDescription = null,
                                tint = SolMintAccent
                            )
                            Text(
                                text = "Confirm Offline Payment",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                        }

                        DetailRow("Receiver", shortenAddress(receiverAddress.trim()))
                        DetailRow("Amount", "${String.format("%.4f", parsedAmount)} SOL")
                        DetailRow("Fee Estimate", "0.000005 SOL")
                        DetailRow("Nonce Account", shortenAddress(nextNonce.address))
                        DetailRow("Remaining Nonces After", "${(state.readyNonceCount - 1).coerceAtLeast(0)} READY")

                        Spacer(modifier = Modifier.height(6.dp))

                        SolPayPrimaryButton(
                            text = "Confirm & Sign Offline",
                            icon = Icons.Filled.Bolt,
                            onClick = {
                                onConfirmOfflineSign(receiverAddress.trim(), parsedAmount, nextNonce.address)
                                isAuthenticatedForConfirm = false
                            },
                            testTag = "send_confirm_sign_button"
                        )
                        SolPaySecondaryButton(
                            text = "Edit Payment",
                            onClick = { isAuthenticatedForConfirm = false }
                        )
                    }
                }
            } else {
                // STEP 1: Enter Receiver + Amount + Nonce Readiness Check
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (nextNonce != null) ElevatedVaultCard else ErrorContainerPlum,
                    border = BorderStroke(
                        1.dp,
                        if (nextNonce != null) SolMintAccent.copy(alpha = 0.5f) else ErrorPinkPurple
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (nextNonce != null) {
                                    "${state.readyNonceCount} Nonces Ready"
                                } else {
                                    "No Nonces Ready"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (nextNonce != null) SolMintAccent else ErrorPinkPurple
                            )
                            if (nextNonce == null) {
                                Text(
                                    text = "Create nonce accounts online first.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextLavender
                                )
                            }
                        }
                    }
                }

                if (nextNonce == null) {
                    SolPayPrimaryButton(
                        text = "Manage Durable Nonce Accounts",
                        icon = Icons.Filled.Bolt,
                        onClick = onOpenNonces,
                        testTag = "send_open_nonces_button"
                    )
                }

                SolPayCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Payment Details",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )

                        if (state.savedAddresses.isNotEmpty()) {
                            Text(
                                text = "Choose Saved Recipient",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.savedAddresses.forEach { saved ->
                                    val selected = receiverAddress.trim() == saved.address
                                    FilterChip(
                                        selected = selected,
                                        onClick = { receiverAddress = saved.address },
                                        label = { Text(saved.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = SolPurpleDeep,
                                            selectedLabelColor = TextPrimary,
                                            containerColor = ElevatedVaultCard,
                                            labelColor = TextLavender
                                        )
                                    )
                                }
                            }
                        }

                        SolPayTextField(
                            value = receiverAddress,
                            onValueChange = {
                                receiverAddress = it
                                localError = null
                            },
                            label = "Receiver Solana Address",
                            placeholder = "Enter valid Base58 PublicKey",
                            isError = receiverAddress.isNotBlank() && !validAddress,
                            supportingText = if (receiverAddress.isNotBlank() && !validAddress) {
                                "Invalid Solana address"
                            } else null,
                            testTag = "send_receiver_input"
                        )

                        SolPayTextField(
                            value = amountText,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,6}$"))) {
                                    amountText = input
                                    localError = null
                                }
                            },
                            label = "Amount (SOL)",
                            placeholder = "0.05",
                            keyboardType = KeyboardType.Decimal,
                            testTag = "send_amount_input"
                        )

                        SolPayPrimaryButton(
                            text = "Continue",
                            icon = Icons.Filled.Lock,
                            enabled = nextNonce != null && validAddress && validAmount,
                            onClick = { showAuthGate = true },
                            testTag = "send_authenticate_button"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAuthGate) {
        AuthGateDialog(
            title = "Confirm Identity",
            subtitle = "Verify to generate payment QR.",
            biometricEnabled = profile.biometricEnabled,
            onVerifyPassword = onVerifyPassword,
            onVerifyBiometric = onVerifyBiometric,
            onAuthenticated = {
                showAuthGate = false
                isAuthenticatedForConfirm = true
            },
            onDismiss = { showAuthGate = false }
        )
    }
}
