package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite

@Composable
fun FullScreenPhotoViewerDialog(
    post: PostItem,
    initialPage: Int = 0,
    onDismiss: () -> Unit,
    onOpenVideoInReels: ((PostItem) -> Unit)? = null,
) {
    val slides = post.effectiveMediaItems
    val safeInitial = initialPage.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial) { slides.size }
    val steganographyManager = LocalSteganographyManager.current
    var xraySlideUrl by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .testTag("fullscreen_photo_viewer"),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val slide = slides[page]
                if (slide.mediaType == MediaType.VIDEO) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val thumb = slide.thumbnailUrl ?: slide.mediaUrl
                        MonogramMediaImage(
                            url = thumb,
                            contentDescription = "Video slide preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (onOpenVideoInReels != null) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenVideoInReels(post)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PureWhite,
                                    contentColor = ObsidianCanvas,
                                ),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.testTag("viewer_open_in_reels_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Watch Full Video in Reels", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    ZoomableFullPhotoSlide(
                        url = slide.mediaUrl,
                        contentDescription = post.caption.ifBlank { "Full screen photo" },
                        onTwoFingerHold = {
                            if (steganographyManager != null) {
                                xraySlideUrl = slide.mediaUrl
                            }
                        },
                    )
                }
            }

            // Top bar overlay
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianCanvas.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                MonogramAvatar(
                    username = post.authorUsername,
                    avatarUrl = post.authorAvatarUrl,
                    size = 34.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${post.authorUsername}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (post.location.isNotBlank()) {
                        Text(
                            text = post.location,
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val currentSlide = slides.getOrNull(pagerState.currentPage)
                if (currentSlide?.mediaType == MediaType.IMAGE && steganographyManager != null) {
                    Surface(
                        onClick = { xraySlideUrl = currentSlide.mediaUrl },
                        color = Color(0x990A0F1D),
                        shape = RoundedCornerShape(999.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF38BDF8).copy(alpha = 0.78f),
                                    Color(0xFFC084FC).copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                        modifier = Modifier.testTag("fullscreen_xray_scan_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(com.example.R.string.stego_xray_pill),
                                tint = Color(0xFF7DD3FC),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(com.example.R.string.stego_xray_pill),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PureWhite,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (slides.size > 1) {
                    Surface(
                        color = ObsidianCanvas.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${slides.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("fullscreen_viewer_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close viewer",
                        tint = PureWhite,
                    )
                }
            }

            // Bottom caption + pager dots
            if (post.caption.isNotBlank() || slides.size > 1) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianCanvas.copy(alpha = 0.78f)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    if (slides.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(slides.size.coerceAtMost(12)) { idx ->
                                val active = idx == pagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .size(if (active) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(if (active) PureWhite else PureWhite.copy(alpha = 0.35f)),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (post.caption.isNotBlank()) {
                        Text(
                            text = post.caption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        val activeXRayUrl = xraySlideUrl
        if (activeXRayUrl != null && steganographyManager != null) {
            StegoXRayScannerDialog(
                postKey = post.id,
                coverImageUrl = activeXRayUrl,
                steganographyManager = steganographyManager,
                onDismiss = { xraySlideUrl = null },
            )
        }
    }
}

@Composable
private fun ZoomableFullPhotoSlide(
    url: String,
    contentDescription: String,
    onTwoFingerHold: () -> Unit = {},
) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .detectTwoFingerHold(key = url, onTrigger = onTwoFingerHold)
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(url) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale > 1.01f) {
                        val maxPan = (nextScale - 1f) * 420f
                        Offset(
                            x = (offset.x + pan.x).coerceIn(-maxPan, maxPan),
                            y = (offset.y + pan.y).coerceIn(-maxPan, maxPan),
                        )
                    } else {
                        Offset.Zero
                    }
                }
            },
    ) {
        MonogramMediaImage(
            url = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
