package com.example.ui.screens

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.DeepVaultCard
import com.example.ui.theme.SolLavender
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

/**
 * Full-screen animated launch splash playing the bundled Sol Pay intro video (`R.raw.sol_pay_intro`)
 * in its original shape and proportions.
 */
@Composable
fun SolPayIntroScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    var useFallbackAnimation by remember { mutableStateOf(false) }
    var fallbackVisible by remember { mutableStateOf(false) }

    val mediaPlayerHolder = remember { arrayOfNulls<MediaPlayer>(1) }
    val surfaceHolder = remember { arrayOfNulls<Surface>(1) }

    LaunchedEffect(useFallbackAnimation) {
        if (useFallbackAnimation) {
            fallbackVisible = true
            delay(2_200L)
            currentOnFinished()
        } else {
            delay(11_500L)
            currentOnFinished()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayerHolder[0]?.stop()
                mediaPlayerHolder[0]?.release()
            }
            mediaPlayerHolder[0] = null
            runCatching { surfaceHolder[0]?.release() }
            surfaceHolder[0] = null
        }
    }

    val fallbackScale by animateFloatAsState(
        targetValue = if (fallbackVisible) 1f else 0.78f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "intro_fallback_scale"
    )
    val fallbackAlpha by animateFloatAsState(
        targetValue = if (fallbackVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "intro_fallback_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF04090D))
            .clickable { currentOnFinished() }
            .testTag("sol_pay_intro_screen")
    ) {
        if (!useFallbackAnimation) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val textureView = TextureView(ctx)
                    textureView.isOpaque = false
                    textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val surface = Surface(st)
                            surfaceHolder[0] = surface
                            try {
                                val uri = Uri.parse("android.resource://${ctx.packageName}/${R.raw.sol_pay_intro}")
                                val mp = MediaPlayer().apply {
                                    setDataSource(ctx, uri)
                                    setSurface(surface)
                                    isLooping = false
                                    setOnVideoSizeChangedListener { _, videoW, videoH ->
                                        if (videoW > 0 && videoH > 0 && width > 0 && height > 0) {
                                            applyCenterLogoTransform(textureView, width, height, videoW, videoH)
                                        }
                                    }
                                    setOnPreparedListener { player ->
                                        if (player.videoWidth > 0 && player.videoHeight > 0) {
                                            applyCenterLogoTransform(
                                                textureView,
                                                width,
                                                height,
                                                player.videoWidth,
                                                player.videoHeight
                                            )
                                        }
                                        player.start()
                                    }
                                    setOnCompletionListener {
                                        textureView.post { currentOnFinished() }
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        textureView.post { useFallbackAnimation = true }
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerHolder[0] = mp
                            } catch (_: Exception) {
                                useFallbackAnimation = true
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val mp = mediaPlayerHolder[0] ?: return
                            if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                                applyCenterLogoTransform(textureView, width, height, mp.videoWidth, mp.videoHeight)
                            }
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching {
                                mediaPlayerHolder[0]?.stop()
                                mediaPlayerHolder[0]?.release()
                            }
                            mediaPlayerHolder[0] = null
                            runCatching { surfaceHolder[0]?.release() }
                            surfaceHolder[0] = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                    textureView
                }
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_sol_pay_mark),
                contentDescription = "Sol Pay Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(220.dp)
                    .scale(fallbackScale)
                    .alpha(fallbackAlpha)
                    .clip(RoundedCornerShape(36.dp))
            )
        }

        // Subtle Skip button in top-right
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = DeepVaultCard.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, SolLavender.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clickable { currentOnFinished() }
                .testTag("intro_skip_button")
        ) {
            Text(
                text = "Skip",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
    }
}

/**
 * Scales the intro video to its original shape and proportions centered on screen.
 */
private fun applyCenterLogoTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
) {
    val vw = viewWidth.toFloat()
    val vh = viewHeight.toFloat()
    if (videoWidth <= 0 || videoHeight <= 0) return
    val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
    val viewAspect = vw / vh

    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        scaleX = 1.0f
        scaleY = viewAspect / videoAspect
    } else {
        scaleX = videoAspect / viewAspect
        scaleY = 1.0f
    }

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
    textureView.setTransform(matrix)
}
