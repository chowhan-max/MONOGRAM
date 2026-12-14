package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrandedMediaExporter
import com.example.domain.MediaType
import com.example.domain.PublicProfile
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.ShareSheetState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharePostBottomSheet(
    state: ShareSheetState,
    currentUserId: String,
    onDismiss: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSendToUser: (PublicProfile) -> Unit,
) {
    val post = state.postToShare ?: return
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    val scope = rememberCoroutineScope()
    var includeWatermark by remember(post.id) { mutableStateOf(true) }
    var isExportingExternal by remember(post.id) { mutableStateOf(false) }
    var exportProgress by remember(post.id) { mutableIntStateOf(0) }
    var exportError by remember(post.id) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isExportingExternal) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.share_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 12.dp),
            )

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Send to @username…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_recipient_search"),
            )

            Spacer(Modifier.height(12.dp))

            val candidates = state.recipients.filterNot { it.id == currentUserId }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp),
            ) {
                when {
                    state.isLoadingRecipients -> {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .size(26.dp)
                                .align(Alignment.Center),
                        )
                    }
                    candidates.isEmpty() -> {
                        Text(
                            text = "No other accounts found yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(candidates, key = { it.id }) { user ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, extendedColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        MonogramAvatar(
                                            username = user.username,
                                            avatarUrl = user.avatarUrl,
                                            size = 36.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = "@${user.username}",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = { onSendToUser(user) },
                                            enabled = state.sendingToUserId == null,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.testTag("share_send_to_${user.username}"),
                                        ) {
                                            if (state.sendingToUserId == user.id) {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            } else {
                                                Text("Send")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = extendedColors.hairline)
            Spacer(Modifier.height(10.dp))

            // Branded Liquid Glass Watermark & Reel End-Card Toggle
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, extendedColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isExportingExternal) { includeWatermark = !includeWatermark }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.share_watermark_toggle),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.share_watermark_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = includeWatermark,
                        enabled = !isExportingExternal,
                        onCheckedChange = { includeWatermark = it },
                        modifier = Modifier.testTag("share_watermark_switch"),
                    )
                }
            }

            if (isExportingExternal) {
                Spacer(Modifier.height(10.dp))
                val isVideo = post.mediaType == MediaType.VIDEO || post.hasVideo
                Text(
                    text = if (isVideo) {
                        stringResource(R.string.share_exporting_reel, exportProgress)
                    } else {
                        stringResource(R.string.share_exporting_photo)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (exportProgress.coerceIn(5, 100) / 100f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!exportError.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = exportError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                enabled = !isExportingExternal,
                onClick = {
                    isExportingExternal = true
                    exportProgress = 10
                    exportError = null
                    val caption = buildString {
                        append("Monogram • @${post.authorUsername}")
                        if (post.caption.isNotBlank()) append("\n${post.caption}")
                    }
                    scope.launch {
                        val isVideo = post.mediaType == MediaType.VIDEO || post.hasVideo
                        val mediaSource = if (isVideo) {
                            post.primaryVideoSlide?.mediaUrl ?: post.mediaUrl
                        } else {
                            post.mediaUrl
                        }
                        val exportResult = if (isVideo) {
                            BrandedMediaExporter.exportBrandedReel(
                                context = context,
                                videoSource = mediaSource,
                                username = post.authorUsername,
                                includeWatermark = includeWatermark,
                                onProgress = { pct -> exportProgress = pct },
                            )
                        } else {
                            BrandedMediaExporter.exportWatermarkedPhoto(
                                context = context,
                                imageSource = mediaSource,
                                username = post.authorUsername,
                                includeWatermark = includeWatermark,
                            )
                        }
                        isExportingExternal = false
                        exportResult.onSuccess { file ->
                            BrandedMediaExporter.shareFileExternally(
                                context = context,
                                file = file,
                                mimeType = if (isVideo) "video/mp4" else "image/jpeg",
                                caption = caption,
                            )
                            onDismiss()
                        }.onFailure {
                            // Graceful text fallback so share never dead-ends
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$caption\n$mediaSource")
                            }
                            context.startActivity(Intent.createChooser(intent, "Share post"))
                            onDismiss()
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_external_button"),
            ) {
                if (isExportingExternal) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.share_external_cta))
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
