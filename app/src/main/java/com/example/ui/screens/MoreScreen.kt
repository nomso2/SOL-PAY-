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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.NonceStatus
import com.example.rust.SolPayCryptoEngine
import com.example.solana.SolanaKeypair
import com.example.solana.SolanaPublicKey
import com.example.ui.SolPayUiState
import com.example.ui.SubScreen
import com.example.ui.components.AuthGateDialog
import com.example.ui.components.BiometricEnrollDialog
import com.example.ui.components.BiometricHelper
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayPrimaryButton
import com.example.ui.components.SolPaySecondaryButton
import com.example.ui.components.SolPayTextField
import com.example.ui.components.SolPayTopStatusStrip
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.shortenAddress
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.ErrorContainerPlum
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

@Composable
fun MoreScreen(
    state: SolPayUiState,
    onOpenSubScreen: (SubScreen) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onRunDemoSetup: () -> Unit,
    onResetDemoData: () -> Unit,
    onLogOut: () -> Unit,
    onLockVault: () -> Unit,
    onRequireUnlockThen: (() -> Unit) -> Unit,
    onDismissBanner: () -> Unit
) {
    val context = LocalContext.current
    val profile = state.profile ?: return
    var showResetConfirm by remember { mutableStateOf(false) }
    var showEnrollDialog by remember { mutableStateOf(false) }
    var localBioError by remember { mutableStateOf<String?>(null) }

    fun handleBiometricToggle(desired: Boolean) {
        localBioError = null
        if (!desired) {
            onToggleBiometric(false)
            return
        }
        if (BiometricHelper.isBiometricAvailable(context)) {
            BiometricHelper.authenticate(
                context = context,
                title = "Enable Biometric Unlock",
                subtitle = "Confirm fingerprint, face, or PIN",
                onSuccess = {
                    if (state.isVaultUnlocked) {
                        onToggleBiometric(true)
                    } else {
                        onRequireUnlockThen { onToggleBiometric(true) }
                    }
                },
                onError = { err -> localBioError = err }
            )
        } else {
            showEnrollDialog = true
        }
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
                    text = "More & Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Text(
                    text = "${profile.fullName} · ${shortenAddress(profile.publicKey)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        item {
            SolPayBannerHost(
                bannerMessage = state.bannerMessage,
                errorMessage = localBioError ?: state.errorMessage,
                onDismiss = {
                    localBioError = null
                    onDismissBanner()
                }
            )
        }

        // Profile & Saved Addresses
        item {
            MoreMenuRow(
                icon = Icons.Filled.Person,
                title = "Profile & Saved Wallets",
                subtitle = "${state.savedAddresses.size} saved addresses",
                onClick = { onOpenSubScreen(SubScreen.PROFILE) },
                testTag = "more_profile_row"
            )
        }

        // Durable Nonce Accounts
        item {
            MoreMenuRow(
                icon = Icons.Filled.Bolt,
                title = "Durable Nonce Accounts",
                subtitle = "${state.readyNonceCount} ready · ${state.nonceAccounts.size} total",
                onClick = { onOpenSubScreen(SubScreen.NONCES) },
                testTag = "more_nonces_row"
            )
        }

        // Passkey / Biometric Setup (always interactive)
        item {
            SolPayCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.clickable { handleBiometricToggle(!profile.biometricEnabled) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ElevatedVaultCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = "Biometric setup",
                            tint = if (profile.biometricEnabled) SolMintAccent else SolLavender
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
                        checked = profile.biometricEnabled,
                        onCheckedChange = { enable -> handleBiometricToggle(enable) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPrimary,
                            checkedTrackColor = SolPurple,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = ElevatedVaultCard
                        ),
                        modifier = Modifier.testTag("more_biometric_switch")
                    )
                }
            }
        }

        // Background Auto-Relay Sync Toggle
        item {
            SolPayCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ElevatedVaultCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = "Auto-relay background sync",
                            tint = if (state.autoSyncStatus.isEnabled) SolMintAccent else SolLavender
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Auto-Sync",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.autoSyncStatus.isEnabled) "Auto-relays when online" else "Paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = state.autoSyncStatus.isEnabled,
                        onCheckedChange = onToggleAutoSync,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPrimary,
                            checkedTrackColor = SolPurple,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = ElevatedVaultCard
                        ),
                        modifier = Modifier.testTag("more_auto_sync_switch")
                    )
                }
            }
        }

        // Light Mode / Dark Mode Toggle Card
        item {
            SolPayCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ElevatedVaultCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Theme mode",
                            tint = SolLavender
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Light Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.isDarkMode) "Dark theme active" else "Light theme active",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = !state.isDarkMode,
                        onCheckedChange = { lightEnabled -> onToggleDarkMode(!lightEnabled) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPrimary,
                            checkedTrackColor = SolPurple,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = ElevatedVaultCard
                        ),
                        modifier = Modifier.testTag("more_light_mode_switch")
                    )
                }
            }
        }

        // Pollar Stablecoin to Fiat Converter
        item {
            MoreMenuRow(
                icon = Icons.Filled.CurrencyExchange,
                title = "Pollar · Stablecoin to Fiat",
                subtitle = "Convert SOL/USDC to local currency",
                onClick = { onOpenSubScreen(SubScreen.POLLAR) },
                testTag = "more_pollar_row"
            )
        }

        // Safety & Security
        item {
            MoreMenuRow(
                icon = Icons.Filled.Shield,
                title = "Safety",
                subtitle = "Encryption, auth, codes & nonces",
                onClick = { onOpenSubScreen(SubScreen.SECURITY) },
                testTag = "more_security_row"
            )
        }

        // Demo Mode Card
        item {
            SolPayCard(highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RocketLaunch,
                            contentDescription = null,
                            tint = SolMintAccent
                        )
                        Text(
                            text = "Demo Setup",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    SolPayPrimaryButton(
                        text = if (state.isOnline) "Run Demo Setup" else "Go Online for Demo Setup",
                        icon = Icons.Filled.RocketLaunch,
                        enabled = state.isOnline,
                        onClick = {
                            if (state.isVaultUnlocked) {
                                onRunDemoSetup()
                            } else {
                                onRequireUnlockThen { onRunDemoSetup() }
                            }
                        },
                        testTag = "demo_setup_button"
                    )
                    SolPaySecondaryButton(
                        text = "Reset Demo Data",
                        icon = Icons.Filled.DeleteForever,
                        onClick = { showResetConfirm = true },
                        testTag = "reset_demo_data_button"
                    )
                }
            }
        }

        // Lock & Log Out Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.isVaultUnlocked) {
                    SolPaySecondaryButton(
                        text = "Lock Vault Now",
                        icon = Icons.Filled.Lock,
                        onClick = onLockVault,
                        testTag = "lock_vault_button"
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ErrorContainerPlum,
                    border = BorderStroke(1.dp, ErrorPinkPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLogOut() }
                        .testTag("logout_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp, horizontal = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Log out",
                            tint = ErrorPinkPurple
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Log Out & Clear In-Memory Key",
                            style = MaterialTheme.typography.labelLarge,
                            color = ErrorPinkPurple
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = DeepVaultCard,
            titleContentColor = TextPrimary,
            textContentColor = TextLavender,
            title = { Text("Reset All Data?") },
            text = {
                Text("Wipes vault, addresses, nonces, and activity.")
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

    if (showEnrollDialog) {
        BiometricEnrollDialog(
            onOpenSettings = { BiometricHelper.openEnrollmentSettings(context) },
            onDismiss = { showEnrollDialog = false }
        )
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DeepVaultCard,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedVaultCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = SolLavender)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = SolLavender
            )
        }
    }
}

@Composable
fun NonceAccountsScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onCreateFiveNonces: () -> Unit,
    onRefreshNonces: () -> Unit,
    onVerifyPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onVerifyBiometric: (() -> Unit, (String) -> Unit) -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val profile = state.profile ?: return
    var showUnlockDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Durable Nonces",
            subtitle = "${state.readyNonceCount} ready",
            isOnline = state.isOnline,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SolPayBannerHost(
                    bannerMessage = state.bannerMessage,
                    errorMessage = state.errorMessage,
                    onDismiss = onDismissBanner
                )
            }

            item {
                SolPayCard(highlighted = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Devnet Nonces",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        SolPayPrimaryButton(
                            text = if (state.isOnline) "Create 5 Nonce Accounts" else "Go Online to Create Nonces",
                            icon = Icons.Filled.Bolt,
                            enabled = state.isOnline,
                            onClick = {
                                if (state.isVaultUnlocked) {
                                    onCreateFiveNonces()
                                } else {
                                    showUnlockDialog = true
                                }
                            },
                            testTag = "create_nonces_button"
                        )
                        SolPaySecondaryButton(
                            text = "Refresh Nonces",
                            icon = Icons.Filled.Refresh,
                            enabled = state.isOnline && state.nonceAccounts.isNotEmpty(),
                            onClick = onRefreshNonces,
                            testTag = "refresh_nonces_button"
                        )
                    }
                }
            }

            if (state.nonceAccounts.isEmpty()) {
                item {
                    SolPayCard {
                        Text(
                            text = "No nonce accounts yet. Fund Devnet SOL first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(state.nonceAccounts, key = { it.address }) { nonce ->
                    val isReady = nonce.status == NonceStatus.READY
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DeepVaultCard,
                        border = BorderStroke(
                            1.dp,
                            if (isReady) SolMintAccent.copy(alpha = 0.45f) else VaultBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = shortenAddress(nonce.address),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isReady) ElevatedVaultCard else ErrorContainerPlum,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isReady) SolMintAccent else ErrorPinkPurple
                                    )
                                ) {
                                    Text(
                                        text = nonce.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isReady) SolMintAccent else ErrorPinkPurple,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Stored Nonce: ${shortenAddress(nonce.nonceValue)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showUnlockDialog) {
        AuthGateDialog(
            title = "Unlock Vault to Create Nonces",
            subtitle = "Your vault wallet must sign the Devnet createNonceAccount transactions.",
            biometricEnabled = profile.biometricEnabled,
            onVerifyPassword = onVerifyPassword,
            onVerifyBiometric = onVerifyBiometric,
            onAuthenticated = {
                showUnlockDialog = false
                onCreateFiveNonces()
            },
            onDismiss = { showUnlockDialog = false }
        )
    }
}

@Composable
fun ProfileScreen(
    state: SolPayUiState,
    onBack: () -> Unit,
    onUpdateName: (String) -> Unit,
    onAddAddress: (String, String) -> Unit,
    onRemoveAddress: (Long) -> Unit,
    onDismissBanner: () -> Unit
) {
    BackHandler { onBack() }
    val profile = state.profile ?: return
    var nameInput by remember(profile.fullName) { mutableStateOf(profile.fullName) }
    var newLabel by remember { mutableStateOf("") }
    var newAddress by remember { mutableStateOf("") }

    val validNewAddress = SolanaPublicKey.isValid(newAddress)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Profile & Wallets",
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

            SolPayCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Account Name", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    SolPayTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = "Full Name",
                        testTag = "profile_name_input"
                    )
                    SolPayPrimaryButton(
                        text = "Save Name",
                        enabled = nameInput.trim().isNotEmpty() && nameInput.trim() != profile.fullName,
                        onClick = { onUpdateName(nameInput.trim()) },
                        testTag = "profile_save_name_button"
                    )
                }
            }

            SolPayCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Saved Solana Addresses", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                    state.savedAddresses.forEach { saved ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ElevatedVaultCard,
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(saved.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        text = shortenAddress(saved.address),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextLavender
                                    )
                                }
                                if (state.savedAddresses.size > 1) {
                                    IconButton(
                                        onClick = { onRemoveAddress(saved.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove ${saved.label}",
                                            tint = ErrorPinkPurple
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Add New Wallet Address", style = MaterialTheme.typography.titleSmall, color = SolLavender)

                    SolPayTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it },
                        label = "Label (e.g. Savings, Friend)",
                        testTag = "profile_add_label_input"
                    )
                    SolPayTextField(
                        value = newAddress,
                        onValueChange = { newAddress = it },
                        label = "Solana Devnet Address",
                        isError = newAddress.isNotBlank() && !validNewAddress,
                        supportingText = if (newAddress.isNotBlank() && !validNewAddress) "Invalid Solana PublicKey" else null,
                        trailingContent = {
                            IconButton(
                                onClick = {
                                    val kp = SolanaKeypair.generate()
                                    newAddress = kp.publicKey.base58
                                    kp.wipe()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Generate Devnet address",
                                    tint = SolLavender
                                )
                            }
                        },
                        testTag = "profile_add_address_input"
                    )
                    SolPaySecondaryButton(
                        text = "Add Wallet Address",
                        icon = Icons.Filled.Add,
                        enabled = newLabel.trim().isNotEmpty() && validNewAddress,
                        onClick = {
                            onAddAddress(newLabel.trim(), newAddress.trim())
                            newLabel = ""
                            newAddress = ""
                        },
                        testTag = "profile_add_address_button"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SecurityPanelScreen(
    isOnline: Boolean,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubScreenHeader(
            title = "Safety",
            subtitle = null,
            isOnline = isOnline,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SafetyPillarCard(
                icon = Icons.Filled.Shield,
                title = "1. Encrypted Vault",
                body = "PBKDF2-SHA256 (200k rounds) + AES-GCM encryption. Key auto-locks after 5 min."
            )
            SafetyPillarCard(
                icon = Icons.Filled.Lock,
                title = "2. Sender Auth",
                body = "Password or biometric required before signing sends or withdrawals."
            )
            SafetyPillarCard(
                icon = Icons.Filled.Timer,
                title = "3. Single-Use 5-Digit Codes",
                body = "Expires in 30 min. SHA-256 hashed in QR and burned on first use."
            )
            SafetyPillarCard(
                icon = Icons.Filled.Key,
                title = "4. Durable Nonces",
                body = "Advances on-chain once relayed, preventing double-spend replays."
            )
            SafetyPillarCard(
                icon = Icons.Filled.Bolt,
                title = "5. Crypto Engine",
                body = SolPayCryptoEngine.activeEngineLabel
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SafetyPillarCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    SolPayCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedVaultCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = SolLavender)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(text = body, style = MaterialTheme.typography.bodySmall, color = TextLavender)
            }
        }
    }
}
