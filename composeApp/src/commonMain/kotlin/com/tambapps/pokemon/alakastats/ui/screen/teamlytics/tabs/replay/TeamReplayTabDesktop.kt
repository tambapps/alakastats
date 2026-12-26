package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.more_vert
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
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
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.model.ReplayListItem
import com.tambapps.pokemon.alakastats.ui.composables.MyCard
import com.tambapps.pokemon.alakastats.ui.composables.PokemonTeamPreview
import com.tambapps.pokemon.alakastats.ui.composables.Tooltip
import com.tambapps.pokemon.alakastats.ui.composables.cardGradientColors
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.FiltersBar
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.Header
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.defaultIconColor
import com.tambapps.pokemon.alakastats.ui.theme.teamlyticsTabPaddingBottom
import com.tambapps.pokemon.util.MegaUtils.toMega
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun TeamReplayTabDesktop(viewModel: TeamReplayViewModel, scrollState: LazyListState) {
    val team = viewModel.team
    LaunchedEffect(viewModel.useCase.filters, viewModel.sort, viewModel.groupBySeries) {
        scrollState.scrollToItem(index = 0, scrollOffset = 0)
    }
    LazyColumnWithScrollbar(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        state = scrollState,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            FiltersBar(viewModel, headerActions = {
                GroupBySeriesChip(viewModel, Modifier.padding(end = 8.dp))
                ReplaySortChip(viewModel.sort, viewModel::applySort)
            })
            Spacer(Modifier.padding(16.dp))
        }
        item {
            Header(viewModel.useCase)
        }
        item {
            ReloadOutdatedReplaysHint(viewModel, Modifier.padding(bottom = 16.dp))
        }
        item {
            UnidentifiedReplaysBanner(viewModel, Modifier.padding(bottom = 16.dp))
        }
        replaySelectionItem(viewModel)
        itemsIndexed(viewModel.replayItems) { index, item ->
            ReplayListItemView(
                team,
                item,
                selectedRefs = if (viewModel.isSelecting) viewModel.selectedRefs else null,
                isSelectable = viewModel::isSelectable,
                onSeriesSelectionToggle = { viewModel.toggleSelection(it.games) },
            ) { replay ->
                DesktopReplay(viewModel, team, replay, inSeries = item is ReplayListItem.Series)
            }
            Spacer(Modifier.height(32.dp))
        }
        item {
            // just to be able to scroll past Fab button
            Spacer(Modifier.height(teamlyticsTabPaddingBottom))
        }
    }
}

@Composable
fun ExpandableDesktopReplay(
    team: Teamlytics,
    replay: ReplayAnalytics,
) {
    val (currentPlayer, opponentPlayer) = team.getPlayers(replay)
    val gameOutput = team.getGameOutcome(replay)

    ExpansionTile(
        title = {
            HeadRow(
                team,
                replay,
                gameOutput,
                currentPlayer = currentPlayer,
                opponentPlayer = opponentPlayer,
                viewModel = null
            )
        },
    ) {
        ReplayContent(
            replay,
            gameOutput,
            currentPlayer = currentPlayer,
            opponentPlayer = opponentPlayer,
            viewModel = null,
            isUnidentified = team.isUnidentified(replay),
        )
    }
}

/**
 * @param inSeries shown in its series' card: bordered to tell it apart from the other games, and titled with its number
 * rather than the opponent the series' card already tells
 */
@Composable
fun DesktopReplay(viewModel: TeamReplayViewModel, team: Teamlytics, replay: ReplayAnalytics, inSeries: Boolean = false) {
    val (currentPlayer, opponentPlayer) = team.getPlayers(replay)
    val gameOutput = team.getGameOutcome(replay)
    // null when not selecting: a click then selects it
    val selected = if (viewModel.isSelecting && viewModel.isSelectable(replay)) replay.reference in viewModel.selectedRefs else null
    MyCard(
        onClick = if (selected != null) ({ viewModel.toggleSelection(replay) }) else null,
        modifier = Modifier.fillMaxWidth(),
        gradientBackgroundColors = cardGradientColors,
        // as the expandable cards
        border = when {
            selected == true -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            inSeries -> BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
            else -> null
        },
    ) {
        HeadRow(
            team,
            replay,
            gameOutput,
            currentPlayer = currentPlayer,
            opponentPlayer = opponentPlayer,
            viewModel,
            inSeries = inSeries,
            selected = selected,
        )
        Spacer(Modifier.height(16.dp))
        ReplayContent(
            replay,
            gameOutput,
            currentPlayer = currentPlayer,
            opponentPlayer = opponentPlayer,
            viewModel,
            isUnidentified = team.isUnidentified(replay),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HeadRow(
    team: Teamlytics,
    replay: ReplayAnalytics,
    gameOutcome: GameOutcome,
    currentPlayer: Player,
    opponentPlayer: Player,
    viewModel: TeamReplayViewModel?,
    inSeries: Boolean = false,
    // null when not selecting
    selected: Boolean? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // in a series, no team makes the row taller than its title
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = if (inSeries) 12.dp else 0.dp)
    ) {
        // the card's click selects it
        selected?.let { Checkbox(checked = it, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp)) }
        GameOutcomeCard(gameOutcome)
        val isUnidentified = team.isUnidentified(replay)
        VsText(currentPlayer, opponentPlayer, gameOutcome, team.isInternalMatch(replay), replay, inSeries = inSeries,
            isUnidentified = isUnidentified)
        Spacer(Modifier.width(16.dp))
        if (isUnidentified) {
            // the opponent's team is unknown: the card shows both
            Spacer(Modifier.weight(1f))
            viewModel?.let { EditSdNamesButton(it) }
        } else if (inSeries) {
            // the series' card shows the team and its sheet, and the game what was brought, just below
            Spacer(Modifier.weight(1f))
        } else if (gameOutcome != GameOutcome.UNKNOWN) {
            PokemonTeamPreview(opponentPlayer,
                modifier = if (LocalIsCompact.current) Modifier else Modifier.weight(1f), fillWidth = true)

            opponentPlayer.ots?.let { openTeamSheet ->
                Spacer(Modifier.width(16.dp))
                OtsButton(team.format, opponentPlayer, opponentPlayer.ots)
            }
        }
        replay.url?.let { replayUrl ->
            Spacer(Modifier.width(20.dp))
            ViewReplayButton(team, replay, replayUrl)
        }
        Spacer(Modifier.width(20.dp))
        MovesUsedButton(team, replay, Modifier.padding(end = 20.dp))

        if (viewModel != null) {
            val isMenuExpandedState = remember { mutableStateOf(false) }
            IconButton(onClick = { isMenuExpandedState.value = !isMenuExpandedState.value }) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    painter = painterResource(Res.drawable.more_vert),
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.defaultIconColor
                )
                ReplayDropDownMenu(isMenuExpandedState, viewModel, replay)
            }
        }
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun ReplayContent(
    replay: ReplayAnalytics,
    gameOutcome: GameOutcome,
    currentPlayer: Player,
    opponentPlayer: Player,
    viewModel: TeamReplayViewModel?,
    isUnidentified: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        // neither player is the team's: both are shown by their names, in the replay's order
        DesktopPlayer(
            modifier = Modifier.weight(1f),
            player = if (isUnidentified) replay.player1 else currentPlayer,
            playerName = if (isUnidentified) replay.player1.name.value else "You",
            useAlternativeSurfaceContainer = viewModel == null,
            isYouPlayer = true
        )
        Spacer(Modifier.width(8.dp))
        DesktopPlayer(
            modifier = Modifier.weight(1f),
            player = if (isUnidentified) replay.player2 else opponentPlayer,
            playerName = if (isUnidentified) replay.player2.name.value else "Opponent",
            useAlternativeSurfaceContainer = viewModel == null
        )
    }
    if (!replay.notes.isNullOrBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            replay.notes,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DesktopPlayer(
    modifier: Modifier,
    player: Player,
    playerName: String,
    useAlternativeSurfaceContainer: Boolean,
    isYouPlayer: Boolean = false
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlayerNameEloText(player, playerName)
        Spacer(Modifier.height(8.dp))
        DesktopSelection(
            player,
            useAlternativeSurfaceContainer = useAlternativeSurfaceContainer,
            isYouPlayer = isYouPlayer
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DesktopSelection(
    player: Player,
    useAlternativeSurfaceContainer: Boolean,
    isYouPlayer: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        player.broughtPokemons.chunked(2).forEachIndexed { index, chunk ->
            if (index == 1) {
                Spacer(Modifier.height(12.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .background(
                        color = if (useAlternativeSurfaceContainer) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(50.dp)
                    )
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .width(400.dp)
            ) {
                if (isYouPlayer) {
                    Text(
                        if (index == 0) "Lead" else "Back",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.width(16.dp))
                }
                chunk.forEachIndexed { cIndex, (pokemon, isSeen) ->
                    if (cIndex == 1) {
                        Spacer(Modifier.width(16.dp))
                    }
                    if (!isSeen) {
                        Tooltip(UNSEEN_TOOLTIP, Modifier.alpha(UNSEEN_ALPHA)) {
                            SelectedPokemon(
                                modifier = Modifier.widthIn(max = 175.dp),
                                pokemon = pokemon,
                                teraType = null,
                                isYouPlayer = isYouPlayer,
                                megaPokemon = null
                            )
                        }
                        return@forEachIndexed
                    }
                    val teraType =
                        player.terastallization?.takeIf { it.pokemon.matches(pokemon) }?.type
                    val megaPokemon = player.megaEvolution
                        ?.takeIf { it.pokemon.baseMatches(pokemon) }
                        ?.let { it.pokemon.toMega(it.item) }
                    SelectedPokemon(
                        modifier = Modifier.widthIn(max = 175.dp),
                        pokemon = pokemon,
                        teraType = teraType,
                        isYouPlayer = isYouPlayer,
                        megaPokemon = megaPokemon
                    )
                }
                if (!isYouPlayer) {
                    Spacer(Modifier.width(16.dp))
                    Text(
                        if (index == 0) "Lead" else "Back",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }
    }
}
