package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PaymentDirection
import com.example.data.PaymentEntity
import com.example.data.PaymentStatus
import com.example.solana.SolanaConstants
import com.example.ui.SolPayUiState
import com.example.ui.components.PaymentRowCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.QrCodeFrame
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTopStatusStrip
import com.example.ui.components.copyToClipboard
import com.example.ui.components.formatCountdown
import com.example.ui.components.openDevnetExplorer
import com.example.ui.components.shortenAddress
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.ErrorPinkPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurpleDeep
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningViolet
import com.example.vault.SolPayQrPayload

@Composable
fun ActivityScreen(
    state: SolPayUiState,
    onPaymentClick: (String) -> Unit,
    onSyncNow: () -> Unit,
    onDismissBanner: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    val filters = listOf("ALL", PaymentStatus.PENDING, PaymentStatus.RECEIVED, PaymentStatus.CONFIRMED, PaymentStatus.FAILED, PaymentStatus.EXPIRED)

    val filteredPayments = remember(state.payments, selectedFilter) {
        if (selectedFilter == "ALL") state.payments
        else state.payments.filter { it.status == selectedFilter }
    }
    val waitingCount = remember(state.payments) {
        state.payments.count { it.status == PaymentStatus.RECEIVED }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SolPayTopStatusStrip(
                isOnline = state.isOnline,
                isVaultUnlocked = state.isVaultUnlocked
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Text(
                    text = "${state.readyNonceCount} nonces · $waitingCount pending relay",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        item {
            val sync = state.autoSyncStatus
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = DeepVaultCard,
                border = BorderStroke(
                    1.dp,
                    if (sync.isSyncing || sync.isEnabled) SolMintAccent.copy(alpha = 0.45f) else SolLavender.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudSync,
                        contentDescription = "Background auto-sync",
                        tint = if (sync.isEnabled) SolMintAccent else TextMuted
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                sync.isSyncing -> "Syncing ${sync.syncingCount} payment(s)..."
                                sync.isEnabled -> "Auto-Sync On"
                                else -> "Auto-Sync Paused"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (sync.isEnabled) "Relays received payments online" else "Enable in More",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    if (waitingCount > 0 && state.isOnline && !sync.isSyncing) {
                        TextButton(onClick = onSyncNow) {
                            Text("Sync Now", color = SolMintAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            SolPayBannerHost(
                bannerMessage = state.bannerMessage,
                errorMessage = state.errorMessage,
                onDismiss = onDismissBanner
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SolPurpleDeep,
                            selectedLabelColor = TextPrimary,
                            containerColor = DeepVaultCard,
                            labelColor = TextLavender
                        )
                    )
                }
            }
        }

        if (filteredPayments.isEmpty()) {
            item {
                SolPayCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (selectedFilter == "ALL") "No activity yet" else "No $selectedFilter payments",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextLavender
                        )
                    }
                }
            }
        } else {
            items(filteredPayments, key = { it.paymentId }) { payment ->
                PaymentRowCard(
                    payment = payment,
                    nowMs = state.currentTimeMs,
                    onClick = { onPaymentClick(payment.paymentId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun PaymentDetailDialog(
    payment: PaymentEntity,
    isOnline: Boolean,
    nowMs: Long,
    onRelay: (String) -> Unit,
    onRegenerateCode: (String) -> Unit,
    onPayloadCopied: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val canRelay = (payment.status == PaymentStatus.RECEIVED ||
        payment.status == PaymentStatus.PENDING ||
        payment.status == PaymentStatus.FAILED) && payment.signedTxBase64.isNotBlank()
    val isPendingOutgoing = payment.direction == PaymentDirection.OUTGOING &&
        payment.status == PaymentStatus.PENDING &&
        !payment.codeHash.isNullOrBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepVaultCard,
        titleContentColor = TextPrimary,
        textContentColor = TextLavender,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Payment Details",
                    style = MaterialTheme.typography.titleLarge
                )
                PaymentStatusPill(payment.status)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DetailRow("ID", payment.paymentId)
                DetailRow("Amount", "${SolanaConstants.formatSol(payment.amountLamports)} SOL")
                DetailRow("From", shortenAddress(payment.senderAddress))
                DetailRow("To", shortenAddress(payment.receiverAddress))
                payment.nonceAccountAddress?.let {
                    DetailRow("Nonce Account", shortenAddress(it))
                }
                payment.signature?.let {
                    DetailRow("Signature", shortenAddress(it))
                }

                if (!payment.errorMessage.isNullOrBlank()) {
                    Text(
                        text = payment.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorPinkPurple
                    )
                }

                if (isPendingOutgoing) {
                    val payloadJson = SolPayQrPayload(
                        paymentId = payment.paymentId,
                        txBase64 = payment.signedTxBase64,
                        senderAddress = payment.senderAddress,
                        receiverAddress = payment.receiverAddress,
                        amountLamports = payment.amountLamports,
                        nonceAccount = payment.nonceAccountAddress.orEmpty(),
                        codeHash = payment.codeHash.orEmpty(),
                        expiresAtMs = payment.codeExpiresAtMs ?: 0L
                    ).toJsonString()

                    QrCodeFrame(content = payloadJson, sizeDp = 185)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElevatedVaultCard,
                        border = BorderStroke(1.dp, SolLavender.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("5-DIGIT CODE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                text = payment.fiveDigitCode?.toCharArray()?.joinToString("  ") ?: "-----",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = "Expires in ${formatCountdown(payment.codeExpiresAtMs, nowMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningViolet
                            )
                        }
                    }

                    SolPaySecondaryButton(
                        text = "Regenerate 5-Digit Code",
                        icon = Icons.Filled.Refresh,
                        onClick = { onRegenerateCode(payment.paymentId) }
                    )

                    SolPaySecondaryButton(
                        text = "Copy QR Payload",
                        icon = Icons.Filled.ContentCopy,
                        onClick = {
                            copyToClipboard(context, "Sol Pay QR", payloadJson)
                            onPayloadCopied()
                        }
                    )
                }

                if (payment.status == PaymentStatus.CONFIRMED) {
                    Text(
                        text = "Confirmed on Devnet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SolMintAccent
                    )
                    if (!payment.signature.isNullOrBlank()) {
                        SolPayPrimaryButton(
                            text = "Open in Devnet Explorer",
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = { openDevnetExplorer(context, payment.signature) }
                        )
                    }
                } else if (canRelay) {
                    SolPayPrimaryButton(
                        text = if (isOnline) "Submit to Network" else "Connect Online to Submit",
                        icon = Icons.Filled.CloudUpload,
                        enabled = isOnline,
                        onClick = { onRelay(payment.paymentId) },
                        testTag = "detail_relay_button"
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = SolLavender)
            }
        }
    )
}
