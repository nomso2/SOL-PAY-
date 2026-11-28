package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SolPayApplication
import com.example.data.NonceAccountEntity
import com.example.data.NonceStatus
import com.example.data.PaymentEntity
import com.example.data.SavedAddressEntity
import com.example.data.VaultProfileEntity
import com.example.solana.DevnetFaucetClosedException
import com.example.solana.SolanaConstants
import com.example.sync.AutoSyncStatus
import com.example.vault.SolPayQrPayload
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab { HOME, ACTIVITY, MORE }

enum class SubScreen {
    NONE,
    DEPOSIT,
    SEND,
    RECEIVE,
    WITHDRAW,
    NONCES,
    PROFILE,
    SECURITY,
    POLLAR
}

data class SolPayUiState(
    val isInitialized: Boolean = false,
    val profile: VaultProfileEntity? = null,
    val isLoggedIn: Boolean = false,
    val isVaultUnlocked: Boolean = false,
    val isOnline: Boolean = true,
    val savedAddresses: List<SavedAddressEntity> = emptyList(),
    val nonceAccounts: List<NonceAccountEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val selectedTab: MainTab = MainTab.HOME,
    val activeSubScreen: SubScreen = SubScreen.NONE,
    val isLoading: Boolean = false,
    val loadingMessage: String? = null,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,
    val currentTimeMs: Long = System.currentTimeMillis(),
    val activeSendPayment: PaymentEntity? = null,
    val lastWithdrawPayment: PaymentEntity? = null,
    val scannedQrPayload: SolPayQrPayload? = null,
    val lastReceivedPayment: PaymentEntity? = null,
    val selectedActivityPaymentId: String? = null,
    val autoSyncStatus: AutoSyncStatus = AutoSyncStatus(),
    val showSignupNonceSetup: Boolean = false,
    val openWebFaucetTrigger: Long = 0L,
    val isDarkMode: Boolean = true,
    val isLoginMode: Boolean = false
) {
    val readyNonceCount: Int get() = nonceAccounts.count { it.status == NonceStatus.READY }
    val nextReadyNonce: NonceAccountEntity? get() = nonceAccounts.firstOrNull { it.status == NonceStatus.READY }
}

class SolPayViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SolPayApplication
    private val repository = app.repository
    private val connectivityObserver = app.connectivityObserver
    private val autoRelaySyncService = app.autoRelaySyncService

    private val _localState = MutableStateFlow(LocalUiState())

    private data class LocalUiState(
        val isInitialized: Boolean = false,
        val isLoggedIn: Boolean = false,
        val selectedTab: MainTab = MainTab.HOME,
        val activeSubScreen: SubScreen = SubScreen.NONE,
        val isLoading: Boolean = false,
        val loadingMessage: String? = null,
        val bannerMessage: String? = null,
        val errorMessage: String? = null,
        val currentTimeMs: Long = System.currentTimeMillis(),
        val activeSendPayment: PaymentEntity? = null,
        val lastWithdrawPayment: PaymentEntity? = null,
        val scannedQrPayload: SolPayQrPayload? = null,
        val lastReceivedPayment: PaymentEntity? = null,
        val selectedActivityPaymentId: String? = null,
        val showSignupNonceSetup: Boolean = false,
        val openWebFaucetTrigger: Long = 0L,
        val isDarkMode: Boolean = true,
        val isLoginMode: Boolean = false
    )

    val uiState: StateFlow<SolPayUiState> = combine(
        repository.profileFlow,
        repository.savedAddressesFlow,
        repository.nonceAccountsFlow,
        repository.paymentsFlow,
        repository.isVaultUnlockedFlow,
        connectivityObserver.isOnline,
        autoRelaySyncService.status,
        _localState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profile = values[0] as VaultProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val savedAddresses = values[1] as List<SavedAddressEntity>
        @Suppress("UNCHECKED_CAST")
        val nonces = values[2] as List<NonceAccountEntity>
        @Suppress("UNCHECKED_CAST")
        val payments = values[3] as List<PaymentEntity>
        val isUnlocked = values[4] as Boolean
        val isOnline = values[5] as Boolean
        val autoSyncStatus = values[6] as AutoSyncStatus
        val local = values[7] as LocalUiState

        SolPayUiState(
            isInitialized = local.isInitialized,
            profile = profile,
            isLoggedIn = local.isLoggedIn && profile != null,
            isVaultUnlocked = isUnlocked,
            isOnline = isOnline,
            savedAddresses = savedAddresses,
            nonceAccounts = nonces,
            payments = payments,
            selectedTab = local.selectedTab,
            activeSubScreen = local.activeSubScreen,
            isLoading = local.isLoading,
            loadingMessage = local.loadingMessage,
            bannerMessage = local.bannerMessage,
            errorMessage = local.errorMessage,
            currentTimeMs = local.currentTimeMs,
            activeSendPayment = local.activeSendPayment?.let { active ->
                payments.firstOrNull { it.paymentId == active.paymentId } ?: active
            },
            lastWithdrawPayment = local.lastWithdrawPayment,
            scannedQrPayload = local.scannedQrPayload,
            lastReceivedPayment = local.lastReceivedPayment?.let { rec ->
                payments.firstOrNull { it.paymentId == rec.paymentId } ?: rec
            },
            selectedActivityPaymentId = local.selectedActivityPaymentId,
            autoSyncStatus = autoSyncStatus,
            showSignupNonceSetup = local.showSignupNonceSetup,
            openWebFaucetTrigger = local.openWebFaucetTrigger,
            isDarkMode = local.isDarkMode,
            isLoginMode = local.isLoginMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SolPayUiState()
    )

    init {
        viewModelScope.launch {
            // Wait briefly for initial Room profile emission so we never flash signup on existing vault
            repository.profileFlow.collect {
                if (!_localState.value.isInitialized) {
                    _localState.update { s -> s.copy(isInitialized = true) }
                }
            }
        }

        // 1-second ticker for 15-min payment expiry countdowns & 5-min vault inactivity auto-lock
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                val timedOut = repository.sessionManager.checkInactivityTimeout()
                repository.checkExpiredPayments()
                _localState.update { state ->
                    state.copy(
                        currentTimeMs = now,
                        bannerMessage = if (timedOut) {
                            "Vault automatically locked after 5 minutes of inactivity."
                        } else {
                            state.bannerMessage
                        }
                    )
                }
            }
        }
    }

    fun recordUserActivity() {
        repository.sessionManager.recordActivity()
    }

    fun clearMessages() {
        _localState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    fun showError(message: String) {
        _localState.update { it.copy(errorMessage = message, bannerMessage = null) }
    }

    fun showBanner(message: String) {
        _localState.update { it.copy(bannerMessage = message, errorMessage = null) }
    }

    fun selectTab(tab: MainTab) {
        recordUserActivity()
        _localState.update { it.copy(selectedTab = tab, activeSubScreen = SubScreen.NONE) }
    }

    fun openSubScreen(screen: SubScreen) {
        recordUserActivity()
        _localState.update {
            it.copy(
                activeSubScreen = screen,
                errorMessage = null,
                bannerMessage = null,
                activeSendPayment = if (screen == SubScreen.SEND) null else it.activeSendPayment,
                lastWithdrawPayment = if (screen == SubScreen.WITHDRAW) null else it.lastWithdrawPayment,
                scannedQrPayload = if (screen == SubScreen.RECEIVE) null else it.scannedQrPayload,
                lastReceivedPayment = if (screen == SubScreen.RECEIVE) null else it.lastReceivedPayment
            )
        }
    }

    fun navigateBackFromSubScreen() {
        recordUserActivity()
        _localState.update { it.copy(activeSubScreen = SubScreen.NONE, errorMessage = null) }
    }

    fun selectActivityPayment(paymentId: String?) {
        recordUserActivity()
        _localState.update { it.copy(selectedActivityPaymentId = paymentId) }
    }

    // ---- AUTH & VAULT ----

    fun signUp(
        fullName: String,
        password: String,
        confirmPassword: String,
        addresses: List<Pair<String, String>>,
        enableBiometric: Boolean
    ) {
        if (password != confirmPassword) {
            showError("Passwords do not match.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Encrypting your Solana vault...", errorMessage = null) }
            try {
                repository.createAccount(fullName, password, addresses, enableBiometric)
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        isLoggedIn = true,
                        showSignupNonceSetup = true,
                        selectedTab = MainTab.HOME,
                        activeSubScreen = SubScreen.NONE,
                        bannerMessage = "Vault created. Set up offline nonces below."
                    )
                }
                if (connectivityObserver.isOnline.value) {
                    refreshBalanceSilent()
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Could not create account.")
                }
            }
        }
    }

    fun finishSignupNonceSetup() {
        recordUserActivity()
        _localState.update { it.copy(showSignupNonceSetup = false, errorMessage = null, bannerMessage = null) }
    }

    fun consumeWebFaucetTrigger() {
        _localState.update { it.copy(openWebFaucetTrigger = 0L) }
    }

    fun loginWithPassword(password: String) {
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Deriving key & unlocking vault...", errorMessage = null) }
            try {
                repository.unlockWithPassword(password)
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        isLoggedIn = true,
                        selectedTab = MainTab.HOME,
                        activeSubScreen = SubScreen.NONE
                    )
                }
                if (connectivityObserver.isOnline.value) {
                    refreshBalanceSilent()
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Unlock failed.")
                }
            }
        }
    }

    fun loginWithBiometricSuccess() {
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Unlocking vault...", errorMessage = null) }
            try {
                repository.unlockWithBiometric()
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        isLoggedIn = true,
                        selectedTab = MainTab.HOME,
                        activeSubScreen = SubScreen.NONE
                    )
                }
                if (connectivityObserver.isOnline.value) {
                    refreshBalanceSilent()
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Biometric unlock failed.")
                }
            }
        }
    }

    /**
     * Re-authenticates the user before sensitive actions (Send, Withdraw, Unlocking Vault).
     */
    fun verifyPasswordForAction(password: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            try {
                repository.unlockWithPassword(password)
                onSuccess()
            } catch (e: Exception) {
                onFailure(e.message ?: "Incorrect password.")
            }
        }
    }

    fun verifyBiometricForAction(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            try {
                repository.unlockWithBiometric()
                onSuccess()
            } catch (e: Exception) {
                onFailure(e.message ?: "Biometric authentication failed.")
            }
        }
    }

    fun lockVaultNow() {
        repository.lockVault()
        showBanner("Vault locked. In-memory key wiped.")
    }

    fun logOut() {
        repository.lockVault()
        _localState.update {
            it.copy(
                isLoggedIn = false,
                selectedTab = MainTab.HOME,
                activeSubScreen = SubScreen.NONE,
                activeSendPayment = null,
                lastWithdrawPayment = null,
                scannedQrPayload = null,
                lastReceivedPayment = null,
                selectedActivityPaymentId = null,
                bannerMessage = "Logged out and vault key cleared from memory.",
                errorMessage = null
            )
        }
    }

    // ---- BALANCE & DEPOSIT ----

    fun refreshBalance() {
        if (!connectivityObserver.isOnline.value) {
            showError("You are in Offline Mode. Connect to the internet to refresh Devnet balance.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Syncing Devnet balance...", errorMessage = null) }
            try {
                val lamports = repository.refreshBalance()
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        bannerMessage = "Balance updated: ${SolanaConstants.formatSol(lamports)} SOL"
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Failed to sync balance.")
                }
            }
        }
    }

    private fun refreshBalanceSilent() {
        viewModelScope.launch {
            runCatching { repository.refreshBalance() }
        }
    }

    fun requestDevnetAirdrop() {
        if (!connectivityObserver.isOnline.value) {
            showError("Connect online to get Devnet SOL.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Requesting 1 Devnet SOL...", errorMessage = null) }
            try {
                repository.requestDevnetAirdrop()
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        bannerMessage = "Received 1.00 Devnet SOL!"
                    )
                }
            } catch (_: DevnetFaucetClosedException) {
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        openWebFaucetTrigger = System.currentTimeMillis(),
                        bannerMessage = "Address copied! Claim Devnet SOL at faucet.solana.com, then tap Refresh."
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        openWebFaucetTrigger = System.currentTimeMillis(),
                        bannerMessage = "RPC faucet busy — opening faucet.solana.com with your address copied."
                    )
                }
            }
        }
    }

    // ---- WITHDRAW (ONLINE) ----

    fun executeOnlineWithdraw(destinationAddress: String, amountSol: Double) {
        if (!connectivityObserver.isOnline.value) {
            showError("Withdrawals require an internet connection.")
            return
        }
        val lamports = SolanaConstants.solToLamports(amountSol)
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Signing & confirming on Devnet...", errorMessage = null) }
            try {
                val payment = repository.withdrawOnline(destinationAddress, lamports)
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        lastWithdrawPayment = payment,
                        bannerMessage = "Withdrawal confirmed on Solana Devnet!"
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Withdrawal failed.")
                }
            }
        }
    }

    // ---- SEND (OFFLINE-CAPABLE WITH DURABLE NONCE) ----

    fun signOfflinePayment(receiverAddress: String, amountSol: Double, nonceAddress: String) {
        val lamports = SolanaConstants.solToLamports(amountSol)
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Signing offline with durable nonce...", errorMessage = null) }
            try {
                val payment = repository.createOfflineSendPayment(receiverAddress, lamports, nonceAddress)
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        activeSendPayment = payment,
                        bannerMessage = "Signed offline! Share the QR and 5-digit code with the receiver."
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Offline signing failed.")
                }
            }
        }
    }

    fun regenerateCode(paymentId: String) {
        viewModelScope.launch {
            try {
                val updated = repository.regeneratePaymentCode(paymentId)
                _localState.update {
                    it.copy(
                        activeSendPayment = if (it.activeSendPayment?.paymentId == paymentId) updated else it.activeSendPayment,
                        bannerMessage = "New 5-digit code generated. Previous code is now invalid."
                    )
                }
            } catch (e: Exception) {
                showError(e.message ?: "Unable to regenerate code.")
            }
        }
    }

    // ---- RECEIVE (OFFLINE-CAPABLE) ----

    fun onQrPayloadDetected(rawText: String) {
        recordUserActivity()
        val parsed = SolPayQrPayload.parse(rawText)
        if (parsed == null) {
            showError("Not a valid Sol Pay Devnet payment QR code.")
            return
        }
        _localState.update {
            it.copy(
                scannedQrPayload = parsed,
                lastReceivedPayment = null,
                errorMessage = null,
                bannerMessage = "Payment QR scanned offline. Enter the sender's 5-digit code to accept."
            )
        }
    }

    fun clearScannedPayload() {
        _localState.update { it.copy(scannedQrPayload = null, lastReceivedPayment = null, errorMessage = null) }
    }

    fun unlockReceivedPayment(fiveDigitCode: String) {
        val payload = _localState.value.scannedQrPayload
        if (payload == null) {
            showError("Scan or paste a sender payment QR code first.")
            return
        }
        viewModelScope.launch {
            try {
                val payment = repository.acceptScannedPaymentWithCode(payload, fiveDigitCode)
                _localState.update {
                    it.copy(
                        lastReceivedPayment = payment,
                        scannedQrPayload = null,
                        errorMessage = null,
                        bannerMessage = "Payment accepted offline! Relay to Devnet whenever you're online."
                    )
                }
            } catch (e: Exception) {
                showError(e.message ?: "Could not accept payment.")
            }
        }
    }

    // ---- RELAY / SUBMIT TO DEVNET ----

    fun relayPaymentToNetwork(paymentId: String) {
        if (!connectivityObserver.isOnline.value) {
            showError("You are currently offline. Connect to the internet to submit this payment to Devnet.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Submitting signed payment to Solana Devnet...", errorMessage = null) }
            try {
                val confirmed = repository.relayPaymentToNetwork(paymentId)
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        lastReceivedPayment = if (it.lastReceivedPayment?.paymentId == paymentId) confirmed else it.lastReceivedPayment,
                        bannerMessage = "Payment confirmed on Solana Devnet!"
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Relay failed.")
                }
            }
        }
    }

    // ---- DURABLE NONCES ----

    fun createFiveNonceAccounts() {
        if (!connectivityObserver.isOnline.value) {
            showError("Creating durable nonce accounts requires an internet connection.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Preparing 5 durable nonce accounts...", errorMessage = null) }
            try {
                val created = repository.createNonceAccounts(5) { progress ->
                    _localState.update { it.copy(loadingMessage = progress) }
                }
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        bannerMessage = "Created ${created.size} durable nonce accounts on Devnet!"
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Failed to create nonce accounts.")
                }
            }
        }
    }

    fun refreshNonceAccounts() {
        if (!connectivityObserver.isOnline.value) {
            showError("Refreshing nonces requires an internet connection.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Refreshing nonces from Devnet...", errorMessage = null) }
            try {
                val ready = repository.refreshNonceAccounts { progress ->
                    _localState.update { it.copy(loadingMessage = progress) }
                }
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        bannerMessage = "Nonces synced from Devnet ($ready READY)."
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Failed to refresh nonces.")
                }
            }
        }
    }

    // ---- PROFILE, BIOMETRICS & DEMO MODE ----

    fun updateProfileName(newName: String) {
        viewModelScope.launch {
            try {
                repository.updateProfileName(newName)
                showBanner("Profile name updated.")
            } catch (e: Exception) {
                showError(e.message ?: "Could not update name.")
            }
        }
    }

    fun addSavedAddress(label: String, address: String) {
        viewModelScope.launch {
            try {
                repository.addSavedAddress(label, address)
                showBanner("Saved wallet \"$label\" added.")
            } catch (e: Exception) {
                showError(e.message ?: "Could not add address.")
            }
        }
    }

    fun removeSavedAddress(id: Long) {
        viewModelScope.launch {
            try {
                repository.removeSavedAddress(id)
                showBanner("Saved wallet removed.")
            } catch (e: Exception) {
                showError(e.message ?: "Could not remove address.")
            }
        }
    }

    fun setLoginMode(login: Boolean) {
        _localState.update { it.copy(isLoginMode = login, errorMessage = null, bannerMessage = null) }
    }

    fun toggleDarkMode(enabled: Boolean) {
        _localState.update { it.copy(isDarkMode = enabled) }
        showBanner(if (enabled) "Switched to Dark Mode." else "Switched to Light Mode.")
    }

    fun toggleBiometric(enable: Boolean, passwordForSetup: String? = null) {
        viewModelScope.launch {
            try {
                repository.setBiometricEnabled(enable, passwordForSetup)
                showBanner(if (enable) "Biometric / Passkey unlock enabled." else "Biometric unlock disabled.")
            } catch (e: Exception) {
                showError(e.message ?: "Could not update biometric setting.")
            }
        }
    }

    fun runDemoSetup() {
        if (!connectivityObserver.isOnline.value) {
            showError("Demo Setup needs internet to airdrop Devnet SOL and create nonce accounts.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Starting 1-minute Devnet Demo Setup...", errorMessage = null) }
            try {
                val summary = repository.runDemoSetup { msg ->
                    _localState.update { it.copy(loadingMessage = msg) }
                }
                _localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = null,
                        bannerMessage = summary
                    )
                }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(isLoading = false, loadingMessage = null, errorMessage = e.message ?: "Demo Setup failed.")
                }
            }
        }
    }

    // ---- BACKGROUND AUTO-RELAY SYNC ----

    fun dismissAutoSyncBanner() {
        autoRelaySyncService.dismissBanner()
    }

    fun triggerManualAutoSync() {
        if (!connectivityObserver.isOnline.value) {
            showError("You are offline. Auto-sync will run automatically as soon as internet returns.")
            return
        }
        autoRelaySyncService.triggerManualSync()
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        autoRelaySyncService.setAutoSyncEnabled(enabled)
        showBanner(
            if (enabled) "Background auto-sync enabled. Received payments will relay automatically when online."
            else "Background auto-sync paused. You can still relay payments manually from Activity."
        )
    }

    fun resetDemoData() {
        viewModelScope.launch {
            _localState.update { it.copy(isLoading = true, loadingMessage = "Wiping local vault & demo data...", errorMessage = null) }
            autoRelaySyncService.dismissBanner()
            repository.resetAllDemoData()
            _localState.value = LocalUiState(
                isInitialized = true,
                bannerMessage = "All local vault and demo data has been wiped."
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
    }
}
