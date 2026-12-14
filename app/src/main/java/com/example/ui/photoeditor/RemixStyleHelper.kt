package com.example.ui.photoeditor

import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.RemixStyleRecipe
import kotlin.math.abs

/**
 * Converts between persisted RemixStyleRecipe metadata and PhotoEditParams,
 * and resolves a usable Remix recipe for any photo post.
 */
object RemixStyleHelper {

    fun fromEditParams(
        postId: String,
        authorUsername: String,
        params: PhotoEditParams,
        aiStyleLabel: String = "",
    ): RemixStyleRecipe = RemixStyleRecipe(
        postId = postId,
        authorUsername = authorUsername,
        filterPresetName = params.filterPreset.name,
        filterIntensity = params.filterIntensity,
        brightness = params.brightness,
        contrast = params.contrast,
        saturation = params.saturation,
        warmth = params.warmth,
        vignette = params.vignette,
        fade = params.fade,
        aiPrompt = params.aiEditPrompt.orEmpty(),
        aiStyleLabel = aiStyleLabel.ifBlank {
            if (!params.aiEditPrompt.isNullOrBlank()) "AI Studio Look" else params.filterPreset.label
        },
        createdAtMs = System.currentTimeMillis(),
    )

    fun toPhotoEditParams(recipe: RemixStyleRecipe): PhotoEditParams {
        val preset = PhotoFilterPreset.entries.firstOrNull {
            it.name.equals(recipe.filterPresetName, ignoreCase = true)
        } ?: PhotoFilterPreset.ORIGINAL
        return PhotoEditParams(
            filterPreset = preset,
            filterIntensity = recipe.filterIntensity.coerceIn(0f, 1f),
            brightness = recipe.brightness.coerceIn(-0.45f, 0.45f),
            contrast = recipe.contrast.coerceIn(0.55f, 1.55f),
            saturation = recipe.saturation.coerceIn(0f, 1.8f),
            warmth = recipe.warmth.coerceIn(-1f, 1f),
            fade = recipe.fade.coerceIn(0f, 0.55f),
            vignette = recipe.vignette.coerceIn(0f, 0.9f),
            aiEditPrompt = recipe.aiPrompt.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Returns the exact saved RemixStyleRecipe if the post was edited/AI-styled on device,
     * or derives a curated Monogram Studio Look recipe for any photo post so viewers can
     * one-tap remix any photo on the feed.
     */
    fun resolveRecipeForPost(
        post: PostItem,
        savedRecipes: Map<String, RemixStyleRecipe>,
    ): RemixStyleRecipe? {
        if (post.mediaType != MediaType.IMAGE && post.effectiveMediaItems.none { it.mediaType == MediaType.IMAGE }) {
            return null
        }
        savedRecipes[post.id]?.let { return it }

        val curatedPresets = listOf(
            PhotoFilterPreset.OBSIDIAN to Triple(1.12f, 0.92f, 0.22f),
            PhotoFilterPreset.WARM_FILM to Triple(1.06f, 1.08f, 0.14f),
            PhotoFilterPreset.GOLDEN_HOUR to Triple(1.08f, 1.18f, 0.18f),
            PhotoFilterPreset.COOL_MATTE to Triple(1.04f, 0.88f, 0.20f),
            PhotoFilterPreset.CHROME to Triple(1.18f, 1.12f, 0.10f),
            PhotoFilterPreset.VIVID to Triple(1.10f, 1.26f, 0.08f),
        )
        val idx = abs(post.id.hashCode()) % curatedPresets.size
        val (preset, tune) = curatedPresets[idx]
        return RemixStyleRecipe(
            postId = post.id,
            authorUsername = post.authorUsername,
            filterPresetName = preset.name,
            filterIntensity = 0.85f,
            brightness = 0.02f,
            contrast = tune.first,
            saturation = tune.second,
            warmth = if (preset == PhotoFilterPreset.WARM_FILM || preset == PhotoFilterPreset.GOLDEN_HOUR) 0.22f else -0.06f,
            vignette = tune.third,
            fade = if (preset == PhotoFilterPreset.COOL_MATTE) 0.12f else 0.04f,
            aiStyleLabel = preset.label,
            createdAtMs = 0L,
        )
    }
}
