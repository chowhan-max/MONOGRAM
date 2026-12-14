package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.domain.AppResult
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.ui.photoeditor.PhotoEditorEngine
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

enum class AiAspectPreset(
    val wireValue: String,
    val label: String,
    val ratio: Float,
) {
    SQUARE("1:1", "1:1", 1f),
    PORTRAIT("4:5", "4:5", 4f / 5f),
    LANDSCAPE("16:9", "16:9", 16f / 9f),
    VERTICAL("9:16", "9:16", 9f / 16f),
}

enum class AiStylePreset(
    val label: String,
    val promptSuffix: String,
) {
    EDITORIAL_NOIR("Editorial Noir", "monochrome editorial photography, dramatic chiaroscuro rim lighting, crisp micro-contrast"),
    CYBER_GLASS("Cyber Glass", "futuristic translucent liquid glass reflections, obsidian night atmosphere, subtle specular highlights"),
    FILM_35MM("35mm Film", "authentic 35mm analog film grain, natural halation, Leica street photography aesthetic"),
    STUDIO_PORTRAIT("Studio Portrait", "luxury studio softbox lighting, crisp shallow depth of field, magazine cover clarity"),
    GOLDEN_HOUR("Golden Hour", "warm golden hour backlight, glowing atmospheric haze, cinematic natural tones"),
}

enum class AiEditPreset(
    val label: String,
    val instruction: String,
) {
    CINEMATIC_LIGHT("Cinematic Light", "Relight this photo with dramatic cinematic studio rim lighting and balanced contrast while preserving the subject"),
    NEON_DUSK("Neon Dusk", "Transform the atmosphere into a moody twilight city dusk with subtle cool cyan and warm amber reflections"),
    CLEAN_STUDIO("Studio Backdrop", "Replace the background with a clean minimal architectural luxury studio backdrop while keeping the subject intact"),
    WARM_ANALOG("Warm Analog", "Grade this photograph into warm golden 35mm analog film tones with subtle grain and soft highlights"),
    LIQUID_MONO("Editorial Mono", "Convert into crisp high-fashion monochrome photography with luminous glass-like specular highlights"),
}

data class AiVibePreset(
    val id: String,
    val label: String,
    val query: String,
    val subtitle: String,
    val preferVideo: Boolean = false,
)

val CuratedExploreVibes: List<AiVibePreset> = listOf(
    AiVibePreset(
        id = "moody_street",
        label = "Moody Street",
        query = "moody rain neon night street",
        subtitle = "Noir & night lights",
    ),
    AiVibePreset(
        id = "minimal_arch",
        label = "Minimal Architecture",
        query = "minimal modern architecture monochrome concrete",
        subtitle = "Clean lines & form",
    ),
    AiVibePreset(
        id = "golden_portraits",
        label = "Golden Portraits",
        query = "warm golden hour sunset portrait film",
        subtitle = "Warm editorial light",
    ),
    AiVibePreset(
        id = "cyber_glass",
        label = "Cyber Glass",
        query = "futuristic cyber glass neon city reflection",
        subtitle = "Refractive urban glow",
    ),
    AiVibePreset(
        id = "motion_reels",
        label = "Motion Reels",
        query = "cinematic motion video reel dynamic",
        subtitle = "Moving stories",
        preferVideo = true,
    ),
)

data class AiGeneratedImage(
    val uri: Uri,
    val aspectRatio: Float,
    val seed: Long,
    val promptUsed: String,
)

data class AiExploreAssistResult(
    val expandedTerms: List<String>,
    val suggestedVibes: List<String>,
    val summary: String,
    val isServerAssisted: Boolean,
)

data class RankedExplorePost(
    val post: PostItem,
    val matchReason: String?,
    val trendingScore: Int? = null,
)

private data class AiProxyRequest(
    @Json(name = "action") val action: String,
    @Json(name = "session_token") val sessionToken: String,
    @Json(name = "prompt") val prompt: String? = null,
    @Json(name = "aspect_ratio") val aspectRatio: String? = null,
    @Json(name = "steps") val steps: Int? = null,
    @Json(name = "seed") val seed: Long? = null,
    @Json(name = "image_data_uri") val imageDataUri: String? = null,
    @Json(name = "query") val query: String? = null,
)

private data class AiProxyImageResponse(
    @Json(name = "image_base64") val imageBase64: String? = null,
    @Json(name = "seed") val seed: Long? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "error_code") val errorCode: String? = null,
    @Json(name = "message") val message: String? = null,
)

private data class AiProxyExploreResponse(
    @Json(name = "expanded_terms") val expandedTerms: List<String>? = null,
    @Json(name = "suggested_vibes") val suggestedVibes: List<String>? = null,
    @Json(name = "summary") val summary: String? = null,
    @Json(name = "source") val source: String? = null,
    @Json(name = "error_code") val errorCode: String? = null,
    @Json(name = "message") val message: String? = null,
)

class AiStudioRepository(
    private val context: Context,
    private val sessionStore: SessionStore,
    private val moshi: Moshi,
) {
    private val aiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .build()

    private val requestAdapter = moshi.adapter(AiProxyRequest::class.java)
    private val imageResponseAdapter = moshi.adapter(AiProxyImageResponse::class.java)
    private val exploreResponseAdapter = moshi.adapter(AiProxyExploreResponse::class.java)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val functionUrl: String
        get() = "${SupabaseConfig.baseRestUrl}functions/v1/monogram-ai-studio"

    suspend fun generateImage(
        prompt: String,
        style: AiStylePreset? = null,
        aspect: AiAspectPreset = AiAspectPreset.SQUARE,
        steps: Int = 4,
    ): AppResult<AiGeneratedImage> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.length < 2) {
            return@withContext AppResult.Error("Describe what you want FLUX AI Studio to generate.")
        }
        val session = sessionStore.currentSession()
            ?: return@withContext AppResult.Error("Sign in to Monogram before using AI Studio.")
        if (!SupabaseConfig.isConfigured) {
            return@withContext AppResult.Error("Connect Supabase in Secrets first so AI Studio can reach your server proxy.")
        }

        val combinedPrompt = if (style != null) {
            "$cleanPrompt, ${style.promptSuffix}"
        } else {
            cleanPrompt
        }

        val bodyObj = AiProxyRequest(
            action = "generate",
            sessionToken = session.sessionToken,
            prompt = combinedPrompt,
            aspectRatio = aspect.wireValue,
            steps = steps.coerceIn(4, 12),
            seed = 0L,
        )

        executeImageProxyCall(
            requestPayload = bodyObj,
            fallbackAspect = aspect.ratio,
            promptUsed = cleanPrompt,
        )
    }

    suspend fun editBitmap(
        sourceBitmap: Bitmap,
        prompt: String,
        steps: Int = 4,
    ): AppResult<AiGeneratedImage> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.length < 2) {
            return@withContext AppResult.Error("Describe how FLUX should edit this photo.")
        }
        val session = sessionStore.currentSession()
            ?: return@withContext AppResult.Error("Sign in to Monogram before using AI Photo Edit.")
        if (!SupabaseConfig.isConfigured) {
            return@withContext AppResult.Error("Connect Supabase in Secrets first so AI Photo Edit can reach your server proxy.")
        }

        val aspectPreset = pickClosestAspectPreset(sourceBitmap.width, sourceBitmap.height)
        val encodedUri = encodeBitmapToDataUri(sourceBitmap, maxDimension = 1280)
            ?: return@withContext AppResult.Error("Could not prepare this photo for AI editing.")

        val bodyObj = AiProxyRequest(
            action = "edit",
            sessionToken = session.sessionToken,
            prompt = cleanPrompt,
            aspectRatio = aspectPreset.wireValue,
            steps = steps.coerceIn(4, 12),
            seed = 0L,
            imageDataUri = encodedUri,
        )

        executeImageProxyCall(
            requestPayload = bodyObj,
            fallbackAspect = sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1).toFloat(),
            promptUsed = cleanPrompt,
        )
    }

    suspend fun editUri(
        sourceUri: Uri,
        prompt: String,
        steps: Int = 4,
    ): AppResult<AiGeneratedImage> = withContext(Dispatchers.IO) {
        val bmp = PhotoEditorEngine.loadOrientedBitmap(context, sourceUri, maxDimension = 1280)
            ?: return@withContext AppResult.Error("Could not decode the selected photo for AI editing.")
        try {
            editBitmap(sourceBitmap = bmp, prompt = prompt, steps = steps)
        } finally {
            bmp.recycle()
        }
    }

    suspend fun assistExploreQuery(query: String): AiExploreAssistResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val localFallback = buildLocalSemanticAssist(clean)
        if (clean.length < 2 || !SupabaseConfig.isConfigured) {
            return@withContext localFallback
        }
        val session = sessionStore.currentSession() ?: return@withContext localFallback

        return@withContext runCatching {
            val payload = AiProxyRequest(
                action = "explore_assist",
                sessionToken = session.sessionToken,
                query = clean,
            )
            val request = buildAuthorizedRequest(requestAdapter.toJson(payload))
            aiClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful || rawBody.isBlank()) {
                    localFallback
                } else {
                    val parsed = exploreResponseAdapter.fromJson(rawBody)
                    val terms = parsed?.expandedTerms
                        ?.map { it.trim().lowercase() }
                        ?.filter { it.length >= 2 }
                        ?.distinct()
                        .orEmpty()
                    val vibes = parsed?.suggestedVibes
                        ?.map { it.trim() }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    if (terms.isEmpty()) {
                        localFallback
                    } else {
                        AiExploreAssistResult(
                            expandedTerms = (terms + localFallback.expandedTerms).distinct().take(16),
                            suggestedVibes = (vibes.ifEmpty { localFallback.suggestedVibes }).take(4),
                            summary = parsed?.summary?.takeIf { it.isNotBlank() } ?: localFallback.summary,
                            isServerAssisted = parsed?.source == "nvidia_proxy",
                        )
                    }
                }
            }
        }.getOrDefault(localFallback)
    }

    fun rankExplorePosts(
        posts: List<PostItem>,
        query: String,
        assist: AiExploreAssistResult?,
        preferVideo: Boolean = false,
    ): List<RankedExplorePost> {
        val cleanQuery = query.trim().lowercase()
        val expanded = assist?.expandedTerms.orEmpty()
        val queryTokens = cleanQuery.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val allTerms = (queryTokens + expanded).distinct()

        if (cleanQuery.isBlank() && allTerms.isEmpty() && !preferVideo) {
            return posts.map { RankedExplorePost(post = it, matchReason = null) }
        }

        val scored = posts.map { post ->
            val captionLower = post.caption.lowercase()
            val locationLower = post.location.lowercase()
            val authorLower = post.authorUsername.lowercase()
            val searchable = "$captionLower $locationLower $authorLower"

            var score = 0
            var reason: String? = null

            if (cleanQuery.isNotBlank() && searchable.contains(cleanQuery)) {
                score += 60
                reason = "Direct Match"
            }

            var matchedToken: String? = null
            for (token in queryTokens) {
                if (searchable.contains(token)) {
                    score += 24
                    if (matchedToken == null) matchedToken = token
                }
            }

            var matchedSemantic: String? = null
            for (term in expanded) {
                if (term !in queryTokens && searchable.contains(term)) {
                    score += 14
                    if (matchedSemantic == null) matchedSemantic = term
                }
            }

            if (preferVideo && post.mediaType == MediaType.VIDEO) {
                score += 28
                if (reason == null) reason = "Motion Reel"
            }

            if (reason == null) {
                reason = when {
                    matchedSemantic != null -> "AI • ${matchedSemantic.replaceFirstChar { it.uppercase() }}"
                    matchedToken != null -> "Match • ${matchedToken.replaceFirstChar { it.uppercase() }}"
                    else -> null
                }
            }

            Triple(post, score, reason)
        }

        val matchingOnly = scored.filter { it.second > 0 }
        val ordered = if (matchingOnly.isNotEmpty()) {
            matchingOnly.sortedWith(
                compareByDescending<Triple<PostItem, Int, String?>> { it.second }
                    .thenByDescending { it.first.likeCount + it.first.commentCount * 2 },
            )
        } else {
            // Keep Explore rich if a curated vibe has zero exact caption tags yet
            scored.sortedByDescending { it.first.likeCount + it.first.commentCount * 2 }
        }

        return ordered.map { (post, _, reason) ->
            RankedExplorePost(post = post, matchReason = reason)
        }
    }

    private fun executeImageProxyCall(
        requestPayload: AiProxyRequest,
        fallbackAspect: Float,
        promptUsed: String,
    ): AppResult<AiGeneratedImage> {
        return try {
            val jsonBody = requestAdapter.toJson(requestPayload)
            val request = buildAuthorizedRequest(jsonBody)
            aiClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val parsed = runCatching {
                    if (rawBody.isNotBlank()) imageResponseAdapter.fromJson(rawBody) else null
                }.getOrNull()

                if (!response.isSuccessful) {
                    val friendly = when {
                        response.code == 404 ->
                            "Deploy the `monogram-ai-studio` Supabase Edge Function and set `NVIDIA_API_KEY` in Supabase Secrets to enable FLUX AI Studio."
                        parsed?.errorCode == "AI_NOT_CONFIGURED" || response.code == 503 ->
                            "NVIDIA_API_KEY is not configured on your Supabase Edge Function yet. Run `supabase secrets set NVIDIA_API_KEY=...` on the server."
                        !parsed?.message.isNullOrBlank() -> parsed?.message!!
                        response.code == 401 -> "Please sign in to Monogram again to use AI Studio."
                        response.code == 429 -> "AI Studio is busy right now. Please try again in a few seconds."
                        else -> "AI Studio request failed (${response.code}). Please try again."
                    }
                    return AppResult.Error(friendly)
                }

                val b64 = parsed?.imageBase64?.trim().orEmpty()
                if (b64.length < 64) {
                    return AppResult.Error("FLUX returned an empty image. Try adjusting your prompt.")
                }

                val saved = decodeBase64ToCacheFile(b64)
                    ?: return AppResult.Error("Could not decode the generated FLUX image.")
                val aspect = if (saved.second > 0f) saved.second else fallbackAspect
                AppResult.Success(
                    AiGeneratedImage(
                        uri = saved.first,
                        aspectRatio = aspect.coerceIn(0.45f, 2.2f),
                        seed = parsed?.seed ?: 0L,
                        promptUsed = promptUsed,
                    ),
                )
            }
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Could not reach the Monogram AI Studio proxy.")
        }
    }

    private fun buildAuthorizedRequest(jsonBody: String): Request {
        val anonKey = SupabaseConfig.anonKey
        val builder = Request.Builder()
            .url(functionUrl)
            .post(jsonBody.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
        if (anonKey.isNotBlank()) {
            builder.header("apikey", anonKey)
            builder.header("Authorization", "Bearer $anonKey")
        }
        return builder.build()
    }

    private fun pickClosestAspectPreset(width: Int, height: Int): AiAspectPreset {
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        return AiAspectPreset.entries.minByOrNull { kotlin.math.abs(it.ratio - ratio) }
            ?: AiAspectPreset.SQUARE
    }

    private fun encodeBitmapToDataUri(source: Bitmap, maxDimension: Int): String? {
        return runCatching {
            val maxSide = max(source.width, source.height)
            val scaled = if (maxSide > maxDimension) {
                val scale = maxDimension.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).roundToInt().coerceAtLeast(1),
                    (source.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                source
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, baos)
            if (scaled != source) scaled.recycle()
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$encoded"
        }.getOrNull()
    }

    private fun decodeBase64ToCacheFile(rawBase64: String): Pair<Uri, Float>? {
        return runCatching {
            val clean = if (rawBase64.contains(",")) {
                rawBase64.substringAfter(",")
            } else {
                rawBase64
            }
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val aspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()

            val outDir = File(context.cacheDir, "ai_studio").apply { mkdirs() }
            val outFile = File(outDir, "flux_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 94, fos)
            }
            bitmap.recycle()
            Uri.fromFile(outFile) to aspect
        }.getOrNull()
    }

    private fun buildLocalSemanticAssist(rawQuery: String): AiExploreAssistResult {
        val q = rawQuery.lowercase().trim()
        val tokens = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toMutableSet()
        val vibes = mutableSetOf<String>()

        val lexicon = listOf(
            Triple(
                listOf("moody", "dark", "noir", "night", "rain", "shadow", "midnight", "street"),
                listOf("night", "street", "rain", "shadow", "dark", "noir", "neon", "cinematic"),
                "Moody Street",
            ),
            Triple(
                listOf("neon", "cyber", "glass", "futuristic", "glow", "city", "tokyo"),
                listOf("neon", "cyber", "glass", "city", "lights", "reflection", "urban", "night"),
                "Cyber Glass",
            ),
            Triple(
                listOf("minimal", "architecture", "modern", "clean", "building", "concrete", "mono"),
                listOf("minimal", "architecture", "concrete", "monochrome", "studio", "modern", "geometry"),
                "Minimal Architecture",
            ),
            Triple(
                listOf("golden", "sunset", "warm", "portrait", "analog", "film", "sun"),
                listOf("golden", "sunset", "warm", "portrait", "film", "35mm", "light", "candid"),
                "Golden Portraits",
            ),
            Triple(
                listOf("nature", "ocean", "mountain", "forest", "travel", "sky", "cloud"),
                listOf("nature", "landscape", "ocean", "mountain", "sky", "travel", "horizon"),
                "Wild Horizons",
            ),
            Triple(
                listOf("reel", "motion", "video", "clip", "dynamic", "action"),
                listOf("video", "motion", "reel", "cinematic", "dynamic"),
                "Motion Reels",
            ),
        )

        for ((triggers, addWords, vibeLabel) in lexicon) {
            if (triggers.any { q.contains(it) }) {
                tokens.addAll(addWords)
                vibes.add(vibeLabel)
            }
        }
        if (vibes.isEmpty() && q.isNotBlank()) {
            vibes.add("AI Curated")
        }

        return AiExploreAssistResult(
            expandedTerms = tokens.take(14),
            suggestedVibes = vibes.take(4),
            summary = if (q.isNotBlank()) "Semantic visual discovery for \"$rawQuery\"" else "",
            isServerAssisted = false,
        )
    }
}
