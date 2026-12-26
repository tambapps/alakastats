package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.mega
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.TeraType
import com.tambapps.pokemon.alakastats.ui.composables.Tooltip
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.service.TeraTypeImage
import com.tambapps.pokemon.alakastats.util.titlecase
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.getGameOutcome
import com.tambapps.pokemon.alakastats.domain.model.isInternalMatch
import com.tambapps.pokemon.alakastats.domain.model.isUnidentified
import com.tambapps.pokemon.alakastats.domain.model.getPlayers
import com.tambapps.pokemon.alakastats.ui.composables.ExpansionTile
import com.tambapps.pokemon.alakastats.ui.composables.GameOutcomeCard
import com.tambapps.pokemon.alakastats.ui.composables.PokemonTeamPreview
import com.tambapps.pokemon.alakastats.ui.model.ReplayListItem
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.FiltersBar
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.Header
import com.tambapps.pokemon.alakastats.ui.theme.tabReplaysTextMarginTopMobile
import com.tambapps.pokemon.alakastats.ui.theme.teamlyticsTabPaddingBottom
import com.tambapps.pokemon.util.MegaUtils.toMega

@Composable
internal fun TeamReplayTabMobile(viewModel: TeamReplayViewModel, scrollState: LazyListState) {
    val team = viewModel.team
    val items = viewModel.replayItems
    LaunchedEffect(viewModel.useCase.filters, viewModel.sort, viewModel.groupBySeries) {
        scrollState.scrollToItem(index = 0, scrollOffset = 0)
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        state = scrollState,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(Modifier.height(tabReplaysTextMarginTopMobile))
            FiltersBar(viewModel, headerActions = {
                GroupBySeriesChip(viewModel, Modifier.padding(end = 8.dp))
                ReplaySortChip(viewModel.sort, viewModel::applySort)
            })
            Spacer(Modifier.height(16.dp))
        }

        item {
            Header(viewModel.useCase)
        }

        item {
            ReloadOutdatedReplaysHint(viewModel, Modifier.padding(vertical = 8.dp))
        }

        item {
            UnidentifiedReplaysBanner(viewModel, Modifier.padding(vertical = 8.dp))
        }

        replaySelectionItem(viewModel)

        itemsIndexed(items) { index, item ->
            ReplayListItemView(
                team,
                item,
                selectedRefs = if (viewModel.isSelecting) viewModel.selectedRefs else null,
                isSelectable = viewModel::isSelectable,
                onSeriesSelectionToggle = { viewModel.toggleSelection(it.games) },
            ) { replay ->
                MobileReplay(viewModel, team, replay, inSeries = item is ReplayListItem.Series)
            }
            if (index < items.size - 1) {
                Spacer(Modifier.height(32.dp))
            }
        }

        item {
            // just to be able to scroll past Fab button
            Spacer(Modifier.height(teamlyticsTabPaddingBottom))
        }
    }

}

@Composable
private fun MobileReplay(viewModel: TeamReplayViewModel, team: Teamlytics, replay: ReplayAnalytics, inSeries: Boolean) {
    // null when not selecting: a tap then selects it rather than opening it
    val selected = if (viewModel.isSelecting && viewModel.isSelectable(replay)) replay.reference in viewModel.selectedRefs else null
    ReplayCompact(
        team,
        replay,
        viewModel,
        onClick = if (selected != null) ({ viewModel.toggleSelection(replay) }) else null,
        borderColor = if (selected == true) MaterialTheme.colorScheme.primary else null,
        inSeries = inSeries,
        selected = selected,
    )
}

/**
 * @param inSeries shown in its series' card: titled with its number rather than the opponent the series' card
 * already tells
 */
@Composable
fun ReplayCompact(
    team: Teamlytics,
    replay: ReplayAnalytics,
    viewModel: TeamReplayViewModel? = null,
    onClick: (() -> Unit)? = null,
    gradientBackgroundColors: List<Color>? = null,
    borderColor: Color? = null,
    inSeries: Boolean = false,
    // null when not selecting
    selected: Boolean? = null,
    ) {
    val (currentPlayer, opponentPlayer) = team.getPlayers(replay)
    val gameOutput = team.getGameOutcome(replay)
    val isUnidentified = team.isUnidentified(replay)
    ExpansionTile(
        title = { isExpanded ->
            // the tile's click selects it
            selected?.let { Checkbox(checked = it, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp)) }
            GameOutcomeCard(gameOutput)
            VsText(currentPlayer, opponentPlayer, gameOutput, team.isInternalMatch(replay), replay, inSeries = inSeries,
                showNotesIcon = !isExpanded, isUnidentified = isUnidentified)
        },
        subtitle = {
            // in a series, its card shows the team
            if (gameOutput != GameOutcome.UNKNOWN && !inSeries) {
                PokemonTeamPreview(opponentPlayer, fillWidth = true)
            }
        },
        menu = if (viewModel != null) ({ isMenuExpandedState ->
            ReplayDropDownMenu(isMenuExpandedState, viewModel, replay)
        }) else null,
        onClick=onClick,
        gradientBackgroundColors=gradientBackgroundColors,
        borderColor=borderColor
    ) {
        Column {
            Spacer(Modifier.height(8.dp))
            // in a series, its card has the sheet
            val ots = opponentPlayer.ots?.takeIf { !inSeries }
            if (gameOutput != GameOutcome.UNKNOWN && ots != null && replay.url != null) {
                Row(Modifier.fillMaxWidth()
                    .padding(horizontal = 8.dp)) {
                    Spacer(Modifier.weight(1f))
                    OtsButton(team.format, opponentPlayer, ots)
                    Spacer(Modifier.width(32.dp))
                    ViewReplayButton(team, replay, replay.url)
                    Spacer(Modifier.weight(1f))
                }
            } else if (gameOutput != GameOutcome.UNKNOWN && ots != null) {
                OtsButton(team.format, opponentPlayer, ots, modifier = Modifier.align(Alignment.CenterHorizontally))
            } else if (replay.url != null) {
                ViewReplayButton(team, replay, replay.url, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            MovesUsedButton(team, replay, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
            Spacer(Modifier.height(8.dp))

            if (isUnidentified && viewModel != null) {
                EditSdNamesButton(viewModel, Modifier.align(Alignment.CenterHorizontally))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                // neither player is the team's: both are shown by their names, in the replay's order
                MobilePlayer(
                    modifier = Modifier.weight(1f),
                    player = if (isUnidentified) replay.player1 else currentPlayer,
                    playerName = if (isUnidentified) replay.player1.name.value else "You",
                    isYouPlayer = true
                )

                MobilePlayer(
                    modifier = Modifier.weight(1f),
                    player = if (isUnidentified) replay.player2 else opponentPlayer,
                    playerName = if (isUnidentified) replay.player2.name.value else "Opponent",
                )
            }

            if (!replay.notes.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    replay.notes,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun MobilePlayer(modifier: Modifier, player: Player, playerName: String, isYouPlayer: Boolean = false) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlayerNameEloText(player, playerName)
        Spacer(Modifier.height(8.dp))

        // 2 by 2, the lead first: the artworks of the desktop would take a whole screen
        player.broughtPokemons.chunked(SELECTION_COLUMNS).forEachIndexed { index, line ->
            if (index == 0) {
                Text("Lead", style = MaterialTheme.typography.labelMedium, modifier = Modifier.alpha(0.7f))
            } else {
                Spacer(Modifier.height(4.dp))
            }
            Row {
                for ((pokemon, isSeen) in line) {
                    if (!isSeen) {
                        Tooltip(UNSEEN_TOOLTIP, Modifier.alpha(UNSEEN_ALPHA)) {
                            CompactSelectedPokemon(
                                pokemon = pokemon,
                                megaPokemon = null,
                                teraType = null,
                                isYouPlayer = isYouPlayer,
                            )
                        }
                        continue
                    }
                    val teraType = player.terastallization?.takeIf { it.pokemon.matches(pokemon) }?.type
                    val megaPokemon = player.megaEvolution
                        ?.takeIf { it.pokemon.baseMatches(pokemon) }
                        ?.let { it.pokemon.toMega(it.item) }
                    CompactSelectedPokemon(
                        pokemon = pokemon,
                        megaPokemon = megaPokemon,
                        teraType = teraType,
                        isYouPlayer = isYouPlayer,
                    )
                }
            }
        }
    }
}

private const val SELECTION_COLUMNS = 2
private val SELECTION_SPRITE_SIZE = 64.dp
private val SELECTION_BADGE_SIZE = 22.dp

/**
 * A brought Pokémon as a sprite, its Mega Evolution's when it Mega Evolved, with a small badge telling it or its Tera
 * type
 */
@Composable
private fun CompactSelectedPokemon(
    pokemon: PokemonName,
    megaPokemon: PokemonName?,
    teraType: TeraType?,
    isYouPlayer: Boolean,
) {
    Box(Modifier.size(SELECTION_SPRITE_SIZE)) {
        PokemonSprite(
            megaPokemon ?: pokemon,
            modifier = Modifier.fillMaxSize(),
            facingDirection = if (isYouPlayer) FacingDirection.RIGHT else FacingDirection.LEFT,
        )
        val badgeModifier = Modifier.align(Alignment.TopEnd).size(SELECTION_BADGE_SIZE)
        if (megaPokemon != null) {
            Image(painterResource(Res.drawable.mega), contentDescription = "Mega", modifier = badgeModifier)
        } else if (teraType != null) {
            Tooltip(teraType.name.titlecase(), modifier = Modifier.align(Alignment.TopEnd)) {
                TeraTypeImage(teraType, modifier = Modifier.size(SELECTION_BADGE_SIZE))
            }
        }
    }
}
