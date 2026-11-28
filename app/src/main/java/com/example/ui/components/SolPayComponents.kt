package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PaymentDirection
import com.example.data.PaymentEntity
import com.example.data.PaymentStatus
import com.example.solana.SolanaConstants
import com.example.sync.AutoSyncStatus
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.ErrorContainerPlum
import com.example.ui.theme.ErrorPinkPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurple
import com.example.ui.theme.SolPurpleDeep
import com.example.ui.theme.SolVioletGlow
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultBorderBright
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningViolet
import com.example.vault.QrBitmapGenerator

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openDevnetExplorer(context: Context, signature: String) {
    val url = SolanaConstants.explorerTxUrl(signature)
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

fun openSolanaWebFaucet(context: Context, walletAddress: String) {
    copyToClipboard(context, "Sol Pay Devnet Address", walletAddress)
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://faucet.solana.com")))
    }
}

fun shortenAddress(address: String): String =
    if (address.length > 14) "${address.take(6)}...${address.takeLast(5)}" else address

fun formatCountdown(expiresAtMs: Long?, nowMs: Long): String {
    if (expiresAtMs == null) return "--:--"
    val diffSec = ((expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    val mins = diffSec / 60L
    val secs = diffSec % 60L
    return String.format("%02d:%02d", mins, secs)
}

/**
 * Always-visible top telemetry strip displaying DEVNET badge + live ONLINE/OFFLINE status.
 */
@Composable
fun SolPayTopStatusStrip(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    isVaultUnlocked: Boolean? = null,
    onVaultChipClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        // Live Connectivity Badge (ONLINE / OFFLINE MODE)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isOnline) ElevatedVaultCard else ErrorContainerPlum,
            border = BorderStroke(
                1.dp,
                if (isOnline) SolMintAccent.copy(alpha = 0.55f) else ErrorPinkPurple.copy(alpha = 0.7f)
            ),
            modifier = Modifier.testTag("connectivity_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = if (isOnline) "Online" else "Offline Mode",
                    tint = if (isOnline) SolMintAccent else ErrorPinkPurple,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isOnline) "ONLINE" else "OFFLINE MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOnline) SolMintAccent else ErrorPinkPurple,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Optional Vault Lock Status Chip
        if (isVaultUnlocked != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isVaultUnlocked) ElevatedVaultCard else ErrorContainerPlum.copy(alpha = 0.7f),
                border = BorderStroke(
                    1.dp,
                    if (isVaultUnlocked) SolLavender.copy(alpha = 0.5f) else ErrorPinkPurple.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .testTag("vault_status_chip")
                    .then(
                        if (onVaultChipClick != null) Modifier.clickable { onVaultChipClick() } else Modifier
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isVaultUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = if (isVaultUnlocked) "Vault unlocked" else "Vault locked",
                        tint = if (isVaultUnlocked) SolLavender else ErrorPinkPurple,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isVaultUnlocked) "UNLOCKED" else "LOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVaultUnlocked) TextLavender else ErrorPinkPurple
                    )
                }
            }
        }
    }
}

@Composable
fun SubScreenHeader(
    title: String,
    subtitle: String? = null,
    isOnline: Boolean,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SolPayTopStatusStrip(isOnline = isOnline)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepVaultCard)
                    .border(1.dp, VaultBorder, RoundedCornerShape(14.dp))
                    .testTag("back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = SolLavender
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
fun SolPayCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = DeepVaultCard,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            brush = if (highlighted) {
                Brush.linearGradient(listOf(SolPurple, SolLavender, SolMintAccent.copy(alpha = 0.6f)))
            } else {
                Brush.linearGradient(listOf(VaultBorderBright.copy(alpha = 0.65f), VaultBorder))
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun SolPayPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SolPurple,
            contentColor = TextPrimary,
            disabledContainerColor = SolPurpleDeep.copy(alpha = 0.4f),
            disabledContentColor = TextMuted
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun SolPaySecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, if (enabled) SolLavender.copy(alpha = 0.65f) else VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = ElevatedVaultCard.copy(alpha = 0.5f),
            contentColor = SolLavender,
            disabledContentColor = TextMuted
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun SolPayTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    var passwordVisible by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, color = TextMuted.copy(alpha = 0.7f)) }
        } else null,
        singleLine = singleLine,
        isError = isError,
        supportingText = if (!supportingText.isNullOrBlank()) {
            {
                Text(
                    text = supportingText,
                    color = if (isError) ErrorPinkPurple else TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else null,
        visualTransformation = if (isPassword && !passwordVisible) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else keyboardType
        ),
        trailingIcon = {
            when {
                isPassword -> {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                            tint = SolLavender
                        )
                    }
                }
                trailingContent != null -> trailingContent()
            }
        },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SolLavender,
            unfocusedBorderColor = VaultBorder,
            errorBorderColor = ErrorPinkPurple,
            focusedLabelColor = SolLavender,
            unfocusedLabelColor = TextMuted,
            errorLabelColor = ErrorPinkPurple,
            cursorColor = SolLavender,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = ElevatedVaultCard.copy(alpha = 0.55f),
            unfocusedContainerColor = ElevatedVaultCard.copy(alpha = 0.35f),
            errorContainerColor = ErrorContainerPlum.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    )
}

@Composable
fun SolPayBannerHost(
    bannerMessage: String?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = errorMessage ?: bannerMessage
    val isError = errorMessage != null
    AnimatedVisibility(visible = !message.isNullOrBlank(), modifier = modifier) {
        if (!message.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isError) ErrorContainerPlum else ElevatedVaultCard,
                border = BorderStroke(
                    1.2.dp,
                    if (isError) ErrorPinkPurple else SolLavender.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (isError) ErrorPinkPurple else SolMintAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) ErrorPinkPurple else TextLavender,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SolPayLoadingOverlay(
    visible: Boolean,
    message: String?
) {
    if (!visible) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack.copy(alpha = 0.78f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        SolPayCard(
            highlighted = true,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(
                    color = SolLavender,
                    trackColor = VaultBorder,
                    strokeWidth = 3.5.dp,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = message ?: "Working on Solana Devnet...",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun QrCodeFrame(
    content: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 220
) {
    val bitmap = remember(content) { QrBitmapGenerator.generate(content, sizePx = 680) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(SolPurple.copy(alpha = 0.25f), ElevatedVaultCard, SolLavender.copy(alpha = 0.22f))
                )
            )
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(listOf(SolPurple, SolLavender, SolVioletGlow)),
                shape = RoundedCornerShape(22.dp)
            )
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Sol Pay QR Code",
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

@Composable
fun PaymentStatusPill(status: String) {
    val (bg, border, textCol, label) = when (status) {
        PaymentStatus.CONFIRMED -> Quad(
            ElevatedVaultCard,
            SolMintAccent.copy(alpha = 0.7f),
            SolMintAccent,
            "CONFIRMED"
        )
        PaymentStatus.RECEIVED -> Quad(
            SolPurpleDeep.copy(alpha = 0.55f),
            SolLavender,
            SolLavender,
            "RECEIVED"
        )
        PaymentStatus.PENDING -> Quad(
            ElevatedVaultCard,
            WarningViolet.copy(alpha = 0.7f),
            WarningViolet,
            "PENDING"
        )
        PaymentStatus.EXPIRED -> Quad(
            ErrorContainerPlum.copy(alpha = 0.65f),
            ErrorPinkPurple.copy(alpha = 0.75f),
            ErrorPinkPurple,
            "EXPIRED"
        )
        else -> Quad(
            ErrorContainerPlum,
            ErrorPinkPurple,
            ErrorPinkPurple,
            "FAILED"
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textCol,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun PaymentRowCard(
    payment: PaymentEntity,
    nowMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOutgoing = payment.direction == PaymentDirection.OUTGOING || payment.direction == PaymentDirection.WITHDRAW
    val directionLabel = when (payment.direction) {
        PaymentDirection.OUTGOING -> "Offline Send"
        PaymentDirection.INCOMING -> "Offline Receive"
        PaymentDirection.WITHDRAW -> "Online Withdraw"
        else -> "Devnet Deposit"
    }
    val icon = when (payment.direction) {
        PaymentDirection.OUTGOING -> Icons.Filled.NorthEast
        PaymentDirection.INCOMING -> Icons.Filled.SouthWest
        PaymentDirection.WITHDRAW -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.AutoMirrored.Filled.CallReceived
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DeepVaultCard,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("payment_row_${payment.paymentId}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedVaultCard)
                    .border(1.dp, SolLavender.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = directionLabel,
                    tint = if (payment.status == PaymentStatus.CONFIRMED && !isOutgoing) SolMintAccent else SolLavender,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = directionLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    PaymentStatusPill(payment.status)
                }

                val counterparty = if (isOutgoing) {
                    "To ${shortenAddress(payment.receiverAddress)}"
                } else {
                    "From ${shortenAddress(payment.senderAddress)}"
                }
                Text(
                    text = counterparty,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (payment.status == PaymentStatus.PENDING && payment.codeExpiresAtMs != null) {
                    Text(
                        text = "Code expires in ${formatCountdown(payment.codeExpiresAtMs, nowMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningViolet
                    )
                } else if (payment.status == PaymentStatus.RECEIVED) {
                    Text(
                        text = "Waiting to relay to Devnet",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolLavender
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (isOutgoing) "-" else "+"}${SolanaConstants.formatSol(payment.amountLamports)} SOL",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isOutgoing) TextLavender else SolMintAccent
                )
            }
        }
    }
}

/**
 * Mandatory Authentication Gate Dialog (Password + optional BiometricPrompt).
 * Blocks Send QR/Code generation and Withdraw signing until authentication succeeds.
 */
@Composable
fun AuthGateDialog(
    title: String,
    subtitle: String,
    biometricEnabled: Boolean,
    onVerifyPassword: (password: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) -> Unit,
    onVerifyBiometric: (onSuccess: () -> Unit, onFailure: (String) -> Unit) -> Unit,
    onAuthenticated: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepVaultCard,
        titleContentColor = TextPrimary,
        textContentColor = TextLavender,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = SolLavender,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                SolPayTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = "Vault Password",
                    isPassword = true,
                    isError = error != null,
                    supportingText = error,
                    testTag = "auth_gate_password_input"
                )
                if (biometricEnabled && BiometricHelper.isBiometricAvailable(context)) {
                    SolPaySecondaryButton(
                        text = "Use Fingerprint / Passkey",
                        icon = Icons.Filled.Fingerprint,
                        onClick = {
                            BiometricHelper.authenticate(
                                context = context,
                                title = title,
                                subtitle = subtitle,
                                onSuccess = {
                                    onVerifyBiometric(
                                        { onAuthenticated() },
                                        { err -> error = err }
                                    )
                                },
                                onError = { err -> error = err }
                            )
                        },
                        testTag = "auth_gate_biometric_button"
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !checking && password.isNotBlank(),
                onClick = {
                    checking = true
                    error = null
                    onVerifyPassword(
                        password,
                        {
                            checking = false
                            onAuthenticated()
                        },
                        { err ->
                            checking = false
                            error = err
                        }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SolPurple),
                modifier = Modifier.testTag("auth_gate_confirm_button")
            ) {
                Text(if (checking) "Verifying..." else "Authenticate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SolLavender)
            }
        }
    )
}

@Composable
fun CopyableAddressBox(
    label: String,
    address: String,
    onCopied: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ElevatedVaultCard,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    text = address,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = TextLavender,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    copyToClipboard(context, label, address)
                    onCopied()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SolPurpleDeep.copy(alpha = 0.6f))
                    .testTag("copy_address_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy address",
                    tint = SolLavender,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Floating top banner notification driven by AutoRelaySyncService.
 * Shows live non-blocking progress while auto-relaying RECEIVED payments upon regaining internet,
 * and displays a prominent purple-and-mint confirmation banner upon success.
 */
@Composable
fun AutoSyncBannerOverlay(
    syncStatus: AutoSyncStatus,
    onViewConfirmedPayment: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val banner = syncStatus.activeBanner
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = syncStatus.isSyncing,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepVaultCard,
                border = BorderStroke(
                    1.2.dp,
                    Brush.linearGradient(listOf(SolPurple, SolLavender, SolMintAccent.copy(alpha = 0.7f)))
                ),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_sync_progress_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = SolLavender,
                        trackColor = VaultBorder,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Back Online · Auto-Relaying to Devnet",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Submitting ${syncStatus.syncingCount} received payment${if (syncStatus.syncingCount == 1) "" else "s"}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextLavender
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = banner != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            if (banner != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (banner.isError) ErrorContainerPlum else DeepVaultCard,
                    border = BorderStroke(
                        1.5.dp,
                        if (banner.isError) {
                            Brush.linearGradient(listOf(ErrorPinkPurple, ErrorPinkPurple))
                        } else {
                            Brush.linearGradient(listOf(SolPurple, SolLavender, SolMintAccent))
                        }
                    ),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_sync_result_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (banner.isError) ElevatedVaultCard else SolPurpleDeep.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (banner.isError) Icons.Filled.ErrorOutline else Icons.Filled.CloudDone,
                                contentDescription = banner.title,
                                tint = if (banner.isError) ErrorPinkPurple else SolMintAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (banner.isError) ErrorPinkPurple else TextPrimary
                            )
                            Text(
                                text = banner.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (banner.isError) ErrorPinkPurple else TextLavender
                            )
                        }

                        val firstConfirmedId = banner.confirmedPaymentIds.firstOrNull()
                        if (firstConfirmedId != null && !banner.isError) {
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onViewConfirmedPayment(firstConfirmedId)
                                },
                                modifier = Modifier.testTag("auto_sync_view_tx_button")
                            ) {
                                Text("View", color = SolMintAccent, fontWeight = FontWeight.Bold)
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("auto_sync_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss sync banner",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BiometricEnrollDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepVaultCard,
        titleContentColor = TextPrimary,
        textContentColor = TextLavender,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Filled.Fingerprint,
                contentDescription = null,
                tint = SolLavender,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(text = "Set Up Device Lock", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(
                text = "Add a fingerprint, Face ID, or PIN in Android Settings to enable biometric unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = TextLavender
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SolPurple)
            ) {
                Text("Open Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SolLavender)
            }
        }
    )
}
