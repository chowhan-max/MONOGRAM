package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.GoFileStreamResolver
import com.example.data.ResolvedMediaStream
import com.example.domain.TimeFormatters
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val PLAYER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

@OptIn(UnstableApi::class)
object MonogramVideoCache {
    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L
    private const val PREFETCH_BYTES = 512L * 1024L

    @Volatile
    private var simpleCache: SimpleCache? = null
    private val prefetchedKeys = ConcurrentHashMap.newKeySet<String>()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun get(context: Context): SimpleCache {
        simpleCache?.let { return it }
        return synchronized(this) {
            simpleCache ?: run {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, "monogram_video_cache").apply { mkdirs() }
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appCtx)
                SimpleCache(dir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    private val fallbackHttpClient get() = MonogramOkHttpDataSourceFactory.sharedStreamingClient

    private fun fallbackDir(context: Context): File =
        File(context.applicationContext.cacheDir, "monogram_video_files").apply { mkdirs() }

    private fun keyHash(rawUrl: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(rawUrl.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    fun getLocalFallbackFile(context: Context, rawUrl: String): File? {
        if (!rawUrl.startsWith("http", ignoreCase = true)) return null
        val file = File(fallbackDir(context), "${keyHash(rawUrl)}.mp4")
        if (!file.exists()) return null
        if (!VideoFileValidator.isLikelyValidVideoFile(file)) {
            runCatching { file.delete() }
            return null
        }
        return file
    }

    /**
     * Seeds a freshly uploaded MP4 into local playback cache so the author can play
     * their brand-new video instantaneously with zero CDN cold-start failure.
     */
    fun seedLocalVideo(context: Context, rawUrl: String, sourceFile: File) {
        if (!rawUrl.startsWith("http", ignoreCase = true) ||
            !VideoFileValidator.isLikelyValidVideoFile(sourceFile)
        ) return
        runCatching {
            val dir = fallbackDir(context)
            trimFallbackDirIfNeeded(dir)
            val target = File(dir, "${keyHash(rawUrl)}.mp4")
            sourceFile.copyTo(target, overwrite = true)
        }
    }

    fun evict(context: Context, rawUrl: String) {
        prefetchedKeys.remove(rawUrl)
        runCatching { get(context).removeResource(rawUrl) }
    }

    fun evictAll(context: Context, rawUrl: String) {
        evict(context, rawUrl)
        GoFileStreamResolver.invalidate(rawUrl)
        if (rawUrl.startsWith("http", ignoreCase = true)) {
            val dir = fallbackDir(context)
            runCatching { File(dir, "${keyHash(rawUrl)}.mp4").delete() }
            runCatching { File(dir, "${keyHash(rawUrl)}.part").delete() }
        }
    }

    /**
     * Downloads a remote video via OkHttp (preserving redirects, cookies, HTTP/2, and TLS)
     * into a validated local MP4 file when direct streaming fails on a CDN/ISP.
     */
    suspend fun downloadFallbackFile(
        context: Context,
        rawUrl: String,
        resolved: ResolvedMediaStream,
    ): File? = withContext(Dispatchers.IO) {
        if (!rawUrl.startsWith("http", ignoreCase = true)) return@withContext null
        val streamUrl = resolved.directUrl
        if (streamUrl.isBlank() || GoFileStreamResolver.isGoFilePageUrl(streamUrl)) return@withContext null

        val dir = fallbackDir(context)
        trimFallbackDirIfNeeded(dir)
        val finalFile = File(dir, "${keyHash(rawUrl)}.mp4")
        if (finalFile.exists() && VideoFileValidator.isLikelyValidVideoFile(finalFile)) {
            return@withContext finalFile
        } else if (finalFile.exists()) {
            runCatching { finalFile.delete() }
        }

        val headerAttempts = buildList {
            add(resolved.headers)
            if (resolved.headers.isNotEmpty() && !GoFileStreamResolver.isGoFileHostedUrl(streamUrl)) {
                add(emptyMap())
            }
        }

        for (attemptHeaders in headerAttempts) {
            val tmpFile = File(dir, "${keyHash(rawUrl)}.part")
            runCatching { tmpFile.delete() }
            try {
                val reqBuilder = Request.Builder().url(streamUrl)
                if (attemptHeaders.isNotEmpty()) {
                    reqBuilder.header("User-Agent", PLAYER_USER_AGENT)
                    reqBuilder.header("Accept", "*/*")
                    attemptHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                }

                fallbackHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (!res.isSuccessful) {
                        Log.w("MonogramVideoCache", "Fallback download HTTP ${res.code} for $streamUrl")
                        return@use
                    }
                    val contentType = res.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html") ||
                        contentType.contains("application/json") ||
                        contentType.contains("application/xml") ||
                        contentType.contains("text/xml")
                    ) {
                        Log.w("MonogramVideoCache", "Fallback download rejected non-video Content-Type=$contentType")
                        return@use
                    }
                    val body = res.body ?: return@use
                    var totalBytes = 0L
                    val maxAllowedBytes = 55L * 1024L * 1024L
                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                totalBytes += read
                                if (totalBytes > maxAllowedBytes) {
                                    tmpFile.delete()
                                    return@use
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    if (!VideoFileValidator.isLikelyValidVideoFile(tmpFile)) {
                        Log.w("MonogramVideoCache", "Fallback download failed magic-byte validation ($totalBytes bytes)")
                        tmpFile.delete()
                        return@use
                    }
                    if (finalFile.exists()) finalFile.delete()
                    if (!tmpFile.renameTo(finalFile)) {
                        tmpFile.copyTo(finalFile, overwrite = true)
                        tmpFile.delete()
                    }
                    return@withContext finalFile
                }
            } catch (e: Exception) {
                Log.w("MonogramVideoCache", "Fallback download failed: ${e.message}")
                runCatching { tmpFile.delete() }
            }
        }
        null
    }

    private fun trimFallbackDirIfNeeded(dir: File) {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        val limit = 160L * 1024L * 1024L
        for (f in files) {
            if (total <= limit) break
            total -= f.length()
            runCatching { f.delete() }
        }
    }

    /**
     * Pre-resolves upcoming video URLs and caches the first 512 KB on disk so the
     * next Reel or Feed video begins rendering almost immediately on swipe/scroll.
     */
    fun prefetch(context: Context, rawUrls: List<String>) {
        if (rawUrls.isEmpty()) return
        val appCtx = context.applicationContext
        rawUrls.distinct().take(3).forEach { rawUrl ->
            if (!rawUrl.startsWith("http", ignoreCase = true)) return@forEach
            if (getLocalFallbackFile(appCtx, rawUrl) != null) return@forEach
            if (prefetchedKeys.contains(rawUrl) || !inFlightKeys.add(rawUrl)) return@forEach

            prefetchScope.launch {
                try {
                    val resolved = GoFileStreamResolver.resolveIfNeeded(rawUrl)
                    val streamUrl = resolved.directUrl
                    if (streamUrl.isBlank() || GoFileStreamResolver.isGoFilePageUrl(streamUrl)) return@launch

                    val cache = get(appCtx)
                    if (cache.getCachedBytes(rawUrl, 0L, PREFETCH_BYTES) >= PREFETCH_BYTES / 2) {
                        prefetchedKeys.add(rawUrl)
                        return@launch
                    }

                    val httpFactory = MonogramOkHttpDataSourceFactory().apply {
                        setRequestHeaders(resolved.headers)
                    }

                    val cacheDataSource = CacheDataSource.Factory()
                        .setCache(cache)
                        .setUpstreamDataSourceFactory(httpFactory)
                        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                        .createDataSource()

                    val dataSpec = DataSpec.Builder()
                        .setUri(streamUrl)
                        .setKey(rawUrl)
                        .setPosition(0L)
                        .setLength(PREFETCH_BYTES)
                        .build()

                    CacheWriter(cacheDataSource, dataSpec, null, null).cache()
                    prefetchedKeys.add(rawUrl)
                } catch (e: Exception) {
                    Log.d("MonogramVideoCache", "Prefetch skipped for $rawUrl: ${e.message}")
                } finally {
                    inFlightKeys.remove(rawUrl)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Stable
class FeedVideoPlayerController(
    val player: ExoPlayer,
    private val okHttpDataSourceFactory: MonogramOkHttpDataSourceFactory,
    private val bypassCacheFlag: AtomicBoolean,
    private val appContext: Context,
    defaultLooping: Boolean = false,
) {
    private var currentPostId: String? = null
    private var currentUrl: String? = null
    private var activeRequestNonce: Long = 0L
    private var currentMuted: Boolean = true
    private var activeLocalFile: File? = null
    private val savedPositionsMs = mutableMapOf<String, Long>()
    private var recoveryStage by mutableStateOf(VideoRecoveryStage.PRIMARY_CACHED_STREAM)

    var isFirstFrameReady by mutableStateOf(false)
        private set
    var isLoadingStream by mutableStateOf(false)
        private set
    var hasPlaybackError by mutableStateOf(false)
        private set
    var playbackError by mutableStateOf<VideoPlaybackError?>(null)
        private set
    var isAttemptingDownloadFallback by mutableStateOf(false)
        private set
    var hasEnded by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var speed by mutableStateOf(1.0f)
        private set
    var rotationDegrees by mutableStateOf(0f)
        private set
    var isLooping by mutableStateOf(defaultLooping)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var resolvedDurationMs by mutableLongStateOf(0L)
        private set

    fun setPlaybackSpeed(targetSpeed: Float) {
        speed = targetSpeed.coerceIn(0.5f, 2.0f)
        player.setPlaybackSpeed(speed)
    }

    fun rotateVideo() {
        rotationDegrees = (rotationDegrees + 90f) % 360f
    }

    fun resetRotation() {
        rotationDegrees = 0f
    }

    fun toggleLoop() {
        isLooping = !isLooping
        player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun syncProgress() {
        val dur = player.duration
        if (dur > 0L && dur != C.TIME_UNSET) {
            resolvedDurationMs = dur
        }
        val pos = player.currentPosition.coerceAtLeast(0L)
        currentPositionMs = if (resolvedDurationMs > 0L) {
            pos.coerceAtMost(resolvedDurationMs)
        } else {
            pos
        }
    }

    private val frameListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            isFirstFrameReady = true
            isLoadingStream = false
            hasPlaybackError = false
            playbackError = null
            isAttemptingDownloadFallback = false
            syncProgress()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            isLoadingStream = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY) {
                syncProgress()
            } else if (playbackState == Player.STATE_ENDED) {
                hasEnded = true
                isPlaying = false
                if (resolvedDurationMs > 0L) {
                    currentPositionMs = resolvedDurationMs
                }
            }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (playing) {
                hasEnded = false
            }
            syncProgress()
        }

        override fun onPlayerError(error: PlaybackException) {
            val url = currentUrl.orEmpty()
            Log.w(TAG, "Playback error on $currentPostId (stage=$recoveryStage): ${error.errorCodeName} - ${error.message}")

            // Delete broken local cached MP4 immediately so subsequent retries don't replay a corrupt file.
            activeLocalFile?.let { file ->
                runCatching { file.delete() }
                activeLocalFile = null
            }

            val classified = VideoErrorClassifier.classify(appContext, error, url)
            val isRemote = url.startsWith("http", ignoreCase = true)
            val shouldStopImmediately = !isRemote ||
                classified.category == VideoErrorCategory.OFFLINE ||
                classified.category == VideoErrorCategory.EXPIRED_OR_NOT_FOUND

            val nextStage = if (shouldStopImmediately) null else when (recoveryStage) {
                VideoRecoveryStage.PRIMARY_CACHED_STREAM -> VideoRecoveryStage.UNCACHED_REFRESHED_STREAM
                VideoRecoveryStage.UNCACHED_REFRESHED_STREAM -> VideoRecoveryStage.BARE_HEADERS_STREAM
                VideoRecoveryStage.BARE_HEADERS_STREAM -> VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY
                VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY -> null
            }

            if (nextStage != null) {
                recoveryStage = nextStage
                playbackError = classified
                hasPlaybackError = true
                isLoadingStream = true
                isFirstFrameReady = false
                isPlaying = false
            } else {
                playbackError = classified
                isLoadingStream = false
                isAttemptingDownloadFallback = false
                hasPlaybackError = true
                isFirstFrameReady = false
                isPlaying = false
            }
        }
    }

    init {
        player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.volume = 0f
        player.addListener(frameListener)
    }

    fun setMuted(muted: Boolean) {
        currentMuted = muted
        player.volume = if (muted) 0f else 1f
    }

    fun shouldAutoAdvanceRecovery(): Boolean {
        val err = playbackError ?: return false
        val url = currentUrl ?: return false
        if (!url.startsWith("http", ignoreCase = true)) return false
        if (err.category == VideoErrorCategory.OFFLINE ||
            err.category == VideoErrorCategory.EXPIRED_OR_NOT_FOUND
        ) {
            return false
        }
        return recoveryStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM
    }

    suspend fun playItem(
        postId: String,
        mediaUrl: String,
        muted: Boolean,
        forceRefresh: Boolean = false,
        targetStage: VideoRecoveryStage? = null,
    ) {
        setMuted(muted)

        if (!forceRefresh && targetStage == null && currentPostId == postId && currentUrl == mediaUrl) {
            if (!hasPlaybackError && !player.isPlaying && !hasEnded) {
                player.playWhenReady = true
                player.play()
            }
            return
        }

        val requestNonce = ++activeRequestNonce
        val activeStage = targetStage ?: VideoRecoveryStage.PRIMARY_CACHED_STREAM
        // Save outgoing post's playback position before switching to another feed video
        currentPostId?.let { previousId ->
            if (previousId != postId && !hasEnded && !hasPlaybackError) {
                val prevPos = player.currentPosition.coerceAtLeast(0L)
                if (prevPos > 250L) {
                    savedPositionsMs[previousId] = prevPos
                }
            }
        }
        val resumePosMs = if (!forceRefresh && targetStage == null) {
            savedPositionsMs[postId]?.takeIf { it > 250L } ?: 0L
        } else {
            savedPositionsMs.remove(postId)
            0L
        }

        recoveryStage = activeStage
        hasPlaybackError = false
        playbackError = null
        hasEnded = false
        isFirstFrameReady = false
        isLoadingStream = true
        isAttemptingDownloadFallback = activeStage == VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY
        activeLocalFile = null
        currentPositionMs = resumePosMs
        resolvedDurationMs = 0L
        currentPostId = postId
        currentUrl = mediaUrl
        player.stop()

        if (forceRefresh || activeStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM) {
            MonogramVideoCache.evictAll(appContext, mediaUrl)
        }

        // Stage 0 fast-path: play verified local cached MP4 if present
        if (activeStage == VideoRecoveryStage.PRIMARY_CACHED_STREAM) {
            val localCached = MonogramVideoCache.getLocalFallbackFile(appContext, mediaUrl)
            if (localCached != null) {
                try {
                    bypassCacheFlag.set(false)
                    activeLocalFile = localCached
                    player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    player.setPlaybackSpeed(speed)
                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(localCached)), resumePosMs)
                    player.prepare()
                    player.playWhenReady = true
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "Local cached MP4 failed, falling back to network: ${e.message}")
                    runCatching { localCached.delete() }
                    activeLocalFile = null
                }
            }
        }

        if (activeStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM) {
            delay(220L)
            if (requestNonce != activeRequestNonce) return
        }

        val resolved = try {
            GoFileStreamResolver.resolveIfNeeded(
                mediaUrl,
                forceRefresh = forceRefresh || activeStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed resolving media stream for $postId: ${e.message}")
            null
        }

        if (requestNonce != activeRequestNonce) return

        val streamUrl = resolved?.directUrl.orEmpty()
        if (resolved == null || resolved.resolutionFailed || streamUrl.isBlank() || GoFileStreamResolver.isGoFilePageUrl(streamUrl)) {
            playbackError = VideoErrorClassifier.classify(
                context = appContext,
                error = null,
                rawUrl = mediaUrl,
                streamResolutionFailed = true,
                resolutionHttpCode = resolved?.failureHttpCode,
            )
            hasPlaybackError = true
            isLoadingStream = false
            isAttemptingDownloadFallback = false
            player.clearMediaItems()
            return
        }

        if (activeStage == VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY && mediaUrl.startsWith("http", ignoreCase = true)) {
            val downloaded = MonogramVideoCache.downloadFallbackFile(appContext, mediaUrl, resolved)
            if (requestNonce != activeRequestNonce) return
            if (downloaded != null) {
                try {
                    bypassCacheFlag.set(true)
                    activeLocalFile = downloaded
                    player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    player.setPlaybackSpeed(speed)
                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(downloaded)))
                    player.prepare()
                    player.playWhenReady = true
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "Downloaded MP4 playback error: ${e.message}")
                    runCatching { downloaded.delete() }
                    activeLocalFile = null
                }
            }
            playbackError = VideoErrorClassifier.classify(appContext, null, mediaUrl)
            hasPlaybackError = true
            isLoadingStream = false
            isAttemptingDownloadFallback = false
            return
        }

        try {
            val useCache = activeStage == VideoRecoveryStage.PRIMARY_CACHED_STREAM &&
                mediaUrl.startsWith("http", ignoreCase = true)
            bypassCacheFlag.set(!useCache)

            val headersForAttempt = when (activeStage) {
                VideoRecoveryStage.BARE_HEADERS_STREAM -> {
                    if (GoFileStreamResolver.isGoFileHostedUrl(streamUrl)) resolved.headers else emptyMap()
                }
                else -> resolved.headers
            }
            okHttpDataSourceFactory.setRequestHeaders(headersForAttempt)
            player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            player.setPlaybackSpeed(speed)
            val itemBuilder = MediaItem.Builder().setUri(streamUrl)
            if (useCache) {
                itemBuilder.setCustomCacheKey(mediaUrl)
            }
            player.setMediaItem(itemBuilder.build(), resumePosMs)
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start media item: ${e.message}")
            playbackError = VideoErrorClassifier.classify(appContext, null, mediaUrl)
            hasPlaybackError = true
            isLoadingStream = false
            isAttemptingDownloadFallback = false
        }
    }

    suspend fun advanceRecoveryStage(muted: Boolean) {
        val postId = currentPostId ?: return
        val url = currentUrl ?: return
        playItem(
            postId = postId,
            mediaUrl = url,
            muted = muted,
            forceRefresh = true,
            targetStage = recoveryStage,
        )
    }

    suspend fun forceDownloadAndPlay(muted: Boolean) {
        val postId = currentPostId ?: return
        val url = currentUrl ?: return
        playItem(
            postId = postId,
            mediaUrl = url,
            muted = muted,
            forceRefresh = true,
            targetStage = VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY,
        )
    }

    suspend fun retryCurrent(muted: Boolean) {
        val postId = currentPostId ?: return
        val url = currentUrl ?: return
        playItem(
            postId = postId,
            mediaUrl = url,
            muted = muted,
            forceRefresh = true,
            targetStage = VideoRecoveryStage.PRIMARY_CACHED_STREAM,
        )
    }

    fun replay() {
        hasEnded = false
        hasPlaybackError = false
        playbackError = null
        currentPositionMs = 0L
        currentPostId?.let { savedPositionsMs.remove(it) }
        player.seekTo(0)
        player.playWhenReady = true
        player.play()
    }

    fun togglePlayPause() {
        if (hasEnded) {
            replay()
        } else if (player.isPlaying) {
            pause()
        } else {
            hasEnded = false
            player.playWhenReady = true
            player.play()
        }
    }

    fun pause() {
        currentPostId?.let { id ->
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (pos > 250L && !hasEnded && !hasPlaybackError) {
                savedPositionsMs[id] = pos
            }
        }
        player.playWhenReady = false
        player.pause()
        syncProgress()
    }

    fun pauseIfCurrent(postId: String) {
        if (currentPostId == postId) {
            pause()
        }
    }

    fun resumeIfBound() {
        if (!hasPlaybackError && !hasEnded && currentPostId != null && currentUrl != null) {
            player.playWhenReady = true
            player.play()
        }
    }

    fun clear() {
        activeRequestNonce++
        currentPostId = null
        currentUrl = null
        activeLocalFile = null
        savedPositionsMs.clear()
        recoveryStage = VideoRecoveryStage.PRIMARY_CACHED_STREAM
        isFirstFrameReady = false
        isLoadingStream = false
        hasPlaybackError = false
        playbackError = null
        isAttemptingDownloadFallback = false
        hasEnded = false
        isPlaying = false
        currentPositionMs = 0L
        resolvedDurationMs = 0L
        player.stop()
        player.clearMediaItems()
    }

    fun release() {
        activeRequestNonce++
        savedPositionsMs.clear()
        currentPostId = null
        currentUrl = null
        player.removeListener(frameListener)
        player.stop()
        player.clearMediaItems()
        player.release()
    }

    private companion object {
        const val TAG = "FeedVideoPlayer"
    }
}

private data class MonogramExoPlayerHandle(
    val player: ExoPlayer,
    val okHttpFactory: MonogramOkHttpDataSourceFactory,
    val bypassCacheFlag: AtomicBoolean,
)

@OptIn(UnstableApi::class)
private fun createMonogramExoPlayerWithFactory(
    context: Context,
): MonogramExoPlayerHandle {
    val appCtx = context.applicationContext
    val okHttpFactory = MonogramOkHttpDataSourceFactory()
    val bypassCacheFlag = AtomicBoolean(false)

    val upstreamFactory = DefaultDataSource.Factory(appCtx, okHttpFactory)
    val cachedDataSourceFactory = runCatching {
        val cache = MonogramVideoCache.get(appCtx)
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }.getOrElse { upstreamFactory }

    val bypassableFactory = BypassableVideoDataSourceFactory(
        cachedFactory = cachedDataSourceFactory,
        directFactory = upstreamFactory,
        bypassCacheFlag = bypassCacheFlag,
    )

    // Enable software decoder fallback so strict device hardware MediaCodecs never crash playback
    val renderersFactory = DefaultRenderersFactory(appCtx)
        .setEnableDecoderFallback(true)

    // Low-latency load control so first video frame starts rendering after ~400ms of buffer
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 2_000,
            /* maxBufferMs = */ 15_000,
            /* bufferForPlaybackMs = */ 400,
            /* bufferForPlaybackAfterRebufferMs = */ 900,
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    val player = ExoPlayer.Builder(appCtx, renderersFactory)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(DefaultMediaSourceFactory(bypassableFactory))
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
        .setHandleAudioBecomingNoisy(true)
        .build()
    return MonogramExoPlayerHandle(player, okHttpFactory, bypassCacheFlag)
}

@Composable
fun rememberFeedVideoPlayerController(
    isMuted: Boolean,
    defaultLooping: Boolean = false,
): FeedVideoPlayerController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val controller = remember(context, defaultLooping) {
        val handle = createMonogramExoPlayerWithFactory(context)
        FeedVideoPlayerController(
            player = handle.player,
            okHttpDataSourceFactory = handle.okHttpFactory,
            bypassCacheFlag = handle.bypassCacheFlag,
            appContext = context.applicationContext,
            defaultLooping = defaultLooping,
        )
    }

    val latestMuted by rememberUpdatedState(isMuted)

    LaunchedEffect(isMuted) {
        controller.setMuted(isMuted)
    }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> controller.pause()
                Lifecycle.Event.ON_RESUME -> {
                    if (controller.hasPlaybackError &&
                        controller.playbackError?.isTransientAutoRetryable == true &&
                        VideoErrorClassifier.isNetworkOnline(context)
                    ) {
                        coroutineScope.launch {
                            controller.retryCurrent(muted = latestMuted)
                        }
                    } else {
                        controller.resumeIfBound()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }

    return controller
}

@OptIn(UnstableApi::class)
@Composable
fun InlineFeedVideoSurface(
    postId: String,
    mediaUrl: String,
    thumbnailUrl: String?,
    durationMs: Long,
    isDirectStreamable: Boolean,
    isActive: Boolean,
    isMuted: Boolean,
    controller: FeedVideoPlayerController,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    showMuteButton: Boolean = true,
    showDurationBadge: Boolean = true,
    enableTapToPause: Boolean = true,
    resizeModeFit: Boolean = false,
    onWatchMore: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    val coroutineScope = rememberCoroutineScope()
    val isRecovering = controller.hasPlaybackError && controller.shouldAutoAdvanceRecovery()
    val canPlayDirect = isDirectStreamable && (!controller.hasPlaybackError || isRecovering)

    val animatedRotation by animateFloatAsState(
        targetValue = controller.rotationDegrees,
        animationSpec = tween(durationMillis = 220),
        label = "video_rotation_deg",
    )
    val isQuarterTurn = (controller.rotationDegrees.toInt() % 180) != 0
    val effectiveResizeMode = if (resizeModeFit || controller.rotationDegrees != 0f) {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    } else {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    // Automatic 4-stage recovery ladder (cached OkHttp -> uncached OkHttp -> bare headers -> verified local MP4 download)
    LaunchedEffect(postId, mediaUrl, isActive, controller.hasPlaybackError, controller.playbackError) {
        if (isActive && controller.hasPlaybackError && controller.shouldAutoAdvanceRecovery()) {
            controller.advanceRecoveryStage(muted = isMuted)
        }
    }

    // Live playback timer ticker while this video is active
    LaunchedEffect(postId, isActive, controller.isPlaying, controller.hasEnded, controller.isFirstFrameReady) {
        if (isActive && canPlayDirect) {
            controller.syncProgress()
            while (isActive && !controller.hasEnded) {
                delay(200L)
                controller.syncProgress()
            }
        }
    }

    // Ensure scrolling off-screen / recycling pauses cleanly if this surface was active
    DisposableEffect(postId, controller) {
        onDispose {
            controller.pauseIfCurrent(postId)
        }
    }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .then(
                if (enableTapToPause && isActive && canPlayDirect) {
                    Modifier.clickable(onClick = controller::togglePlayPause)
                } else {
                    Modifier
                },
            ),
    ) {
        // Poster frame shown beneath video until first frame renders or when scrolled out of focus
        if (!thumbnailUrl.isNullOrBlank()) {
            MonogramMediaImage(
                url = thumbnailUrl,
                contentDescription = "Video thumbnail",
                contentScale = if (resizeModeFit || isQuarterTurn) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(rotationZ = animatedRotation),
            )
        }

        if (isActive && canPlayDirect) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                val targetWidth = if (isQuarterTurn) maxHeight else maxWidth
                val targetHeight = if (isQuarterTurn) maxWidth else maxHeight

                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.monogram_texture_player_view, null) as PlayerView).apply {
                            useController = false
                            resizeMode = effectiveResizeMode
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            player = controller.player
                        }
                    },
                    update = { view ->
                        if (view.resizeMode != effectiveResizeMode) {
                            view.resizeMode = effectiveResizeMode
                        }
                        if (view.player !== controller.player) {
                            view.player = controller.player
                        }
                    },
                    onRelease = { view ->
                        view.player = null
                    },
                    modifier = Modifier
                        .requiredSize(width = targetWidth, height = targetHeight)
                        .graphicsLayer(rotationZ = animatedRotation),
                )
            }

            if (controller.isLoadingStream && !controller.isFirstFrameReady) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = extendedColors.badgeFg,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp),
                )
            }

            // Paused indicator icon in center
            if (!controller.isPlaying && !controller.hasEnded && !controller.isLoadingStream && controller.isFirstFrameReady) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(extendedColors.badgeBg)
                        .align(Alignment.Center),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play",
                        tint = PureWhite,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            // Instagram-style "Watch Again" overlay when video reaches the end
            if (controller.hasEnded) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(extendedColors.scrimOverlay),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = extendedColors.badgeBg,
                            contentColor = PureWhite,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { controller.replay() }
                                .testTag("watch_again_button_$postId"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Watch again",
                                    tint = PureWhite,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Watch Again",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PureWhite,
                                )
                            }
                        }

                        if (onWatchMore != null) {
                            Surface(
                                color = Color.Transparent,
                                contentColor = PureWhite.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onWatchMore),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "Watch Next",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PureWhite.copy(alpha = 0.85f),
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = PureWhite.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (isActive && !canPlayDirect) {
            val classifiedError = controller.playbackError ?: VideoErrorClassifier.classify(
                context = context,
                error = null,
                rawUrl = mediaUrl,
            )
            VideoErrorOverlay(
                error = classifiedError,
                rawMediaUrl = mediaUrl,
                isAttemptingDownloadFallback = controller.isAttemptingDownloadFallback,
                onRetry = {
                    coroutineScope.launch {
                        controller.retryCurrent(muted = isMuted)
                    }
                },
                onTryDownloadFallback = {
                    coroutineScope.launch {
                        controller.forceDownloadAndPlay(muted = isMuted)
                    }
                },
                testTagPrefix = "video_error_$postId",
            )
        }

        // Top-left live playback timer pill
        if (showDurationBadge) {
            val totalMs = if (isActive && controller.resolvedDurationMs > 0L) {
                controller.resolvedDurationMs
            } else {
                durationMs
            }
            val elapsedMs = if (isActive && canPlayDirect) {
                controller.currentPositionMs.coerceAtLeast(0L)
            } else {
                0L
            }
            val timerLabel = when {
                isActive && canPlayDirect && totalMs > 0L ->
                    "${TimeFormatters.formatDuration(elapsedMs)} / ${TimeFormatters.formatDuration(totalMs)}"
                isActive && canPlayDirect && elapsedMs > 0L ->
                    TimeFormatters.formatDuration(elapsedMs)
                totalMs > 0L ->
                    TimeFormatters.formatDuration(totalMs)
                else -> "VIDEO"
            }

            Surface(
                color = Color(0x9E000000),
                contentColor = PureWhite,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.22f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .testTag("video_timer_badge_$postId"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = if (isActive && controller.isLooping) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = timerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite,
                    )
                }
            }
        }

        // Bottom-right Clear Liquid Glass mute / unmute toggle (48dp accessible touch target)
        if (showMuteButton && canPlayDirect) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleMute)
                    .testTag("video_mute_button_$postId"),
            ) {
                Surface(
                    color = if (isMuted) Color(0xAD000000) else Color(0xCC0A111A),
                    contentColor = PureWhite,
                    shape = CircleShape,
                    border = BorderStroke(
                        width = 0.9.dp,
                        color = if (isMuted) PureWhite.copy(alpha = 0.24f) else PureWhite.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isMuted) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = stringResource(R.string.feed_mute_toggle_cd),
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StandaloneVideoPlayer(
    mediaUri: Uri,
    showControls: Boolean,
    initiallyMuted: Boolean,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = LocalMonogramColors.current

    val uriString = mediaUri.toString()

    var muted by remember { mutableStateOf(initiallyMuted) }
    var isLoading by remember(uriString) { mutableStateOf(true) }
    var isFirstFrameReady by remember(uriString) { mutableStateOf(false) }
    var hasError by remember(uriString) { mutableStateOf(false) }
    var classifiedError by remember(uriString) { mutableStateOf<VideoPlaybackError?>(null) }
    var hasEnded by remember(uriString) { mutableStateOf(false) }
    var recoveryStage by remember(uriString) { mutableStateOf(VideoRecoveryStage.PRIMARY_CACHED_STREAM) }
    var attemptNonce by remember(uriString) { mutableIntStateOf(0) }
    var activeLocalFile by remember(uriString) { mutableStateOf<File?>(null) }

    val playerHandle = remember(context) {
        createMonogramExoPlayerWithFactory(context)
    }
    val exoPlayer = playerHandle.player
    val okHttpFactory = playerHandle.okHttpFactory
    val bypassCacheFlag = playerHandle.bypassCacheFlag

    DisposableEffect(exoPlayer, uriString) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameReady = true
                isLoading = false
                hasError = false
                classifiedError = null
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isLoading = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    hasEnded = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("StandaloneVideoPlayer", "Playback error (stage=$recoveryStage): ${error.errorCodeName} - ${error.message}")

                // Immediately delete any broken local cached file so retries recover cleanly.
                activeLocalFile?.let { file ->
                    runCatching { file.delete() }
                    activeLocalFile = null
                }

                val errorInfo = VideoErrorClassifier.classify(context, error, uriString)
                val isRemote = uriString.startsWith("http", ignoreCase = true)
                val shouldStopImmediately = !isRemote ||
                    errorInfo.category == VideoErrorCategory.OFFLINE ||
                    errorInfo.category == VideoErrorCategory.EXPIRED_OR_NOT_FOUND

                val nextStage = if (shouldStopImmediately) null else when (recoveryStage) {
                    VideoRecoveryStage.PRIMARY_CACHED_STREAM -> VideoRecoveryStage.UNCACHED_REFRESHED_STREAM
                    VideoRecoveryStage.UNCACHED_REFRESHED_STREAM -> VideoRecoveryStage.BARE_HEADERS_STREAM
                    VideoRecoveryStage.BARE_HEADERS_STREAM -> VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY
                    VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY -> null
                }

                if (nextStage != null) {
                    recoveryStage = nextStage
                    attemptNonce++
                } else {
                    isLoading = false
                    classifiedError = errorInfo
                    hasError = true
                }
            }
        }
        exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
        exoPlayer.volume = if (initiallyMuted) 0f else 1f
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(uriString, attemptNonce) {
        val activeStage = recoveryStage
        isLoading = true
        isFirstFrameReady = false
        hasError = false
        classifiedError = null
        hasEnded = false
        activeLocalFile = null
        exoPlayer.stop()

        val isRemote = uriString.startsWith("http", ignoreCase = true)
        if (isRemote && activeStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM) {
            MonogramVideoCache.evictAll(context, uriString)
            delay(220L)
        }

        // Fast path: verified local MP4 cached on disk (e.g., freshly uploaded or OkHttp-downloaded)
        if (activeStage == VideoRecoveryStage.PRIMARY_CACHED_STREAM) {
            val localCached = MonogramVideoCache.getLocalFallbackFile(context, uriString)
            if (localCached != null) {
                try {
                    bypassCacheFlag.set(false)
                    activeLocalFile = localCached
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(localCached)))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return@LaunchedEffect
                } catch (e: Exception) {
                    Log.w("StandaloneVideoPlayer", "Local cached MP4 failed: ${e.message}")
                    runCatching { localCached.delete() }
                    activeLocalFile = null
                }
            }
        }

        val resolved = try {
            GoFileStreamResolver.resolveIfNeeded(
                uriString,
                forceRefresh = activeStage != VideoRecoveryStage.PRIMARY_CACHED_STREAM,
            )
        } catch (e: Exception) {
            Log.w("StandaloneVideoPlayer", "Resolve failed: ${e.message}")
            null
        }

        val streamUrl = resolved?.directUrl.orEmpty()
        if (resolved == null || resolved.resolutionFailed || streamUrl.isBlank() || GoFileStreamResolver.isGoFilePageUrl(streamUrl)) {
            isLoading = false
            classifiedError = VideoErrorClassifier.classify(
                context = context,
                error = null,
                rawUrl = uriString,
                streamResolutionFailed = true,
                resolutionHttpCode = resolved?.failureHttpCode,
            )
            hasError = true
            return@LaunchedEffect
        }

        if (activeStage == VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY && isRemote) {
            val downloaded = MonogramVideoCache.downloadFallbackFile(context, uriString, resolved)
            if (downloaded != null) {
                try {
                    bypassCacheFlag.set(true)
                    activeLocalFile = downloaded
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(downloaded)))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return@LaunchedEffect
                } catch (e: Exception) {
                    Log.w("StandaloneVideoPlayer", "Downloaded MP4 failed: ${e.message}")
                    runCatching { downloaded.delete() }
                    activeLocalFile = null
                }
            }
            isLoading = false
            classifiedError = VideoErrorClassifier.classify(context, null, uriString)
            hasError = true
            return@LaunchedEffect
        }

        try {
            val useCache = activeStage == VideoRecoveryStage.PRIMARY_CACHED_STREAM && isRemote
            bypassCacheFlag.set(!useCache)

            val headersForAttempt = when (activeStage) {
                VideoRecoveryStage.BARE_HEADERS_STREAM -> {
                    if (GoFileStreamResolver.isGoFileHostedUrl(streamUrl)) resolved.headers else emptyMap()
                }
                else -> resolved.headers
            }
            okHttpFactory.setRequestHeaders(headersForAttempt)
            val itemBuilder = MediaItem.Builder().setUri(streamUrl)
            if (useCache) {
                itemBuilder.setCustomCacheKey(uriString)
            }
            exoPlayer.setMediaItem(itemBuilder.build())
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (e: Exception) {
            Log.w("StandaloneVideoPlayer", "Prepare failed: ${e.message}")
            isLoading = false
            classifiedError = VideoErrorClassifier.classify(context, null, uriString)
            hasError = true
        }
    }

    LaunchedEffect(muted) {
        exoPlayer.volume = if (muted) 0f else 1f
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> {
                    if (hasError &&
                        classifiedError?.isTransientAutoRetryable == true &&
                        VideoErrorClassifier.isNetworkOnline(context)
                    ) {
                        MonogramVideoCache.evictAll(context, uriString)
                        recoveryStage = VideoRecoveryStage.PRIMARY_CACHED_STREAM
                        attemptNonce++
                    } else if (!hasError && !hasEnded) {
                        exoPlayer.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        if (!thumbnailUrl.isNullOrBlank() && !isFirstFrameReady) {
            MonogramMediaImage(
                url = thumbnailUrl,
                contentDescription = "Video thumbnail",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!hasError) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.monogram_texture_player_view, null) as PlayerView).apply {
                        useController = showControls
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        player = exoPlayer
                    }
                },
                update = { view ->
                    view.useController = showControls
                    if (view.player !== exoPlayer) view.player = exoPlayer
                },
                onRelease = { view -> view.player = null },
                modifier = Modifier.fillMaxSize(),
            )

            if (isLoading && !hasEnded) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = extendedColors.badgeFg,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp),
                )
            }

            if (hasEnded) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(extendedColors.scrimOverlay),
                ) {
                    MonogramGlassPill(
                        onClick = {
                            hasEnded = false
                            exoPlayer.seekTo(0)
                            exoPlayer.play()
                        },
                        selected = true,
                        modifier = Modifier.testTag("standalone_watch_again_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Watch again",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Watch Again",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            if (!showControls && !hasEnded) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { muted = !muted }
                        .testTag("preview_video_mute_button"),
                ) {
                    Surface(
                        color = extendedColors.badgeBg,
                        contentColor = extendedColors.badgeFg,
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (muted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = stringResource(R.string.feed_mute_toggle_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val activeError = classifiedError ?: VideoErrorClassifier.classify(
                context = context,
                error = null,
                rawUrl = uriString,
            )
            VideoErrorOverlay(
                error = activeError,
                rawMediaUrl = uriString,
                isAttemptingDownloadFallback = recoveryStage == VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY,
                onRetry = {
                    MonogramVideoCache.evictAll(context, uriString)
                    recoveryStage = VideoRecoveryStage.PRIMARY_CACHED_STREAM
                    attemptNonce++
                },
                onTryDownloadFallback = {
                    MonogramVideoCache.evictAll(context, uriString)
                    recoveryStage = VideoRecoveryStage.LOCAL_DOWNLOAD_AND_PLAY
                    attemptNonce++
                },
                testTagPrefix = "standalone_video_error",
            )
        }
    }
}
