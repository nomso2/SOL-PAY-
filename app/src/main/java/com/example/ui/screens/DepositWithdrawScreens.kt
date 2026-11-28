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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.solana.SolanaConstants
import com.example.solana.SolanaPublicKey
import com.example.ui.SolPayUiState
import com.example.ui.components.AuthGateDialog
import com.example.ui.components.CopyableAddressBox
import com.example.ui.components.QrCodeFrame
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.openDevnetExplorer
import com.example.ui.components.openSolanaWebFaucet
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
import com.example.ui.theme.VoidBlack

@Composable
fun DepositScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onRequestAirdrop: () -> Unit,
    onRefreshBalance: () -> Unit,
    onAddressCopied: () -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val profile = state.profile ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Deposit SOL",
            isOnline = state.isOnline,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SolPayBannerHost(
                bannerMessage = state.bannerMessage,
                errorMessage = state.errorMessage,
                onDismiss = onDismissBanner
            )

            SolPayCard(highlighted = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Vault QR (Devnet)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    QrCodeFrame(content = profile.publicKey, sizeDp = 210)
                    CopyableAddressBox(
                        label = "VAULT ADDRESS",
                        address = profile.publicKey,
                        onCopied = onAddressCopied
                    )
                }
            }

            SolPayCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Devnet Faucet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    SolPayPrimaryButton(
                        text = if (state.isOnline) "Get Devnet SOL (faucet.solana.com)" else "Go Online to Fund",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        enabled = state.isOnline,
                        onClick = {
                            openSolanaWebFaucet(context, profile.publicKey)
                            onAddressCopied()
                        },
                        testTag = "deposit_web_faucet_button"
                    )
                    CopyableAddressBox(
                        label = "SOLANA CLI (2 SOL)",
                        address = "solana airdrop 2 ${profile.publicKey} --url devnet",
                        onCopied = onAddressCopied
                    )
                    SolPaySecondaryButton(
                        text = "Try Direct RPC Airdrop (2 SOL)",
                        icon = Icons.Filled.Bolt,
                        enabled = state.isOnline,
                        onClick = onRequestAirdrop,
                        testTag = "deposit_faucet_button"
                    )
                    SolPaySecondaryButton(
                        text = "Refresh Balance (${SolanaConstants.formatSol(profile.cachedBalanceLamports)} SOL)",
                        icon = Icons.Filled.Refresh,
                        enabled = state.isOnline,
                        onClick = onRefreshBalance,
                        testTag = "deposit_refresh_button"
                    )
                }
            }

            Text(
                text = "Deposits appear after refreshing online.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun WithdrawScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onVerifyPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onVerifyBiometric: (() -> Unit, (String) -> Unit) -> Unit,
    onConfirmWithdraw: (destinationAddress: String, amountSol: Double) -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val profile = state.profile ?: return

    var destination by remember { mutableStateOf(state.savedAddresses.firstOrNull()?.address.orEmpty()) }
    var amountText by remember { mutableStateOf("") }
    var showAuthGate by remember { mutableStateOf(false) }
    var isConfirmedStep by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toDoubleOrNull()
    val validAddress = SolanaPublicKey.isValid(destination)
    val validAmount = parsedAmount != null && parsedAmount > 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Withdraw SOL",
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

            if (!state.isOnline) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ErrorContainerPlum,
                    border = BorderStroke(1.dp, ErrorPinkPurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Online connection required. Use Send for offline transfers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorPinkPurple,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            val completed = state.lastWithdrawPayment
            if (completed != null && !completed.signature.isNullOrBlank()) {
                SolPayCard(highlighted = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Confirmed",
                                tint = SolMintAccent
                            )
                            Text(
                                text = "Confirmed on Devnet",
                                style = MaterialTheme.typography.titleMedium,
                                color = SolMintAccent
                            )
                        }
                        DetailRow("Amount", "${SolanaConstants.formatSol(completed.amountLamports)} SOL")
                        DetailRow("Destination", shortenAddress(completed.receiverAddress))
                        DetailRow("Signature", shortenAddress(completed.signature))

                        SolPayPrimaryButton(
                            text = "View on Devnet Explorer",
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = { openDevnetExplorer(context, completed.signature) },
                            testTag = "withdraw_explorer_button"
                        )
                        SolPaySecondaryButton(
                            text = "Done",
                            onClick = onBack
                        )
                    }
                }
            } else if (isConfirmedStep && parsedAmount != null) {
                SolPayCard(highlighted = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Confirm Withdrawal",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        DetailRow("Destination", shortenAddress(destination.trim()))
                        DetailRow("Amount", "${String.format("%.4f", parsedAmount)} SOL")
                        DetailRow("Fee Estimate", "0.000005 SOL")
                        DetailRow("Network", "Solana Devnet")

                        Spacer(modifier = Modifier.height(4.dp))
                        SolPayPrimaryButton(
                            text = "Confirm",
                            icon = Icons.Filled.Send,
                            enabled = state.isOnline,
                            onClick = {
                                onConfirmWithdraw(destination.trim(), parsedAmount)
                                isConfirmedStep = false
                            },
                            testTag = "withdraw_confirm_button"
                        )
                        SolPaySecondaryButton(
                            text = "Edit",
                            onClick = { isConfirmedStep = false }
                        )
                    }
                }
            } else {
                SolPayCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Available: ${SolanaConstants.formatSol(profile.cachedBalanceLamports)} SOL",
                            style = MaterialTheme.typography.labelMedium,
                            color = SolLavender
                        )

                        if (state.savedAddresses.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.savedAddresses.forEach { saved ->
                                    val selected = destination.trim() == saved.address
                                    FilterChip(
                                        selected = selected,
                                        onClick = { destination = saved.address },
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
                            value = destination,
                            onValueChange = {
                                destination = it
                                localError = null
                            },
                            label = "Destination Address",
                            placeholder = "Solana address",
                            isError = destination.isNotBlank() && !validAddress,
                            supportingText = if (destination.isNotBlank() && !validAddress) {
                                "Invalid Solana address"
                            } else null,
                            testTag = "withdraw_address_input"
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
                            testTag = "withdraw_amount_input"
                        )

                        SolPayPrimaryButton(
                            text = "Authenticate & Review",
                            icon = Icons.Filled.Lock,
                            enabled = state.isOnline && validAddress && validAmount,
                            onClick = {
                                val lamports = SolanaConstants.solToLamports(parsedAmount!!)
                                if (lamports + SolanaConstants.ESTIMATED_FEE_LAMPORTS > profile.cachedBalanceLamports) {
                                    localError = "Insufficient Devnet SOL balance."
                                    return@SolPayPrimaryButton
                                }
                                showAuthGate = true
                            },
                            testTag = "withdraw_continue_button"
                        )
                    }
                }
            }
        }
    }

    if (showAuthGate) {
        AuthGateDialog(
            title = "Authorize Withdrawal",
            subtitle = "Verify identity before signing.",
            biometricEnabled = profile.biometricEnabled,
            onVerifyPassword = onVerifyPassword,
            onVerifyBiometric = onVerifyBiometric,
            onAuthenticated = {
                showAuthGate = false
                isConfirmedStep = true
            },
            onDismiss = { showAuthGate = false }
        )
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
    }
}
