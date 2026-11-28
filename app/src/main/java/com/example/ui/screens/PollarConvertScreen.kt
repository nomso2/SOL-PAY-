package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.solana.SolanaConstants
import com.example.ui.SolPayUiState
import com.example.ui.components.AuthGateDialog
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SubScreenHeader
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurple
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VoidBlack

data class FiatCurrency(
    val code: String,
    val symbol: String,
    val name: String,
    val ratePerSol: Double
)

val SUPPORTED_FIAT_CURRENCIES = listOf(
    FiatCurrency("USD", "$", "US Dollar", 145.50),
    FiatCurrency("NGN", "₦", "Nigerian Naira", 218250.0),
    FiatCurrency("EUR", "€", "Euro", 138.20),
    FiatCurrency("GBP", "£", "British Pound", 116.40),
    FiatCurrency("KES", "KSh", "Kenyan Shilling", 18915.0),
    FiatCurrency("ZAR", "R", "South African Rand", 2675.0),
    FiatCurrency("GHS", "GH₵", "Ghanaian Cedi", 2328.0)
)

@Composable
fun PollarConvertScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onVerifyPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onVerifyBiometric: (() -> Unit, (String) -> Unit) -> Unit,
    onShowBanner: (String) -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val profile = state.profile ?: return

    var amountSolInput by remember { mutableStateOf("0.5") }
    var selectedFiat by remember { mutableStateOf(SUPPORTED_FIAT_CURRENCIES[0]) }
    var payoutMethod by remember { mutableStateOf("Bank Account") } // Bank Account or Mobile Money
    var recipientAccount by remember { mutableStateOf("") }
    var recipientName by remember { mutableStateOf(profile.fullName) }

    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showUnlockDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val solAmount = amountSolInput.toDoubleOrNull() ?: 0.0
    val fiatPayout = solAmount * selectedFiat.ratePerSol

    fun executeConversion() {
        if (solAmount <= 0.0) {
            localError = "Enter a valid SOL amount to convert."
            return
        }
        val balanceSol = profile.cachedBalanceLamports.toDouble() / 1_000_000_000.0
        if (solAmount > balanceSol) {
            localError = "Insufficient balance for conversion."
            return
        }
        if (recipientAccount.isBlank()) {
            localError = "Enter recipient ${payoutMethod.lowercase()} details."
            return
        }
        showConfirmDialog = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Pollar Converter",
            subtitle = "Stablecoin to Local Currency Fiat Off-Ramp",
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

            // Info Card
            SolPayCard(highlighted = true) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SolPurple.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CurrencyExchange,
                            contentDescription = null,
                            tint = SolLavender
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pollar Instant Off-Ramp",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Convert SOL/USDC to local bank or mobile money instantly at zero spread.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextLavender
                        )
                    }
                }
            }

            // Conversion Box Card
            SolPayCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "You Send (SOL / Stablecoin)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SolPayTextField(
                            value = amountSolInput,
                            onValueChange = {
                                amountSolInput = it
                                localError = null
                            },
                            label = "Amount in SOL",
                            placeholder = "0.5",
                            modifier = Modifier.weight(1f),
                            testTag = "pollar_amount_input"
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ElevatedVaultCard,
                            border = BorderStroke(1.dp, VaultBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("SOL", style = MaterialTheme.typography.titleMedium, color = SolMintAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = "Wallet Balance: ${SolanaConstants.formatSol(profile.cachedBalanceLamports)} SOL",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ElevatedVaultCard,
                            border = BorderStroke(1.dp, VaultBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = "Convert to",
                                tint = SolLavender,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    Text(
                        text = "You Receive (Local Currency)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DeepVaultCard,
                            border = BorderStroke(1.dp, SolLavender.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showCurrencyPicker = true }
                                .testTag("pollar_currency_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(selectedFiat.code, style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text(selectedFiat.name, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                }
                                Text(selectedFiat.symbol, style = MaterialTheme.typography.titleLarge, color = SolLavender)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ElevatedVaultCard,
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Payout", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text(
                                    text = "${selectedFiat.symbol}%,.2f".format(fiatPayout),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SolMintAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text(
                        text = "Exchange Rate: 1 SOL = ${selectedFiat.symbol}${selectedFiat.ratePerSol} ${selectedFiat.code} (Pollar Zero Spread)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            // Payout Destination Card
            SolPayCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Payout Destination",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (payoutMethod == "Bank Account") SolPurple.copy(alpha = 0.35f) else ElevatedVaultCard,
                            border = BorderStroke(1.dp, if (payoutMethod == "Bank Account") SolLavender else VaultBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { payoutMethod = "Bank Account" }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.AccountBalance, contentDescription = null, tint = SolLavender)
                                Text("Bank", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (payoutMethod == "Mobile Money") SolPurple.copy(alpha = 0.35f) else ElevatedVaultCard,
                            border = BorderStroke(1.dp, if (payoutMethod == "Mobile Money") SolLavender else VaultBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { payoutMethod = "Mobile Money" }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.PhoneAndroid, contentDescription = null, tint = SolLavender)
                                Text("Mobile Money", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            }
                        }
                    }

                    SolPayTextField(
                        value = recipientName,
                        onValueChange = { recipientName = it },
                        label = "Account / Wallet Holder Name",
                        testTag = "pollar_recipient_name"
                    )

                    SolPayTextField(
                        value = recipientAccount,
                        onValueChange = {
                            recipientAccount = it
                            localError = null
                        },
                        label = if (payoutMethod == "Bank Account") "Account Number / IBAN" else "Mobile Number (e.g. +234...)",
                        placeholder = if (payoutMethod == "Bank Account") "0123456789" else "+234 800 000 0000",
                        testTag = "pollar_recipient_account"
                    )
                }
            }

            SolPayPrimaryButton(
                text = "Convert & Payout via Pollar",
                icon = Icons.Filled.Verified,
                onClick = {
                    if (state.isVaultUnlocked) {
                        executeConversion()
                    } else {
                        showUnlockDialog = true
                    }
                },
                testTag = "pollar_submit_button"
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCurrencyPicker) {
        AlertDialog(
            onDismissRequest = { showCurrencyPicker = false },
            containerColor = DeepVaultCard,
            titleContentColor = TextPrimary,
            textContentColor = TextLavender,
            title = { Text("Select Target Currency") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SUPPORTED_FIAT_CURRENCIES.forEach { cur ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selectedFiat.code == cur.code) SolPurple.copy(alpha = 0.35f) else ElevatedVaultCard,
                            border = BorderStroke(1.dp, if (selectedFiat.code == cur.code) SolLavender else VaultBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedFiat = cur
                                    showCurrencyPicker = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${cur.code} (${cur.name})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(cur.symbol, style = MaterialTheme.typography.titleMedium, color = SolMintAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyPicker = false }) {
                    Text("Close", color = SolLavender)
                }
            }
        )
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = DeepVaultCard,
            titleContentColor = TextPrimary,
            textContentColor = TextLavender,
            title = { Text("Confirm Pollar Payout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selling: $solAmount SOL")
                    Text("Receiving: ${selectedFiat.symbol}%.2f %s".format(fiatPayout, selectedFiat.code))
                    Text("Destination: $payoutMethod ($recipientAccount)")
                    Text("Recipient: $recipientName")
                    Text("Status: Instant Pollar Off-Ramp Simulation")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onShowBanner("Successfully converted $solAmount SOL to ${selectedFiat.symbol}%.2f %s via Pollar!".format(fiatPayout, selectedFiat.code))
                        onBack()
                    }
                ) {
                    Text("Confirm Payout", color = SolMintAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = SolLavender)
                }
            }
        )
    }

    if (showUnlockDialog) {
        AuthGateDialog(
            title = "Unlock Vault for Pollar Payout",
            subtitle = "Verify your password or biometric to authorize conversion.",
            biometricEnabled = profile.biometricEnabled,
            onVerifyPassword = onVerifyPassword,
            onVerifyBiometric = onVerifyBiometric,
            onAuthenticated = {
                showUnlockDialog = false
                executeConversion()
            },
            onDismiss = { showUnlockDialog = false }
        )
    }
}
