package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainTab
import com.example.ui.SolPayViewModel
import com.example.ui.SubScreen
import com.example.ui.components.AuthGateDialog
import com.example.ui.components.AutoSyncBannerOverlay
import com.example.ui.components.SolPayLoadingOverlay
import com.example.ui.components.openSolanaWebFaucet
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.DepositScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.NonceAccountsScreen
import com.example.ui.screens.PaymentDetailDialog
import com.example.ui.screens.PollarConvertScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.SecurityPanelScreen
import com.example.ui.screens.SendScreen
import com.example.ui.screens.SignUpScreen
import com.example.ui.screens.SignupNonceSetupScreen
import com.example.ui.screens.SolPayIntroScreen
import com.example.ui.screens.WithdrawScreen
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolPayTheme
import com.example.ui.theme.SolPurpleDeep
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContent {
            SolPayTheme {
                SolPayApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? SolPayApplication)?.connectivityObserver?.refreshConnectivity()
    }
}

@Composable
fun SolPayApp(viewModel: SolPayViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showLaunchIntro by rememberSaveable { mutableStateOf(true) }
    var pendingUnlockAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showUnlockVaultDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.openWebFaucetTrigger) {
        if (state.openWebFaucetTrigger > 0L) {
            state.profile?.publicKey?.let { address ->
                openSolanaWebFaucet(context, address)
            }
            viewModel.consumeWebFaucetTrigger()
        }
    }

    SolPayTheme(isDarkMode = state.isDarkMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            when {
            !state.isInitialized -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SolLavender)
                }
            }

            state.profile == null || state.isLoginMode -> {
                if (state.profile != null || state.isLoginMode) {
                    LoginScreen(
                        profile = state.profile,
                        isOnline = state.isOnline,
                        bannerMessage = state.bannerMessage,
                        errorMessage = state.errorMessage,
                        onDismissBanner = viewModel::clearMessages,
                        onLoginPassword = viewModel::loginWithPassword,
                        onLoginBiometricSuccess = viewModel::loginWithBiometricSuccess,
                        onResetDemoData = viewModel::resetDemoData,
                        onSwitchToSignUp = { viewModel.setLoginMode(false) }
                    )
                } else {
                    SignUpScreen(
                        isOnline = state.isOnline,
                        bannerMessage = state.bannerMessage,
                        errorMessage = state.errorMessage,
                        onDismissBanner = viewModel::clearMessages,
                        onSignUp = viewModel::signUp,
                        onSignInClick = { viewModel.setLoginMode(true) }
                    )
                }
            }

            state.showSignupNonceSetup -> {
                SignupNonceSetupScreen(
                    state = state,
                    onRequestAirdrop = viewModel::requestDevnetAirdrop,
                    onRefreshBalance = viewModel::refreshBalance,
                    onCreateFiveNonces = viewModel::createFiveNonceAccounts,
                    onAddressCopied = { viewModel.showBanner("Address copied. Paste at faucet.solana.com.") },
                    onContinueToApp = viewModel::finishSignupNonceSetup,
                    onDismissBanner = viewModel::clearMessages
                )
            }

            state.activeSubScreen != SubScreen.NONE -> {
                when (state.activeSubScreen) {
                    SubScreen.DEPOSIT -> DepositScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onRequestAirdrop = viewModel::requestDevnetAirdrop,
                        onRefreshBalance = viewModel::refreshBalance,
                        onAddressCopied = { viewModel.showBanner("Address copied.") },
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.WITHDRAW -> WithdrawScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onVerifyPassword = viewModel::verifyPasswordForAction,
                        onVerifyBiometric = viewModel::verifyBiometricForAction,
                        onConfirmWithdraw = viewModel::executeOnlineWithdraw,
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.SEND -> SendScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onOpenNonces = { viewModel.openSubScreen(SubScreen.NONCES) },
                        onVerifyPassword = viewModel::verifyPasswordForAction,
                        onVerifyBiometric = viewModel::verifyBiometricForAction,
                        onConfirmOfflineSign = viewModel::signOfflinePayment,
                        onRegenerateCode = viewModel::regenerateCode,
                        onPayloadCopied = { viewModel.showBanner("QR payload copied.") },
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.RECEIVE -> ReceiveScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onQrDetected = viewModel::onQrPayloadDetected,
                        onClearScanned = viewModel::clearScannedPayload,
                        onUnlockWithCode = viewModel::unlockReceivedPayment,
                        onRelayPayment = viewModel::relayPaymentToNetwork,
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.NONCES -> NonceAccountsScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onCreateFiveNonces = viewModel::createFiveNonceAccounts,
                        onRefreshNonces = viewModel::refreshNonceAccounts,
                        onVerifyPassword = viewModel::verifyPasswordForAction,
                        onVerifyBiometric = viewModel::verifyBiometricForAction,
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.PROFILE -> ProfileScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onUpdateName = viewModel::updateProfileName,
                        onAddAddress = viewModel::addSavedAddress,
                        onRemoveAddress = viewModel::removeSavedAddress,
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.SECURITY -> SecurityPanelScreen(
                        isOnline = state.isOnline,
                        onBack = viewModel::navigateBackFromSubScreen
                    )

                    SubScreen.POLLAR -> PollarConvertScreen(
                        state = state,
                        onBack = viewModel::navigateBackFromSubScreen,
                        onVerifyPassword = viewModel::verifyPasswordForAction,
                        onVerifyBiometric = viewModel::verifyBiometricForAction,
                        onShowBanner = viewModel::showBanner,
                        onDismissBanner = viewModel::clearMessages
                    )

                    SubScreen.NONE -> Unit
                }
            }

            else -> {
                Scaffold(
                    containerColor = VoidBlack,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        NavigationBar(
                            containerColor = DeepVaultCard,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavigationBarItem(
                                selected = state.selectedTab == MainTab.HOME,
                                onClick = { viewModel.selectTab(MainTab.HOME) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedTab == MainTab.HOME) {
                                            Icons.Filled.AccountBalanceWallet
                                        } else {
                                            Icons.Outlined.AccountBalanceWallet
                                        },
                                        contentDescription = "Home"
                                    )
                                },
                                label = { Text("Home", style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TextPrimary,
                                    selectedTextColor = SolLavender,
                                    indicatorColor = SolPurpleDeep,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_home_tab")
                            )
                            NavigationBarItem(
                                selected = state.selectedTab == MainTab.ACTIVITY,
                                onClick = { viewModel.selectTab(MainTab.ACTIVITY) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedTab == MainTab.ACTIVITY) {
                                            Icons.Filled.History
                                        } else {
                                            Icons.Outlined.History
                                        },
                                        contentDescription = "Activity"
                                    )
                                },
                                label = { Text("Activity", style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TextPrimary,
                                    selectedTextColor = SolLavender,
                                    indicatorColor = SolPurpleDeep,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_activity_tab")
                            )
                            NavigationBarItem(
                                selected = state.selectedTab == MainTab.MORE,
                                onClick = { viewModel.selectTab(MainTab.MORE) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedTab == MainTab.MORE) {
                                            Icons.Filled.Tune
                                        } else {
                                            Icons.Outlined.Tune
                                        },
                                        contentDescription = "More"
                                    )
                                },
                                label = { Text("More", style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TextPrimary,
                                    selectedTextColor = SolLavender,
                                    indicatorColor = SolPurpleDeep,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_more_tab")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .statusBarsPadding()
                    ) {
                        when (state.selectedTab) {
                            MainTab.HOME -> HomeScreen(
                                state = state,
                                onRefreshBalance = viewModel::refreshBalance,
                                onVaultChipClick = {
                                    if (state.isVaultUnlocked) {
                                        viewModel.lockVaultNow()
                                    } else {
                                        pendingUnlockAction = null
                                        showUnlockVaultDialog = true
                                    }
                                },
                                onOpenSubScreen = viewModel::openSubScreen,
                                onOpenAllActivity = { viewModel.selectTab(MainTab.ACTIVITY) },
                                onPaymentClick = viewModel::selectActivityPayment,
                                onCopyAddress = { viewModel.showBanner("Address copied.") },
                                onDismissBanner = viewModel::clearMessages
                            )

                            MainTab.ACTIVITY -> ActivityScreen(
                                state = state,
                                onPaymentClick = viewModel::selectActivityPayment,
                                onSyncNow = viewModel::triggerManualAutoSync,
                                onDismissBanner = viewModel::clearMessages
                            )

                            MainTab.MORE -> MoreScreen(
                                state = state,
                                onOpenSubScreen = viewModel::openSubScreen,
                                onToggleBiometric = { enable -> viewModel.toggleBiometric(enable) },
                                onToggleAutoSync = viewModel::setAutoSyncEnabled,
                                onToggleDarkMode = viewModel::toggleDarkMode,
                                onRunDemoSetup = viewModel::runDemoSetup,
                                onResetDemoData = viewModel::resetDemoData,
                                onLogOut = viewModel::logOut,
                                onLockVault = viewModel::lockVaultNow,
                                onRequireUnlockThen = { action ->
                                    pendingUnlockAction = action
                                    showUnlockVaultDialog = true
                                },
                                onDismissBanner = viewModel::clearMessages
                            )
                        }
                    }
                }
            }
        }

        // Payment Detail Modal (Relay, Regenerate Code, QR Viewer, Explorer Link)
        val selectedPayment = state.selectedActivityPaymentId?.let { id ->
            state.payments.firstOrNull { it.paymentId == id }
        }
        if (selectedPayment != null) {
            PaymentDetailDialog(
                payment = selectedPayment,
                isOnline = state.isOnline,
                nowMs = state.currentTimeMs,
                onRelay = { id -> viewModel.relayPaymentToNetwork(id) },
                onRegenerateCode = { id -> viewModel.regenerateCode(id) },
                onPayloadCopied = { viewModel.showBanner("Offline QR payload copied.") },
                onDismiss = { viewModel.selectActivityPayment(null) }
            )
        }

        // Global Vault Unlock Dialog (when vault auto-locked after 5 min inactivity)
        if (showUnlockVaultDialog && state.profile != null) {
            AuthGateDialog(
                title = "Unlock Vault",
                subtitle = "Verify to unlock vault.",
                biometricEnabled = state.profile!!.biometricEnabled,
                onVerifyPassword = viewModel::verifyPasswordForAction,
                onVerifyBiometric = viewModel::verifyBiometricForAction,
                onAuthenticated = {
                    showUnlockVaultDialog = false
                    pendingUnlockAction?.invoke()
                    pendingUnlockAction = null
                },
                onDismiss = {
                    showUnlockVaultDialog = false
                    pendingUnlockAction = null
                }
            )
        }

        // Top floating Background Auto-Sync Banner Notification (visible over every screen)
        AutoSyncBannerOverlay(
            syncStatus = state.autoSyncStatus,
            onViewConfirmedPayment = { paymentId -> viewModel.selectActivityPayment(paymentId) },
            onDismiss = viewModel::dismissAutoSyncBanner,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Fullscreen Loading Overlay
        SolPayLoadingOverlay(
            visible = state.isLoading && !showLaunchIntro,
            message = state.loadingMessage
        )

        // Animated Sol Pay Launch Video Intro
        AnimatedVisibility(
            visible = showLaunchIntro,
            exit = fadeOut(animationSpec = tween(durationMillis = 450))
        ) {
            SolPayIntroScreen(onFinished = { showLaunchIntro = false })
        }
    }
}
}
