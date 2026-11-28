package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.solana.SolanaConstants
import com.example.ui.SolPayUiState
import com.example.ui.SubScreen
import com.example.ui.components.PaymentRowCard
import com.example.ui.components.SolPayBannerHost
import com.example.ui.components.SolPayCard
import com.example.ui.components.SolPayTopStatusStrip
import com.example.ui.components.copyToClipboard
import com.example.ui.components.shortenAddress
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.ElevatedVaultCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SolLavender
import com.example.ui.theme.SolMintAccent
import com.example.ui.theme.SolPurple
import com.example.ui.theme.SolPurpleDeep
import com.example.ui.theme.TextLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VoidBlack

@Composable
fun HomeScreen(
    state: SolPayUiState,
    onRefreshBalance: () -> Unit,
    onVaultChipClick: () -> Unit,
    onOpenSubScreen: (SubScreen) -> Unit,
    onOpenAllActivity: () -> Unit,
    onPaymentClick: (String) -> Unit,
    onCopyAddress: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val context = LocalContext.current
    val profile = state.profile ?: return

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SolPayTopStatusStrip(
                isOnline = state.isOnline,
                isVaultUnlocked = state.isVaultUnlocked,
                onVaultChipClick = onVaultChipClick
            )
        }

        item {
            SolPayBannerHost(
                bannerMessage = state.bannerMessage,
                errorMessage = state.errorMessage,
                onDismiss = onDismissBanner
            )
        }

        // Vault Balance Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .border(
                        width = 1.4.dp,
                        brush = Brush.linearGradient(
                            listOf(SolPurple, SolLavender.copy(alpha = 0.8f), SolMintAccent.copy(alpha = 0.45f))
                        ),
                        shape = RoundedCornerShape(26.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_vault_hero),
                    contentDescription = "Vault background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    DeepVaultCard.copy(alpha = 0.72f),
                                    VoidBlack.copy(alpha = 0.90f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = profile.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextLavender
                            )
                            Text(
                                text = if (state.isVaultUnlocked) "Vault Unlocked" else "Vault Locked",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        IconButton(
                            onClick = onRefreshBalance,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElevatedVaultCard.copy(alpha = 0.85f))
                                .border(1.dp, SolLavender.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .testTag("refresh_balance_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh balance",
                                tint = SolLavender
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "BALANCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = SolanaConstants.formatSol(profile.cachedBalanceLamports, 4),
                                style = MaterialTheme.typography.displayLarge,
                                color = TextPrimary,
                                modifier = Modifier.testTag("home_balance_text")
                            )
                            Text(
                                text = "SOL",
                                style = MaterialTheme.typography.headlineSmall,
                                color = SolLavender,
                                modifier = Modifier.padding(bottom = 7.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElevatedVaultCard.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier
                            .clickable {
                                copyToClipboard(context, "Vault Address", profile.publicKey)
                                onCopyAddress()
                            }
                            .testTag("home_copy_vault_address")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = shortenAddress(profile.publicKey),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = TextLavender
                            )
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy vault address",
                                tint = SolLavender,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Four Main Action Buttons (DEPOSIT, SEND, RECEIVE, WITHDRAW)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeroActionTile(
                        title = "DEPOSIT",
                        subtitle = "Address & faucet",
                        icon = Icons.AutoMirrored.Filled.CallReceived,
                        primaryGlow = false,
                        onClick = { onOpenSubScreen(SubScreen.DEPOSIT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_deposit_button")
                    )
                    HeroActionTile(
                        title = "SEND",
                        subtitle = "Offline QR",
                        icon = Icons.Filled.NorthEast,
                        primaryGlow = true,
                        onClick = { onOpenSubScreen(SubScreen.SEND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_send_button")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeroActionTile(
                        title = "RECEIVE",
                        subtitle = "Scan QR",
                        icon = Icons.Filled.QrCodeScanner,
                        primaryGlow = true,
                        onClick = { onOpenSubScreen(SubScreen.RECEIVE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_receive_button")
                    )
                    HeroActionTile(
                        title = "WITHDRAW",
                        subtitle = "On-chain",
                        icon = Icons.AutoMirrored.Filled.CallMade,
                        primaryGlow = false,
                        onClick = { onOpenSubScreen(SubScreen.WITHDRAW) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_withdraw_button")
                    )
                }
            }
        }

        // Recent Activity Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                if (state.payments.isNotEmpty()) {
                    TextButton(onClick = onOpenAllActivity) {
                        Text("See All", color = SolLavender)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = SolLavender,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (state.payments.isEmpty()) {
            item {
                SolPayCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No payments yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextLavender
                        )
                        Text(
                            text = "Your Devnet transfers appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        } else {
            items(state.payments.take(6), key = { it.paymentId }) { payment ->
                PaymentRowCard(
                    payment = payment,
                    nowMs = state.currentTimeMs,
                    onClick = { onPaymentClick(payment.paymentId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    primaryGlow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (primaryGlow) SolPurpleDeep.copy(alpha = 0.52f) else DeepVaultCard,
        border = BorderStroke(
            width = if (primaryGlow) 1.4.dp else 1.dp,
            brush = if (primaryGlow) {
                Brush.linearGradient(listOf(SolPurple, SolLavender))
            } else {
                Brush.linearGradient(listOf(VaultBorder, VaultBorder))
            }
        ),
        modifier = modifier
            .height(104.dp)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (primaryGlow) SolPurple else ElevatedVaultCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (primaryGlow) TextPrimary else SolLavender,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (primaryGlow) TextLavender else TextMuted
                )
            }
        }
    }
}
