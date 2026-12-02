package io.github.neoruaa.glasmio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.icons.SfIcon

/** The six classic Tapback reaction kinds, rendered with lightweight vector symbols. */
enum class GlasmioMessageReactionArtwork {
    Heart, ThumbsUp, ThumbsDown, Laugh, Exclamation, Question,
}

internal fun tapbackSymbolName(artwork: GlasmioMessageReactionArtwork): String = when (artwork) {
    GlasmioMessageReactionArtwork.Heart -> "heart.fill"
    GlasmioMessageReactionArtwork.ThumbsUp -> "hand.thumbsup.fill"
    GlasmioMessageReactionArtwork.ThumbsDown -> "hand.thumbsdown.fill"
    GlasmioMessageReactionArtwork.Laugh -> "sparkles"
    GlasmioMessageReactionArtwork.Exclamation -> "exclamationmark.triangle"
    GlasmioMessageReactionArtwork.Question -> "questionmark.circle"
}

/** Lightweight vector fallback replacing the 2.16 MB animated WebP Tapback stickers. */
@Composable
internal fun TapbackArtwork(artwork: GlasmioMessageReactionArtwork, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        SfIcon(
            systemName = tapbackSymbolName(artwork),
            contentDescription = null,
            size = 22.dp,
        )
    }
}
