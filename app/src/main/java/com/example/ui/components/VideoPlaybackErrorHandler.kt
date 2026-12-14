package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import com.example.R
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.PureWhite
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException

/**
 * Multi-stage automatic recovery ladder executed before surfacing an error HUD.
 */
enum class VideoRecoveryStage {
    PRIMARY_CACHED_STREAM,
    UNCACHED_REFRESHED_STREAM,
    BARE_HEADERS_STREAM,
    LOCAL_DOWNLOAD_AND_PLAY,
}

enum class VideoErrorCategory {
    OFFLINE,
    TIMEOUT,
    EXPIRED_OR_NOT_FOUND,
    ACCESS_DENIED,
    HOST_UNREACHABLE,
    INVALID_MEDIA,
    DECODER_ERROR,
    UNKNOWN,
}

data class VideoPlaybackError(
    val category: VideoErrorCategory,
    val httpCode: Int? = null,
    val errorCodeLabel: String,
    val userTitle: String,
    val userHint: String,
    val isTransientAutoRetryable: Boolean,
    val canTryDownloadFallback: Boolean,
    val canOpenExternally: Boolean,
)

class MonogramHttpException(
    val responseCode: Int,
    val contentType: String? = null,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

object VideoFileValidator {
    fun isLikelyValidVideoFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 1024L) return false
        val header = ByteArray(64)
        val readCount = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrElse { return false }
        if (readCount < 12) return false

        val prefixText = String(header, 0, readCount, Charsets.ISO_8859_1)
            .trimStart()
            .lowercase()
        if (prefixText.startsWith("<!doc") ||
            prefixText.startsWith("<html") ||
            prefixText.startsWith("<head") ||
            prefixText.startsWith("<body") ||
            prefixText.startsWith("<?xml") ||
            prefixText.startsWith("<error") ||
            prefixText.startsWith("{")
        ) {
            return false
        }

        // ISO-BMFF (MP4/MOV/3GP/M4V): ftyp/moov/mdat/wide/free at offset 4
        val boxType = String(header, 4, 4, Charsets.ISO_8859_1)
        if (boxType in setOf("ftyp", "moov", "mdat", "wide", "free", "skip", "pnot")) {
            return true
        }
        // Matroska / WebM: 1A 45 DF A3
        if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) {
            return true
        }
        // AVI / RIFF
        if (prefixText.startsWith("riff")) return true
        // FLV
        if (prefixText.startsWith("flv")) return true
        // Ogg
        if (prefixText.startsWith("oggs")) return true
        // MPEG-TS sync byte
        if (header[0] == 0x47.toByte()) return true

        // Allow binary files larger than 4 KB that didn't match HTML/XML/JSON error prefixes
        return file.length() > 4096L
    }
}

object VideoErrorClassifier {

    fun isNetworkOnline(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    @OptIn(UnstableApi::class)
    fun classify(
        context: Context,
        error: PlaybackException?,
        rawUrl: String,
        streamResolutionFailed: Boolean = false,
        resolutionHttpCode: Int? = null,
    ): VideoPlaybackError {
        val hasHttpUrl = rawUrl.startsWith("http://", ignoreCase = true) ||
            rawUrl.startsWith("https://", ignoreCase = true)
        val isOnline = isNetworkOnline(context)

        if (!isOnline && hasHttpUrl) {
            return VideoPlaybackError(
                category = VideoErrorCategory.OFFLINE,
                errorCodeLabel = "OFFLINE",
                userTitle = context.getString(R.string.video_err_offline_title),
                userHint = context.getString(R.string.video_err_offline_hint),
                isTransientAutoRetryable = true,
                canTryDownloadFallback = false,
                canOpenExternally = false,
            )
        }

        if (streamResolutionFailed) {
            return when (resolutionHttpCode) {
                404, 410 -> VideoPlaybackError(
                    category = VideoErrorCategory.EXPIRED_OR_NOT_FOUND,
                    httpCode = resolutionHttpCode,
                    errorCodeLabel = "HTTP $resolutionHttpCode",
                    userTitle = context.getString(R.string.video_err_expired_title),
                    userHint = context.getString(R.string.video_err_expired_hint),
                    isTransientAutoRetryable = false,
                    canTryDownloadFallback = false,
                    canOpenExternally = hasHttpUrl,
                )
                401, 403, 429 -> VideoPlaybackError(
                    category = VideoErrorCategory.ACCESS_DENIED,
                    httpCode = resolutionHttpCode,
                    errorCodeLabel = "HTTP $resolutionHttpCode",
                    userTitle = context.getString(R.string.video_err_access_title),
                    userHint = context.getString(R.string.video_err_access_hint),
                    isTransientAutoRetryable = true,
                    canTryDownloadFallback = hasHttpUrl,
                    canOpenExternally = hasHttpUrl,
                )
                else -> VideoPlaybackError(
                    category = VideoErrorCategory.HOST_UNREACHABLE,
                    httpCode = resolutionHttpCode,
                    errorCodeLabel = "RESOLVE",
                    userTitle = context.getString(R.string.video_err_unreachable_title),
                    userHint = context.getString(R.string.video_err_unreachable_hint),
                    isTransientAutoRetryable = true,
                    canTryDownloadFallback = hasHttpUrl,
                    canOpenExternally = hasHttpUrl,
                )
            }
        }

        if (error == null) {
            return VideoPlaybackError(
                category = VideoErrorCategory.UNKNOWN,
                errorCodeLabel = "STREAM",
                userTitle = context.getString(R.string.video_playback_error),
                userHint = context.getString(R.string.video_err_generic_hint),
                isTransientAutoRetryable = true,
                canTryDownloadFallback = hasHttpUrl,
                canOpenExternally = hasHttpUrl,
            )
        }

        val causes = buildList {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 10) {
                add(current)
                current = current.cause
                depth++
            }
        }

        val monogramHttp = causes.filterIsInstance<MonogramHttpException>().firstOrNull()
        val media3Http = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        val httpCode = monogramHttp?.responseCode ?: media3Http?.responseCode

        if (httpCode != null) {
            return when (httpCode) {
                404, 410 -> VideoPlaybackError(
                    category = VideoErrorCategory.EXPIRED_OR_NOT_FOUND,
                    httpCode = httpCode,
                    errorCodeLabel = "HTTP $httpCode",
                    userTitle = context.getString(R.string.video_err_expired_title),
                    userHint = context.getString(R.string.video_err_expired_hint),
                    isTransientAutoRetryable = false,
                    canTryDownloadFallback = false,
                    canOpenExternally = hasHttpUrl,
                )
                401, 403, 429 -> VideoPlaybackError(
                    category = VideoErrorCategory.ACCESS_DENIED,
                    httpCode = httpCode,
                    errorCodeLabel = "HTTP $httpCode",
                    userTitle = context.getString(R.string.video_err_access_title),
                    userHint = context.getString(R.string.video_err_access_hint),
                    isTransientAutoRetryable = true,
                    canTryDownloadFallback = hasHttpUrl,
                    canOpenExternally = hasHttpUrl,
                )
                in 500..599 -> VideoPlaybackError(
                    category = VideoErrorCategory.HOST_UNREACHABLE,
                    httpCode = httpCode,
                    errorCodeLabel = "HTTP $httpCode",
                    userTitle = context.getString(R.string.video_err_unreachable_title),
                    userHint = context.getString(R.string.video_err_unreachable_hint),
                    isTransientAutoRetryable = true,
                    canTryDownloadFallback = hasHttpUrl,
                    canOpenExternally = hasHttpUrl,
                )
                else -> VideoPlaybackError(
                    category = VideoErrorCategory.INVALID_MEDIA,
                    httpCode = httpCode,
                    errorCodeLabel = "HTTP $httpCode",
                    userTitle = context.getString(R.string.video_err_invalid_title),
                    userHint = context.getString(R.string.video_err_invalid_hint),
                    isTransientAutoRetryable = false,
                    canTryDownloadFallback = hasHttpUrl,
                    canOpenExternally = hasHttpUrl,
                )
            }
        }

        if (monogramHttp?.contentType != null ||
            causes.any {
                it is HttpDataSource.InvalidContentTypeException ||
                    it is UnrecognizedInputFormatException ||
                    it is ParserException
            }
        ) {
            return VideoPlaybackError(
                category = VideoErrorCategory.INVALID_MEDIA,
                errorCodeLabel = "FORMAT",
                userTitle = context.getString(R.string.video_err_invalid_title),
                userHint = context.getString(R.string.video_err_invalid_hint),
                isTransientAutoRetryable = false,
                canTryDownloadFallback = hasHttpUrl,
                canOpenExternally = hasHttpUrl,
            )
        }

        if (causes.any { it is MediaCodecRenderer.DecoderInitializationException } ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        ) {
            return VideoPlaybackError(
                category = VideoErrorCategory.DECODER_ERROR,
                errorCodeLabel = "CODEC",
                userTitle = context.getString(R.string.video_err_codec_title),
                userHint = context.getString(R.string.video_err_codec_hint),
                isTransientAutoRetryable = false,
                canTryDownloadFallback = hasHttpUrl,
                canOpenExternally = hasHttpUrl,
            )
        }

        if (causes.any { it is SocketTimeoutException || it is InterruptedIOException } ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        ) {
            return VideoPlaybackError(
                category = VideoErrorCategory.TIMEOUT,
                errorCodeLabel = "TIMEOUT",
                userTitle = context.getString(R.string.video_err_timeout_title),
                userHint = context.getString(R.string.video_err_timeout_hint),
                isTransientAutoRetryable = true,
                canTryDownloadFallback = hasHttpUrl,
                canOpenExternally = hasHttpUrl,
            )
        }

        if (causes.any { it is UnknownHostException || it is ConnectException || it is SSLException } ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        ) {
            return VideoPlaybackError(
                category = VideoErrorCategory.HOST_UNREACHABLE,
                errorCodeLabel = "NETWORK",
                userTitle = context.getString(R.string.video_err_unreachable_title),
                userHint = context.getString(R.string.video_err_unreachable_hint),
                isTransientAutoRetryable = true,
                canTryDownloadFallback = hasHttpUrl,
                canOpenExternally = hasHttpUrl,
            )
        }

        return VideoPlaybackError(
            category = VideoErrorCategory.UNKNOWN,
            errorCodeLabel = error.errorCodeName.removePrefix("ERROR_CODE_").take(14),
            userTitle = context.getString(R.string.video_playback_error),
            userHint = context.getString(R.string.video_err_generic_hint),
            isTransientAutoRetryable = true,
            canTryDownloadFallback = hasHttpUrl,
            canOpenExternally = hasHttpUrl,
        )
    }
}

/**
 * Shared OkHttp streaming DataSource for Media3 ExoPlayer.
 * Eliminates HttpURLConnection failures (HTTP/2 drops, cross-protocol redirects,
 * SNI/TLS mismatches, and chunked CDN disconnects) while supporting dynamic request headers
 * and instant cache-bypass toggles on recovery stages.
 */
@OptIn(UnstableApi::class)
class MonogramOkHttpDataSourceFactory(
    private val client: OkHttpClient = sharedStreamingClient,
) : DataSource.Factory {
    private val dynamicHeaders = AtomicReference<Map<String, String>>(emptyMap())

    fun setRequestHeaders(headers: Map<String, String>) {
        dynamicHeaders.set(headers.toMap())
    }

    override fun createDataSource(): DataSource {
        return MonogramOkHttpDataSource(client, dynamicHeaders)
    }

    companion object {
        val sharedStreamingClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}

@OptIn(UnstableApi::class)
private class MonogramOkHttpDataSource(
    private val client: OkHttpClient,
    private val dynamicHeaders: AtomicReference<Map<String, String>>,
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentDataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = 0L
    private var bytesRead: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        transferInitializing(dataSpec)

        val headers = dynamicHeaders.get()
        val hasRange = dataSpec.position > 0L || dataSpec.length != C.LENGTH_UNSET.toLong()
        var activeResponse = executeRequest(dataSpec, headers, includeRange = hasRange)

        // If a CDN rejects Range: bytes=0-... with 416 on an initial open, retry without Range.
        if (activeResponse.code == 416 && dataSpec.position == 0L && hasRange) {
            activeResponse.close()
            activeResponse = executeRequest(dataSpec, headers, includeRange = false)
        }

        response = activeResponse
        val code = activeResponse.code
        val contentType = activeResponse.header("Content-Type")?.lowercase()

        if (code == 416 && dataSpec.position > 0L) {
            closeConnectionQuietly()
            // EOF reached on seek beyond length
            throw MonogramHttpException(code, contentType, "HTTP 416 Range Not Satisfiable")
        }

        if (!activeResponse.isSuccessful) {
            closeConnectionQuietly()
            throw MonogramHttpException(
                responseCode = code,
                contentType = contentType,
                message = "Stream returned HTTP $code",
            )
        }

        if (contentType != null && (
                contentType.contains("text/html") ||
                    contentType.contains("application/json") ||
                    contentType.contains("application/xml") ||
                    contentType.contains("text/xml")
                )
        ) {
            closeConnectionQuietly()
            throw MonogramHttpException(
                responseCode = code,
                contentType = contentType,
                message = "Expected video stream, got $contentType",
            )
        }

        val body = activeResponse.body ?: run {
            closeConnectionQuietly()
            throw IOException("Empty HTTP response body")
        }

        val stream = body.byteStream()
        responseStream = stream

        // If server ignored Range and returned 200 OK while position > 0, skip forward.
        if (code == 200 && dataSpec.position > 0L) {
            skipFully(stream, dataSpec.position)
        }

        val contentLength = body.contentLength()
        bytesToRead = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength >= 0L -> {
                if (code == 200 && dataSpec.position > 0L) {
                    (contentLength - dataSpec.position).coerceAtLeast(0L)
                } else {
                    contentLength
                }
            }
            else -> C.LENGTH_UNSET.toLong()
        }
        bytesRead = 0L
        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    private fun executeRequest(
        dataSpec: DataSpec,
        headers: Map<String, String>,
        includeRange: Boolean,
    ): Response {
        val builder = Request.Builder().url(dataSpec.uri.toString())
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                builder.header(k, v)
            }
        }
        dataSpec.httpRequestHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                builder.header(k, v)
            }
        }
        if (includeRange) {
            val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                val end = dataSpec.position + dataSpec.length - 1L
                "bytes=${dataSpec.position}-$end"
            } else {
                "bytes=${dataSpec.position}-"
            }
            builder.header("Range", rangeHeader)
        }
        if (dataSpec.httpMethod == DataSpec.HTTP_METHOD_HEAD) {
            builder.head()
        } else {
            builder.get()
        }
        return client.newCall(builder.build()).execute()
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(4096)
        while (remaining > 0L) {
            val read = stream.read(skipBuf, 0, minOf(remaining, skipBuf.size.toLong()).toInt())
            if (read == -1) throw EOFException("Stream ended before requested offset")
            remaining -= read
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        }
        val toRead = if (bytesToRead == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesToRead - bytesRead).toInt()
        }
        val stream = responseStream ?: return C.RESULT_END_OF_INPUT
        val read = try {
            stream.read(buffer, offset, toRead)
        } catch (e: IOException) {
            throw e
        }
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? {
        val networkUrl = response?.request?.url?.toString()
        return if (!networkUrl.isNullOrBlank()) Uri.parse(networkUrl) else currentDataSpec?.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return response?.headers?.toMultimap() ?: emptyMap()
    }

    override fun close() {
        currentDataSpec = null
        closeConnectionQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeConnectionQuietly() {
        runCatching { responseStream?.close() }
        runCatching { response?.close() }
        responseStream = null
        response = null
    }
}

/**
 * Allows an existing ExoPlayer instance to cleanly bypass SimpleCache whenever
 * cache-related corruption/locking is suspected or a recovery stage requests direct HTTP.
 */
@OptIn(UnstableApi::class)
class BypassableVideoDataSourceFactory(
    private val cachedFactory: DataSource.Factory,
    private val directFactory: DataSource.Factory,
    private val bypassCacheFlag: AtomicBoolean,
) : DataSource.Factory {
    override fun createDataSource(): DataSource {
        return if (bypassCacheFlag.get()) {
            directFactory.createDataSource()
        } else {
            cachedFactory.createDataSource()
        }
    }
}

/**
 * Sleek Clear Liquid Glass video error & recovery HUD replacing flat dead-end errors.
 * Compact enough to fit cleanly inside landscape (16:9), square (1:1), and portrait (9:16) frames.
 */
@Composable
fun VideoErrorOverlay(
    error: VideoPlaybackError,
    rawMediaUrl: String,
    isAttemptingDownloadFallback: Boolean,
    onRetry: () -> Unit,
    onTryDownloadFallback: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "video_error",
) {
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current

    val icon: ImageVector = when (error.category) {
        VideoErrorCategory.OFFLINE -> Icons.Filled.CloudOff
        VideoErrorCategory.TIMEOUT -> Icons.Filled.Schedule
        VideoErrorCategory.EXPIRED_OR_NOT_FOUND -> Icons.Filled.VideocamOff
        else -> Icons.Filled.ErrorOutline
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.42f),
                        Color.Black.copy(alpha = 0.64f),
                        Color.Black.copy(alpha = 0.50f),
                    ),
                ),
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        MonogramGlassCard(
            elevated = true,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LiquidGlassIconBadge(
                        icon = icon,
                        contentDescription = error.userTitle,
                        size = 38.dp,
                        iconSize = 18.dp,
                        accentTint = extendedColors.likeCrimson,
                        shape = RoundedCornerShape(13.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = error.userTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = error.errorCodeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.68f),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = error.userHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.86f),
                    textAlign = TextAlign.Start,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MonogramGlassPill(
                        onClick = onRetry,
                        selected = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${testTagPrefix}_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.video_retry_cta),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (onTryDownloadFallback != null && error.canTryDownloadFallback && !isAttemptingDownloadFallback) {
                        MonogramGlassPill(
                            onClick = onTryDownloadFallback,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_download_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.video_save_play_cta),
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (error.canOpenExternally &&
                        (rawMediaUrl.startsWith("https://", ignoreCase = true) ||
                            rawMediaUrl.startsWith("http://", ignoreCase = true))
                    ) {
                        MonogramGlassPill(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawMediaUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }.onFailure { err ->
                                    Log.w("VideoErrorOverlay", "Could not open video externally: ${err.message}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_open_browser_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.video_open_browser_cta),
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
