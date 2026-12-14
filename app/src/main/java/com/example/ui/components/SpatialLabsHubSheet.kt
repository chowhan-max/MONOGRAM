package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite

/**
 * Clear Liquid Glass unified Spatial Labs launcher sheet.
 * Every row launches a real, live Monogram spatial/hardware module.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpatialLabsHubSheet(
    onDismiss: () -> Unit,
    onOpenAmbientLight: () -> Unit,
    onOpenShakeSerendipity: () -> Unit,
    onOpenOfflineMesh: () -> Unit,
    onOpenDigitalTwin: () -> Unit,
    onOpenSilentBeam: () -> Unit,
    onOpenHandshakeQr: () -> Unit,
    onOpenSwarmAudio: () -> Unit,
    onOpenAlgorithmTuning: () -> Unit,
    onTriggerFluidPulse: () -> Unit,
    onOpenOpticalLens: () -> Unit = {},
    onOpenBinauralRadar: () -> Unit = {},
    onOpenLiveCanvas: () -> Unit = {},
    onOpenAiDirector: () -> Unit = {},
    onOpenHapticOrb: () -> Unit = {},
    onOpenLiFi: () -> Unit = {},
    onOpenRamPhantom: () -> Unit = {},
    onOpenLivePpg: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianCanvas.copy(alpha = 0.96f),
        contentColor = PureWhite,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("spatial_labs_hub_sheet"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = CircleShape,
                    color = PureWhite.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.28f)),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.spatial_labs_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite,
                    )
                    Text(
                        text = stringResource(R.string.spatial_labs_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF34D399).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("spatial_labs_fps_badge"),
                ) {
                    Text(
                        text = stringResource(R.string.labs_badge_fps),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                ProfileGlassIconPill(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("spatial_labs_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.spatial_labs_close_cd),
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            MonogramGlassCard(
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.WbTwilight,
                        accent = Color(0xFFFBBF24),
                        title = stringResource(R.string.ambient_light_title),
                        subtitle = "Auto-adapt glass refraction & twilight warmth",
                        badge = "LUX",
                        tag = "labs_ambient_light_row",
                        onClick = {
                            onDismiss()
                            onOpenAmbientLight()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Shuffle,
                        accent = Color(0xFF38BDF8),
                        title = stringResource(R.string.shake_serendipity_title),
                        subtitle = "Shake wrist for motion drops & kinetic shuffle",
                        badge = "G-FORCE",
                        tag = "labs_shake_serendipity_row",
                        onClick = {
                            onDismiss()
                            onOpenShakeSerendipity()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Sensors,
                        accent = Color(0xFF34D399),
                        title = "Offline Mesh P2P",
                        subtitle = "Zero-internet nearby peer discovery & rooms",
                        badge = "MESH",
                        tag = "labs_offline_mesh_row",
                        onClick = {
                            onDismiss()
                            onOpenOfflineMesh()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Psychology,
                        accent = Color(0xFF818CF8),
                        title = "3D Digital Twin",
                        subtitle = "On-device neural creator proxy & Q&A",
                        badge = "NEURAL",
                        tag = "labs_digital_twin_row",
                        onClick = {
                            onDismiss()
                            onOpenDigitalTwin()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.GraphicEq,
                        accent = Color(0xFFC084FC),
                        title = "Ultrasonic Silent Beam",
                        subtitle = "18-20 kHz acoustic key & profile exchange",
                        badge = "AUDIO",
                        tag = "labs_silent_beam_row",
                        onClick = {
                            onDismiss()
                            onOpenSilentBeam()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.SurroundSound,
                        accent = Color(0xFFFB7185),
                        title = "Swarm Audio Sync",
                        subtitle = "Multi-phone spatial speakers & synced strobe",
                        badge = "SYNC",
                        tag = "labs_swarm_audio_row",
                        onClick = {
                            onDismiss()
                            onOpenSwarmAudio()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.QrCode2,
                        accent = PureWhite,
                        title = "QR / NFC Handshake",
                        subtitle = "Cryptographic identity card & instant verify",
                        badge = "E2EE",
                        tag = "labs_handshake_qr_row",
                        onClick = {
                            onDismiss()
                            onOpenHandshakeQr()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Tune,
                        accent = Color(0xFF38BDF8),
                        title = "Algorithm Dial Tuning",
                        subtitle = "Control chronological vs discovery ranking",
                        badge = "FEED",
                        tag = "labs_algorithm_row",
                        onClick = {
                            onDismiss()
                            onOpenAlgorithmTuning()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Waves,
                        accent = Color(0xFF67E8F9),
                        title = "Fluid Physics Slosh",
                        subtitle = "Send live mercury wave impulse across glass",
                        badge = "PULSE",
                        tag = "labs_fluid_pulse_row",
                        onClick = {
                            onTriggerFluidPulse()
                            onDismiss()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.LensBlur,
                        accent = Color(0xFF7DD3FC),
                        title = stringResource(R.string.labs_optical_lens_title),
                        subtitle = stringResource(R.string.labs_optical_lens_sub),
                        badge = "3D LENS",
                        tag = "labs_optical_lens_row",
                        onClick = {
                            onDismiss()
                            onOpenOpticalLens()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Radar,
                        accent = Color(0xFF34D399),
                        title = stringResource(R.string.labs_binaural_radar_title),
                        subtitle = stringResource(R.string.labs_binaural_radar_sub),
                        badge = "RADAR",
                        tag = "labs_binaural_radar_row",
                        onClick = {
                            onDismiss()
                            onOpenBinauralRadar()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Draw,
                        accent = Color(0xFF38BDF8),
                        title = stringResource(R.string.labs_live_canvas_title),
                        subtitle = stringResource(R.string.labs_live_canvas_sub),
                        badge = "CANVAS",
                        tag = "labs_live_canvas_row",
                        onClick = {
                            onDismiss()
                            onOpenLiveCanvas()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.MovieFilter,
                        accent = Color(0xFFA78BFA),
                        title = stringResource(R.string.labs_ai_director_title),
                        subtitle = stringResource(R.string.labs_ai_director_sub),
                        badge = "AI CUT",
                        tag = "labs_ai_director_row",
                        onClick = {
                            onDismiss()
                            onOpenAiDirector()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.TouchApp,
                        accent = Color(0xFFC084FC),
                        title = stringResource(R.string.labs_haptic_orb_title),
                        subtitle = stringResource(R.string.labs_haptic_orb_sub),
                        badge = "HAPTIC",
                        tag = "labs_haptic_orb_row",
                        onClick = {
                            onDismiss()
                            onOpenHapticOrb()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Bolt,
                        accent = Color(0xFF38BDF8),
                        title = stringResource(R.string.labs_lifi_title),
                        subtitle = stringResource(R.string.labs_lifi_sub),
                        badge = "OOK LED",
                        tag = "labs_lifi_row",
                        onClick = {
                            onDismiss()
                            onOpenLiFi()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.VisibilityOff,
                        accent = Color(0xFFFB7185),
                        title = stringResource(R.string.labs_ram_phantom_title),
                        subtitle = stringResource(R.string.labs_ram_phantom_sub),
                        badge = "0B RAM",
                        tag = "labs_ram_phantom_row",
                        onClick = {
                            onDismiss()
                            onOpenRamPhantom()
                        },
                    )
                    SpatialLabLauncherRow(
                        icon = Icons.Filled.Favorite,
                        accent = Color(0xFFFB7185),
                        title = stringResource(R.string.labs_live_ppg_title),
                        subtitle = stringResource(R.string.labs_live_ppg_sub),
                        badge = "PPG BIO",
                        tag = "labs_live_ppg_row",
                        showDivider = false,
                        onClick = {
                            onDismiss()
                            onOpenLivePpg()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpatialLabLauncherRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badge: String,
    tag: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag(tag),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PureWhite.copy(alpha = 0.08f),
                border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.16f)),
            ) {
                Text(
                    text = badge,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = PureWhite.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .size(width = 0.dp, height = 0.75.dp)
                    .clip(RoundedCornerShape(1.dp)),
            )
        }
    }
}
