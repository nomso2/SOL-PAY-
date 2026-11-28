package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VaultProfileEntity
import com.example.solana.SolanaConstants
import com.example.solana.SolanaKeypair
import com.example.solana.SolanaPublicKey
import com.example.ui.SolPayUiState
import com.example.ui.components.BiometricEnrollDialog
import com.example.ui.components.BiometricHelper
import com.example.ui.components.CopyableAddressBox
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SolPayTopStatusStrip
import com.example.ui.components.openSolanaWebFaucet
import com.example.ui.components.shortenAddress
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.ErrorPinkPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurple
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VoidBlack

private data class AddressDraft(
    val id: Long,
    val label: String,
    val address: String
)

@Composable
fun SignUpScreen(
    isOnline: Boolean,
    bannerMessage: String?,
    errorMessage: String?,
    onDismissBanner: () -> Unit,
    onSignUp: (
        fullName: String,
        password: String,
        confirmPassword: String,
        addresses: List<Pair<String, String>>,
        enableBiometric: Boolean
    ) -> Unit,
    onSignInClick: () -> Unit
) {
    val context = LocalContext.current

    var fullName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(false) }
    var showEnrollDialog by remember { mutableStateOf(false) }
    var nextRowId by remember { mutableStateOf(2L) }
    var localError by remember { mutableStateOf<String?>(null) }

    val addressRows = remember {
        mutableStateListOf(
            AddressDraft(id = 1L, label = "Main", address = "")
        )
    }

    fun handleBiometricTap(desired: Boolean) {
        if (!desired) {
            enableBiometric = false
            return
        }
        if (BiometricHelper.isBiometricAvailable(context)) {
            BiometricHelper.authenticate(
                context = context,
                title = "Enable Biometric Unlock",
                subtitle = "Confirm fingerprint, Face ID, or PIN",
                onSuccess = { enableBiometric = true },
                onError = { err -> localError = err }
            )
        } else {
            showEnrollDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        SolPayTopStatusStrip(isOnline = isOnline)

        // Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, SolLavender.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_vault_hero),
                contentDescription = "Sol Pay Vault",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                VoidBlack.copy(alpha = 0.72f),
                                VoidBlack.copy(alpha = 0.24f),
                                VoidBlack.copy(alpha = 0.88f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SOL PAY",
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MAKE SOLANA PAYMENTS OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SolPayBannerHost(
            bannerMessage = bannerMessage,
            errorMessage = localError ?: errorMessage,
            onDismiss = {
                localError = null
                onDismissBanner()
            }
        )

        // Account Credentials Card
        SolPayCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Create Vault",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )

                SolPayTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                        localError = null
                    },
                    label = "Full Name",
                    placeholder = "Alex Rivera",
                    testTag = "signup_name_input"
                )

                SolPayTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localError = null
                    },
                    label = "Password (8+ characters)",
                    isPassword = true,
                    isError = password.isNotEmpty() && password.length < 8,
                    supportingText = if (password.isNotEmpty() && password.length < 8) {
                        "Minimum 8 characters"
                    } else null,
                    testTag = "signup_password_input"
                )

                SolPayTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                    },
                    label = "Confirm Password",
                    isPassword = true,
                    isError = confirmPassword.isNotEmpty() && confirmPassword != password,
                    supportingText = if (confirmPassword.isNotEmpty() && confirmPassword != password) {
                        "Passwords do not match"
                    } else null,
                    testTag = "signup_confirm_password_input"
                )
            }
        }

        // Saved Wallet Addresses Card
        SolPayCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saved Wallets",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElevatedVaultCard,
                        border = BorderStroke(1.dp, SolLavender.copy(alpha = 0.5f))
                    ) {
                        IconButton(
                            onClick = {
                                val labels = listOf("Main", "Savings", "Friend", "Reserve")
                                val nextLabel = labels.getOrElse(addressRows.size) { "Wallet ${addressRows.size + 1}" }
                                addressRows.add(AddressDraft(id = nextRowId++, label = nextLabel, address = ""))
                            },
                            modifier = Modifier.testTag("add_address_row_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add wallet row",
                                tint = SolLavender
                            )
                        }
                    }
                }

                addressRows.forEachIndexed { idx, row ->
                    val trimmed = row.address.trim()
                    val addrInvalid = trimmed.isNotEmpty() && !SolanaPublicKey.isValid(trimmed)
                    val addrValid = trimmed.isNotEmpty() && SolanaPublicKey.isValid(trimmed)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ElevatedVaultCard.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SolPayTextField(
                                    value = row.label,
                                    onValueChange = { updated ->
                                        addressRows[idx] = row.copy(label = updated)
                                    },
                                    label = "Label",
                                    placeholder = "Main / Savings",
                                    modifier = Modifier.weight(1f),
                                    testTag = "address_label_input_$idx"
                                )
                                if (addressRows.size > 1) {
                                    IconButton(
                                        onClick = { addressRows.removeAt(idx) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove wallet row",
                                            tint = ErrorPinkPurple
                                        )
                                    }
                                }
                            }

                            SolPayTextField(
                                value = row.address,
                                onValueChange = { updated ->
                                    addressRows[idx] = row.copy(address = updated)
                                },
                                label = "Solana Address",
                                placeholder = "Paste address or tap sparkle",
                                isError = addrInvalid,
                                supportingText = when {
                                    addrInvalid -> "Invalid Solana address"
                                    addrValid -> "Valid address"
                                    else -> null
                                },
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            val kp = SolanaKeypair.generate()
                                            val generated = kp.publicKey.base58
                                            kp.wipe()
                                            addressRows[idx] = row.copy(address = generated)
                                        },
                                        modifier = Modifier.testTag("generate_address_button_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = "Generate Devnet address",
                                            tint = SolLavender
                                        )
                                    }
                                },
                                testTag = "address_value_input_$idx"
                            )
                        }
                    }
                }
            }
        }

        // Interactive Biometric / Passkey Toggle Card (always responsive)
        SolPayCard(
            modifier = Modifier.clickable { handleBiometricTap(!enableBiometric) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElevatedVaultCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fingerprint,
                        contentDescription = null,
                        tint = if (enableBiometric) SolMintAccent else SolLavender
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Biometric / Passkey",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = BiometricHelper.availabilitySummary(context),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = enableBiometric,
                    onCheckedChange = { desired -> handleBiometricTap(desired) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextPrimary,
                        checkedTrackColor = SolPurple,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ElevatedVaultCard
                    ),
                    modifier = Modifier.testTag("signup_biometric_switch")
                )
            }
        }

        SolPayPrimaryButton(
            text = "Create Vault & Set Up Nonces",
            icon = Icons.Filled.Shield,
            onClick = {
                val trimmedName = fullName.trim()
                if (trimmedName.isEmpty()) {
                    localError = "Enter your full name."
                    return@SolPayPrimaryButton
                }
                if (password.length < 8) {
                    localError = "Password needs at least 8 characters."
                    return@SolPayPrimaryButton
                }
                if (password != confirmPassword) {
                    localError = "Passwords do not match."
                    return@SolPayPrimaryButton
                }
                val pairs = addressRows.map { it.label.trim() to it.address.trim() }
                if (pairs.isEmpty() || pairs.any { (l, a) -> l.isEmpty() || !SolanaPublicKey.isValid(a) }) {
                    localError = "Enter a valid Solana address (or tap sparkle to generate one)."
                    return@SolPayPrimaryButton
                }
                onSignUp(trimmedName, password, confirmPassword, pairs, enableBiometric)
            },
            testTag = "signup_submit_button"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Already have an account? ",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            TextButton(
                onClick = onSignInClick,
                modifier = Modifier.testTag("signup_sign_in_button")
            ) {
                Text(
                    text = "Sign in",
                    style = MaterialTheme.typography.titleSmall,
                    color = SolLavender
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showEnrollDialog) {
        BiometricEnrollDialog(
            onOpenSettings = { BiometricHelper.openEnrollmentSettings(context) },
            onDismiss = { showEnrollDialog = false }
        )
    }
}

/**
 * Signup Step 2: Offline Durable Nonce Setup directly inside onboarding.
 */
@Composable
fun SignupNonceSetupScreen(
    state: SolPayUiState,
    onRequestAirdrop: () -> Unit,
    onRefreshBalance: () -> Unit,
    onCreateFiveNonces: () -> Unit,
    onAddressCopied: () -> Unit,
    onContinueToApp: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val context = LocalContext.current
    val profile = state.profile ?: return
    val hasNonces = state.readyNonceCount > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SolPayTopStatusStrip(isOnline = state.isOnline, isVaultUnlocked = state.isVaultUnlocked)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Offline Nonce Setup",
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary
            )
            Text(
                text = "Step 2 of 2 · Fund Devnet SOL & create 5 nonces",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        SolPayBannerHost(
            bannerMessage = state.bannerMessage,
            errorMessage = state.errorMessage,
            onDismiss = onDismissBanner
        )

        // Step 1: Fund Vault on Devnet
        SolPayCard(highlighted = !hasNonces) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("1. Fund Vault", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${SolanaConstants.formatSol(profile.cachedBalanceLamports)} SOL",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (profile.cachedBalanceLamports > 0L) SolMintAccent else SolLavender
                    )
                }

                CopyableAddressBox(
                    label = "VAULT ADDRESS",
                    address = profile.publicKey,
                    onCopied = onAddressCopied
                )

                CopyableAddressBox(
                    label = "SOLANA CLI (2 SOL)",
                    address = "solana airdrop 2 ${profile.publicKey} --url devnet",
                    onCopied = onAddressCopied
                )

                SolPayPrimaryButton(
                    text = "Get Devnet SOL (faucet.solana.com)",
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    enabled = state.isOnline,
                    onClick = {
                        openSolanaWebFaucet(context, profile.publicKey)
                        onAddressCopied()
                    },
                    testTag = "signup_open_faucet_button"
                )

                SolPaySecondaryButton(
                    text = "Refresh Balance",
                    icon = Icons.Filled.Refresh,
                    enabled = state.isOnline,
                    onClick = onRefreshBalance,
                    testTag = "signup_refresh_balance_button"
                )
            }
        }

        // Step 2: Create 5 Durable Nonce Accounts
        SolPayCard(highlighted = hasNonces) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("2. Create Offline Nonces", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${state.readyNonceCount}/5 READY",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (hasNonces) SolMintAccent else TextMuted
                    )
                }

                if (hasNonces) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Nonces ready",
                            tint = SolMintAccent
                        )
                        Text(
                            text = "Offline payments ready.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SolMintAccent
                        )
                    }
                }

                SolPayPrimaryButton(
                    text = if (hasNonces) "Create 5 More Nonces" else "Create 5 Nonce Accounts",
                    icon = Icons.Filled.Bolt,
                    enabled = state.isOnline && profile.cachedBalanceLamports > 0L,
                    onClick = onCreateFiveNonces,
                    testTag = "signup_create_nonces_button"
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        SolPayPrimaryButton(
            text = if (hasNonces) "Continue to Sol Pay" else "Skip for Now",
            onClick = onContinueToApp,
            testTag = "signup_finish_button"
        )
    }
}

@Composable
fun LoginScreen(
    profile: VaultProfileEntity?,
    isOnline: Boolean,
    bannerMessage: String?,
    errorMessage: String?,
    onDismissBanner: () -> Unit,
    onLoginPassword: (String) -> Unit,
    onLoginBiometricSuccess: () -> Unit,
    onResetDemoData: () -> Unit,
    onSwitchToSignUp: () -> Unit
) {
    val context = LocalContext.current
    var fullNameInput by remember { mutableStateOf(profile?.fullName ?: "") }
    var password by remember { mutableStateOf("") }
    var bioError by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        SolPayTopStatusStrip(isOnline = isOnline, isVaultUnlocked = false)

        // Hero Identity Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.2.dp, SolLavender.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_vault_hero),
                contentDescription = "Sol Pay Encrypted Vault",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                VoidBlack.copy(alpha = 0.72f),
                                VoidBlack.copy(alpha = 0.28f),
                                VoidBlack.copy(alpha = 0.88f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = profile?.fullName ?: "Sol Pay Vault",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MAKE SOLANA PAYMENTS OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SolPayBannerHost(
            bannerMessage = bannerMessage,
            errorMessage = bioError ?: errorMessage,
            onDismiss = {
                bioError = null
                onDismissBanner()
            }
        )

        SolPayCard(highlighted = true) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Sign In to Vault",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )

                SolPayTextField(
                    value = fullNameInput,
                    onValueChange = {
                        fullNameInput = it
                        bioError = null
                    },
                    label = "Full Name",
                    placeholder = "Alex Rivera",
                    testTag = "login_fullname_input"
                )

                SolPayTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        bioError = null
                    },
                    label = "Password",
                    isPassword = true,
                    testTag = "login_password_input"
                )

                SolPayPrimaryButton(
                    text = "Sign In",
                    icon = Icons.Filled.LockOpen,
                    enabled = fullNameInput.isNotBlank() && password.isNotBlank(),
                    onClick = {
                        if (profile != null && !fullNameInput.trim().equals(profile.fullName, ignoreCase = true)) {
                            bioError = "Full name does not match device vault profile."
                            return@SolPayPrimaryButton
                        }
                        if (profile == null) {
                            bioError = "No vault found on this device. Please sign up first."
                            return@SolPayPrimaryButton
                        }
                        onLoginPassword(password)
                    },
                    testTag = "login_submit_button"
                )

                if (profile != null && profile.biometricEnabled && BiometricHelper.isBiometricAvailable(context)) {
                    SolPaySecondaryButton(
                        text = "Use Fingerprint / Passkey",
                        icon = Icons.Filled.Fingerprint,
                        onClick = {
                            BiometricHelper.authenticate(
                                context = context,
                                title = "Unlock Sol Pay",
                                subtitle = profile.fullName,
                                onSuccess = onLoginBiometricSuccess,
                                onError = { bioError = it }
                            )
                        },
                        testTag = "login_biometric_button"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Don't have an account? ",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            TextButton(
                onClick = onSwitchToSignUp,
                modifier = Modifier.testTag("login_switch_signup_button")
            ) {
                Text(
                    text = "Sign up",
                    style = MaterialTheme.typography.titleSmall,
                    color = SolLavender
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            TextButton(onClick = { showResetConfirm = true }) {
                Text(
                    text = "Reset Demo Data",
                    color = TextMuted,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = DeepVaultCard,
            titleContentColor = TextPrimary,
            textContentColor = TextLavender,
            title = { Text("Reset Local Data?") },
            text = {
                Text("Erases your local Devnet vault, nonces, and history on this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDemoData()
                    }
                ) {
                    Text("Reset", color = ErrorPinkPurple, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = SolLavender)
                }
            }
        )
    }
}
