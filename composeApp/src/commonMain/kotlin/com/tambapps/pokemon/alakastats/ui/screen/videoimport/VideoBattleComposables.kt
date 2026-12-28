@file:OptIn(ExperimentalLayoutApi::class)

package com.tambapps.pokemon.alakastats.ui.screen.videoimport

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.movie
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.style.TextOverflow
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.PokemonNormalizer
import com.tambapps.pokemon.alakastats.domain.model.MegaEvolution
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.util.MegaUtils.toMega
import com.tambapps.pokemon.alakastats.domain.recorder.formatVideoTime
import com.tambapps.pokemon.alakastats.ui.composables.LOOSE_COLOR
import com.tambapps.pokemon.alakastats.ui.composables.WIN_COLOR
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.warningColors
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Whether battles can be imported from videos: only the iOS and Mac apps have a video recorder (see IosModule and
 * DesktopModule). Rather than [VideoImportSession.isAvailable] where Koin may not be there
 */
val canImportVideos get() = platform.type == PlatformType.Ios || platform.type == PlatformType.Desktop

/**
 * Where the import of a video stands, while the user is elsewhere: opens it. Nothing when there's nothing to tell
 *
 * @param teamId the team it's shown in
 */
@Composable
internal fun VideoImportStatusCard(teamId: Uuid, modifier: Modifier = Modifier) {
    val session = koinInject<VideoImportSession>()
    val state by session.state.collectAsState()
    val navigator = LocalAppNavigator.current
    val text = when (val current = state) {
        is VideoImportState.Reading -> {
            val percent = current.progress?.fraction?.let { (it * 100).roundToInt() } ?: 0
            "Reading ${current.videoName}… $percent%"
        }
        is VideoImportState.Read -> current.toSave.size.takeIf { it > 0 }?.let { "$it battles of ${current.videoName} to save" }
        else -> null
    } ?: return
    Surface(
        onClick = { navigator.push(AppRoute.VideoImport(teamId)) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.widthIn(max = 280.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(Res.drawable.movie), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** e.g. Battle 2 · vs hyden */
internal fun ImportedVideoBattle.title(index: Int): String {
    val opponent = replay?.player2?.name?.value ?: battle.opponentName
    return "Battle ${index + 1}" + (opponent?.let { " · vs $it" } ?: "")
}

/** e.g. 0:12 – 7:48 */
internal val ImportedVideoBattle.times get() = "${formatVideoTime(battle.startSeconds)} – ${formatVideoTime(battle.endSeconds)}"

/** The team's player is the player 1 of a manual replay */
private val ReplayAnalytics.won: Boolean?
    get() = when {
        hasWon(player1) -> true
        hasWon(player2) -> false
        else -> null
    }

@Composable
private fun Chip(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(8.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** Its outcome, and whether it can be saved as it is */
@Composable
internal fun VideoBattleChips(battle: ImportedVideoBattle, modifier: Modifier = Modifier) {
    val warning = MaterialTheme.colorScheme.warningColors
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (battle.replay?.won) {
            true -> Chip("Win", WIN_COLOR.copy(alpha = 0.2f), WIN_COLOR)
            false -> Chip("Loss", LOOSE_COLOR.copy(alpha = 0.2f), LOOSE_COLOR)
            null -> {}
        }
        when {
            battle.saved -> Chip("Saved", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            battle.team == null -> Chip("No matching team", warning.container, warning.onContainer)
            battle.isReady -> Chip("Ready", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            battle.missing != null -> Chip("Incomplete", warning.container, warning.onContainer)
            else -> Chip(
                "${battle.warnings.size} to check",
                warning.container,
                warning.onContainer,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun Sprites(pokemons: List<PokemonName>, leads: Int = 0, megaEvolution: MegaEvolution? = null) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        pokemons.forEachIndexed { index, pokemon ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // the one that mega evolved shown as its Mega
                val shown = megaEvolution?.takeIf { it.pokemon.baseMatches(pokemon) }
                    ?.let { it.pokemon.toMega(it.item) } ?: pokemon
                PokemonSprite(shown, Modifier.size(56.dp))
                if (index < leads) Text("Lead", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PreviewImage(png: ByteArray) {
    val image: ImageBitmap? = remember(png) { runCatching { png.decodeToImageBitmap() }.getOrNull() }
    if (image != null) {
        Image(image, contentDescription = null, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
    }
}

/**
 * What was read on the video for a battle: what may be wrong, the Pokémon of both players, the opponent's team preview
 * the game doesn't name, and what the opponent's Pokémon revealed
 */
@Composable
internal fun VideoBattleDetails(battle: ImportedVideoBattle, modifier: Modifier = Modifier, showMissing: Boolean = true) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(battle.times + (battle.battle.format?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
        val problems = listOfNotNull(battle.missing?.takeIf { showMissing }) + battle.warnings
        if (problems.isNotEmpty()) {
            val warning = MaterialTheme.colorScheme.warningColors
            Surface(
                color = warning.container,
                contentColor = warning.onContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        val replay = battle.replay
        if (replay != null) {
            SectionTitle("You brought")
            Sprites(replay.player1.selection, leads = 2, megaEvolution = replay.player1.megaEvolution)
        }
        if (battle.battle.opponentPreviewImages.isNotEmpty()) {
            SectionTitle("Opponent's team preview")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                battle.battle.opponentPreviewImages.forEach { PreviewImage(it) }
            }
            val known = battle.battle.opponentPreview.count { it != null }
            Text(
                when {
                    battle.battle.opponentPreview.isEmpty() ->
                        "As shown on the video: the game doesn't name them. Add those not seen in battle in the Opponent page."
                    known == battle.battle.opponentPreview.size ->
                        "As shown on the video: all were recognized. Check them in the Opponent page."
                    else ->
                        "As shown on the video: $known of ${battle.battle.opponentPreview.size} were recognized. " +
                            "Add the others in the Opponent page."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (replay != null) {
            SectionTitle("Opponent's Pokémon seen in battle")
            Sprites(replay.player2.selection, leads = 2, megaEvolution = replay.player2.megaEvolution)
        }
        val revealed = battle.completedBattle.opponentRevealed.filter { it.abilityIds.isNotEmpty() || it.itemIds.isNotEmpty() }
        if (revealed.isNotEmpty()) {
            SectionTitle("Revealed")
            revealed.forEach { pokemon ->
                val details = (pokemon.abilityIds + pokemon.itemIds).map(PokemonNormalizer::pretty)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PokemonSprite(PokemonName(pokemon.speciesId), Modifier.size(40.dp))
                    Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
