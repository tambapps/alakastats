package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.add
import alakastats.composeapp.generated.resources.edit
import alakastats.composeapp.generated.resources.championtier
import alakastats.composeapp.generated.resources.greatballtier
import alakastats.composeapp.generated.resources.masterballtier
import alakastats.composeapp.generated.resources.mega
import alakastats.composeapp.generated.resources.pokeballtier
import alakastats.composeapp.generated.resources.ultraballtier
import alakastats.composeapp.generated.resources.movie
import alakastats.composeapp.generated.resources.notes
import alakastats.composeapp.generated.resources.open_in_new
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.result.ResultEffect
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.TeraType
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.OpenTeamSheet
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.RankedStanding
import com.tambapps.pokemon.PokemonNormalizer
import com.tambapps.pokemon.alakastats.ui.screen.ladder.formatRating
import kotlin.math.abs
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.isYouPlayer1
import com.tambapps.pokemon.alakastats.domain.model.canEditUnseen
import com.tambapps.pokemon.alakastats.domain.model.getYouPlayer
import com.tambapps.pokemon.alakastats.domain.model.isShowdownReplayUrl
import com.tambapps.pokemon.alakastats.domain.model.withNamesOf
import com.tambapps.pokemon.alakastats.ui.composables.hideKeyboardOnTap
import com.tambapps.pokemon.alakastats.ui.composables.rememberPokedex
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.composables.FabLayout
import com.tambapps.pokemon.alakastats.ui.composables.LOOSE_COLOR
import com.tambapps.pokemon.alakastats.ui.composables.ScrollToTopIfNeeded
import com.tambapps.pokemon.alakastats.ui.composables.Tooltip
import com.tambapps.pokemon.alakastats.ui.composables.VerticalPokepaste
import com.tambapps.pokemon.alakastats.ui.composables.WIN_COLOR
import androidx.compose.runtime.LaunchedEffect
import com.tambapps.pokemon.alakastats.ui.model.indexOfReplay
import com.tambapps.pokemon.alakastats.ui.model.replayDetails
import com.tambapps.pokemon.alakastats.ui.screen.replayviewer.ReplayViewerDialog
import com.tambapps.pokemon.alakastats.ui.screen.replayviewer.textToCopy
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.FiltersBar
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.rememberGuardedChange
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.TeamlyticsFiltersTabViewModel
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonArtwork
import com.tambapps.pokemon.alakastats.ui.service.TeraTypeImage
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.VideoBattlesSaved
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.VideoImportStatusCard
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.canImportVideos
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.fabPadding
import com.tambapps.pokemon.alakastats.ui.theme.warningColors
import com.tambapps.pokemon.alakastats.util.copyToClipboard
import com.tambapps.pokemon.alakastats.util.titlecase
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

// the filters bar, the header, the hint about outdated replays, the banner about unidentified replays and the selection
// bar, on mobile and on desktop
private const val REPLAY_LIST_ITEMS_BEFORE_REPLAYS = 5

@Composable
fun TeamReplayTab(viewModel: TeamReplayViewModel) {
    val isCompact = LocalIsCompact.current
    val snackBar = LocalSnackBar.current
    // what the manual replay screen sends when coming back from it
    ResultEffect<ReplayAnalytics> { viewModel.saveManualReplay(snackBar, it) }
    // what the video import screen saved in the team
    ResultEffect<VideoBattlesSaved> { if (viewModel.team.id in it.teamIds) viewModel.reloadTeam() }
    FabLayout(
        fab = {
            AddReplayButton(viewModel)
        }
    ) {
        val scrollState = rememberLazyListState()
        if (viewModel.hasNoReplaysToShow) {
            NoReplay(viewModel)
        } else if (isCompact) {
            TeamReplayTabMobile(viewModel, scrollState)
        } else {
            TeamReplayTabDesktop(viewModel, scrollState)
        }
        ScrollToTopIfNeeded(viewModel, scrollState)
        if (canImportVideos) {
            // on the other side of the add FAB, the import going on while the user is elsewhere
            Box(Modifier.fillMaxSize().padding(fabPadding), contentAlignment = Alignment.BottomStart) {
                VideoImportStatusCard(viewModel.team.id)
            }
        }
        val replayRefToShow = viewModel.useCase.replayRefToShow
        LaunchedEffect(replayRefToShow, viewModel.isGroupBySeriesLoaded) {
            if (replayRefToShow != null && viewModel.isGroupBySeriesLoaded) {
                val index = viewModel.replayItems.indexOfReplay(replayRefToShow)
                // nothing to do for a replay that isn't there
                if (index >= 0) scrollState.scrollToItem(REPLAY_LIST_ITEMS_BEFORE_REPLAYS + index)
                viewModel.useCase.onReplayShown()
            }
        }

        if (viewModel.showAddReplayDialog) {
            AddReplayDialog(viewModel)
        }
        viewModel.replayToNote?.let {
            NotesDialog(viewModel, it)
        }
        viewModel.unseenEdition?.let {
            UnseenDialog(viewModel, it)
        }
        if (viewModel.replaysToRemove.isNotEmpty()) {
            RemoveReplayDialog(viewModel)
        }
        if (viewModel.showSdNamesDialog) {
            SdNamesDialog(viewModel)
        }
    }
}

@Composable
private fun AddReplayButton(viewModel: TeamReplayViewModel, modifier: Modifier = Modifier) {
    // a viewer of a shared team can't add replays
    if (viewModel.isReadOnly) return
    val guardedChange = rememberGuardedChange()
    FloatingActionButton(
        onClick = {
            if (!viewModel.isLoading) {
                guardedChange { viewModel.showAddReplayDialog() }
            }
        },
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(Res.drawable.add),
            contentDescription = "Add",
        )
    }
}

/**
 * The Showdown replays' URLs first, the most common way of adding replays, then the other ways (in a section of their
 * own, not to be mistaken for the dialog's actions), and the dialog's actions: Cancel and Add
 */
@Composable
private fun AddReplayDialog(viewModel: TeamReplayViewModel) {
    val navigator = LocalAppNavigator.current
    val snackBar = LocalSnackBar.current
    AlertDialog(
        onDismissRequest = { viewModel.hideAddReplayDialog() },
        modifier = Modifier.hideKeyboardOnTap(),
        title = { Text("Add Replay(s)") },
        text = {
            Column {
                Text(
                    text = "Showdown replay URLs, separated by commas or spaces",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = viewModel.replayUrlsText,
                    onValueChange = { viewModel.updateReplayUrlsText(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://replay.pokemonshowdown.com/...") },
                )

                viewModel.getValidationMessage()?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message.contains("No valid")) Color.Red else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                OrDivider(Modifier.padding(vertical = 16.dp))
                OtherWaysToAddReplays(
                    onEnterManually = {
                        viewModel.hideAddReplayDialog()
                        navigator.push(AppRoute.ManualReplay(viewModel.team.id))
                    },
                    onFromAVideo = if (canImportVideos) {
                        {
                            viewModel.hideAddReplayDialog()
                            navigator.push(AppRoute.VideoImport(viewModel.team.id))
                        }
                    } else null,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.addReplays(snackBar) },
                enabled = viewModel.replayUrlsText.isNotBlank() && viewModel.getValidationMessage()
                    ?.contains("No valid") != true
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.hideAddReplayDialog() }) {
                Text("Cancel")
            }
        }
    )
}

/** ───── or ───── */
@Composable
private fun OrDivider(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f))
        Text(
            "or",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(Modifier.weight(1f))
    }
}

/**
 * Entering a replay by hand and, where videos can be read (see [canImportVideos]), reading them from a video: side by
 * side, one below the other on a compact screen where they wouldn't fit
 *
 * @param onFromAVideo null where videos can't be read
 */
@Composable
private fun OtherWaysToAddReplays(onEnterManually: () -> Unit, onFromAVideo: (() -> Unit)?) {
    val enterManually = @Composable { modifier: Modifier ->
        OtherWayToAddReplays("Enter manually", Res.drawable.edit, onEnterManually, modifier)
    }
    val fromAVideo = onFromAVideo?.let {
        @Composable { modifier: Modifier -> OtherWayToAddReplays("From a video", Res.drawable.movie, it, modifier) }
    }
    if (fromAVideo == null) {
        enterManually(Modifier.fillMaxWidth())
    } else if (LocalIsCompact.current) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            enterManually(Modifier.fillMaxWidth())
            fromAVideo(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            enterManually(Modifier.weight(1f))
            fromAVideo(Modifier.weight(1f))
        }
    }
}

@Composable
private fun OtherWayToAddReplays(text: String, icon: DrawableResource, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NotesDialog(viewModel: TeamReplayViewModel, replay: ReplayAnalytics) {
    val alreadyHasNotes = !replay.notes.isNullOrBlank()

    AlertDialog(
        onDismissRequest = { viewModel.hideNoteReplayDialog() },
        modifier = Modifier.hideKeyboardOnTap(),
        title = { Text("Note Replay") },
        text = {
            Column {
                OutlinedTextField(
                    value = viewModel.replayNotesText,
                    onValueChange = { viewModel.replayNotesText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Notes") },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.editNotes(viewModel.replayNotesText) },
            ) {
                Text(if (alreadyHasNotes) "Edit Notes" else "Add Notes")
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.hideNoteReplayDialog() }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RemoveReplayDialog(viewModel: TeamReplayViewModel) {
    val snackBar = LocalSnackBar.current
    val count = viewModel.replaysToRemove.size
    AlertDialog(
        onDismissRequest = { viewModel.hideRemoveReplayDialog() },
        title = { Text(if (count == 1) "Remove replay" else "Remove replays") },
        text = {
            Column {
                Text(
                    text = if (count == 1) "Are you sure you want to remove this replay?"
                    else "Are you sure you want to remove these $count replays?",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.removeReplays(snackBar) },
            ) {
                Text("Remove", color = Color.Red)
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.hideRemoveReplayDialog() }) {
                Text("Cancel")
            }
        }
    )
}

private val playerNameTextStyle @Composable get() = MaterialTheme.typography.titleLarge

@Composable
internal fun ColumnScope.PlayerNameEloText(player: Player, playerName: String) {
    Text(playerName, style = playerNameTextStyle)
    Spacer(Modifier.height(8.dp))

    // Pokémon Champions' ratings have decimals, the Elo being them rounded
    val ratingBefore = player.standingBefore?.rating
    val ratingAfter = player.standingAfter?.rating
    if (ratingBefore != null && ratingAfter != null) {
        EloChange(formatRating(ratingBefore), formatRating(ratingAfter), ratingAfter - ratingBefore, formatRating(abs(ratingAfter - ratingBefore)))
    } else if (player.beforeElo != null && player.afterElo != null) {
        val change = player.afterElo - player.beforeElo
        EloChange(player.beforeElo.toString(), player.afterElo.toString(), change.toDouble(), abs(change).toString())
    } else if (ratingBefore != null || player.beforeElo != null) {
        SelectionContainer {
            Text(ratingBefore?.let(::formatRating) ?: player.beforeElo.toString(), style = playerNameTextStyle)
        }
    }
    RankedStandingText(player)
}

/** e.g. 1875 → 1888 (+13), the change going below when there isn't the room */
@Composable
private fun EloChange(before: String, after: String, change: Double, absoluteChange: String) {
    val outputColor = if (change > 0) WIN_COLOR else LOOSE_COLOR
    FlowRow(horizontalArrangement = Arrangement.Center) {
        SelectionContainer(Modifier.alignByBaseline()) {
            Text(
                buildAnnotatedString {
                    append("$before → ")
                    withStyle(SpanStyle(color = outputColor)) { append(after) }
                },
                style = playerNameTextStyle,
            )
        }
        Text(
            text = " (${if (change > 0) "+" else if (change < 0) "-" else ""}$absoluteChange)",
            style = MaterialTheme.typography.bodyLarge,
            color = outputColor,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/**
 * In Pokémon Champions' ranked battles, the rank's logo with its level, e.g. [Master Ball] 2 → [Master Ball] 1 · #860.
 * A rank without logo is written
 */
@Composable
private fun RankedStandingText(player: Player) {
    val standings = listOfNotNull(player.standingBefore, player.standingAfter)
        .filter { it.rank != null || it.level != null }
    val position = player.standingAfter?.position ?: player.standingBefore?.position
    if (standings.isEmpty() && position == null) return
    val style = rankedStandingTextStyle
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        modifier = Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        standings.forEachIndexed { index, standing ->
            if (index > 0) Text(" → ", style = style, color = color)
            RankedStandingBadge(standing)
        }
        if (position != null) {
            Text(if (standings.isEmpty()) "#$position" else " · #$position", style = style, color = color)
        }
    }
}

// big enough next to the rank's logo
private val rankedStandingTextStyle @Composable get() = MaterialTheme.typography.titleMedium

@Composable
private fun RankedStandingBadge(standing: RankedStanding) {
    val style = rankedStandingTextStyle
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val logo = standing.rank?.let(::rankLogo)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (logo != null) {
            Tooltip(standing.rank) {
                Image(painterResource(logo), contentDescription = standing.rank, modifier = Modifier.size(48.dp))
            }
            // the Champion rank is a single one, without levels
            standing.level?.takeIf { logo != Res.drawable.championtier }?.let { Text("$it", style = style, color = color) }
        } else {
            Text(listOfNotNull(standing.rank, standing.level?.let { "level $it" }).joinToString(" "), style = style, color = color)
        }
    }
}

/** The logo of a rank of Pokémon Champions, named in French as read on the videos, or in English */
private fun rankLogo(rank: String): DrawableResource? = when (PokemonNormalizer.normalize(rank)) {
    "poké-ball", "poke-ball" -> Res.drawable.pokeballtier
    "super-ball", "great-ball" -> Res.drawable.greatballtier
    "hyper-ball", "ultra-ball" -> Res.drawable.ultraballtier
    "master-ball" -> Res.drawable.masterballtier
    "champion" -> Res.drawable.championtier
    else -> null
}

@Composable
internal fun ViewReplayButton(
    team: Teamlytics,
    replay: ReplayAnalytics,
    url: String,
    modifier: Modifier = Modifier
) {
    if (!isShowdownReplayUrl(url)) {
        // e.g. a YouTube video: opened in a new tab
        val uriHandler = LocalUriHandler.current
        OutlinedButton(modifier = modifier, onClick = { uriHandler.openUri(url) }) {
            Text("Replay")
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(Res.drawable.open_in_new),
                contentDescription = "Opens in a new tab",
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
        }
        return
    }
    val asP2 = !replay.isYouPlayer1(team.sdNames)
    var browserUrl = url.removeSuffix(".json")
    if (asP2) {
        browserUrl += "?p2"
    }
    var showViewer by remember { mutableStateOf(false) }

    OutlinedButton(
        modifier = modifier,
        onClick = { showViewer = true },
    ) {
        Text("Replay")
    }
    if (showViewer) {
        ReplayViewerDialog(url, browserUrl, replay.textToCopy(), asP2, onDismissRequest = { showViewer = false })
    }
}

@Composable
internal fun OtsButton(
    format: Format,
    player: Player,
    ots: OpenTeamSheet,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(
        modifier = modifier,
        onClick = { showDialog = true },
    ) {
        Text("OTS")
    }
    if (showDialog) OtsDialog(player.name.value, format, ots, onDismissRequest = { showDialog = false })
}

/** A player's open team sheet, which can be copied as a Pokepaste */
@Composable
internal fun OtsDialog(playerName: String, format: Format, ots: OpenTeamSheet, onDismissRequest: () -> Unit) {
    // Showdown's sheets, those of the replays saved included, don't have the exact names
    val pokedex = rememberPokedex()
    val pokepaste = remember(ots, pokedex) { (pokedex?.let(ots::withNamesOf) ?: ots).toPokepaste() }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("$playerName's team") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
            ) {
                // Mobile on purpose because we want a vertical pokepaste display on desktop too, as
                // for some mysterious reason the dialog can't have full screen width
                VerticalPokepaste(pokepaste, format)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("OK")
            }
        },
        dismissButton = {
            val snackbar = LocalSnackBar.current
            val clipboardManager = LocalClipboard.current
            val scope = rememberCoroutineScope()
            TextButton(onClick = {
                onDismissRequest()
                scope.launch {
                    if (copyToClipboard(
                            clipboardManager,
                            label = "$playerName's OTS",
                            text = pokepaste.toPokePasteString()
                        )
                    ) {
                        snackbar.show("Copied to clipboard")
                    } else {
                        snackbar.show("Copy to clipboard not supported")
                    }
                }
            }) {
                Text("COPY")
            }
        }
    )
}

@Composable
internal fun SelectedPokemon(
    pokemon: PokemonName,
    megaPokemon: PokemonName?,
    teraType: TeraType?,
    isYouPlayer: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val scale = 0.75f
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            contentAlignment = Alignment.Center
        ) {
            PokemonArtwork(
                megaPokemon ?: pokemon,
                modifier = Modifier.height(128.dp),
                facingDirection = if (isYouPlayer) FacingDirection.RIGHT else FacingDirection.LEFT
            )
        }
        val offset = 16.dp
        megaPokemon?.let {
            Image(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 0.dp, y = -offset)
                    .size(50.dp),
                painter = painterResource(Res.drawable.mega),
                contentDescription = "Mega",
            )
        }

        teraType?.let { teraType ->
            Tooltip(teraType.name.titlecase(), modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 0.dp, y = -offset)
            ) {
                TeraTypeImage(
                    teraType, modifier = Modifier.size(50.dp)
                )
            }
        }
    }
}

@Composable
internal fun ReplayDropDownMenu(
    isMenuExpandedState: MutableState<Boolean>,
    viewModel: TeamReplayViewModel,
    replay: ReplayAnalytics
) {
    DropdownMenu(
        expanded = isMenuExpandedState.value,
        onDismissRequest = { isMenuExpandedState.value = false }
    ) {
        val snackBar = LocalSnackBar.current
        val alreadyHasNotes = !replay.notes.isNullOrBlank()
        // a viewer of a shared team can't change the replays
        if (viewModel.isReadOnly) {
            DropdownMenuItem(text = { Text("Shared with you as a viewer") }, onClick = { isMenuExpandedState.value = false }, enabled = false)
            return@DropdownMenu
        }

        val guardedChange = rememberGuardedChange()
        // only manual replays can be edited, the others are what showdown says they are, except for the Pokémon brought
        // that it doesn't tell
        if (replay.isManual) {
            val navigator = LocalAppNavigator.current
            DropdownMenuItem(
                text = { Text("Edit") },
                onClick = {
                    isMenuExpandedState.value = false
                    guardedChange {
                        navigator.push(AppRoute.ManualReplay(viewModel.team.id, replay.reference))
                    }
                }
            )
        }

        if (viewModel.team.canEditUnseen(replay)) {
            val hasUnseen = viewModel.team.getYouPlayer(replay).unseen.isNotEmpty()
            DropdownMenuItem(
                text = { Text(if (hasUnseen) "Edit selection" else "Complete selection") },
                onClick = {
                    guardedChange { viewModel.showUnseenDialog(replay) }
                    isMenuExpandedState.value = false
                }
            )
        }

        // a manual replay's notes are edited with the rest of it
        if (!replay.isManual) {
            DropdownMenuItem(
                text = {
                    Text(
                        if (!alreadyHasNotes) "Add notes" else "Edit notes"
                    )
                },
                onClick = {
                    guardedChange { viewModel.showNoteReplayDialog(replay) }
                    isMenuExpandedState.value = false
                }
            )

            if (alreadyHasNotes) {
                DropdownMenuItem(
                    text = { Text("Remove notes") },
                    onClick = {
                        guardedChange { viewModel.editNotes(replay, null) }
                        isMenuExpandedState.value = false
                    }
                )
            }
        }

        // another link (e.g. a YouTube video) has nothing to fetch
        replay.showdownUrl?.let { replayUrl ->
            DropdownMenuItem(
                text = { Text("Reload") },
                onClick = {
                    guardedChange { viewModel.reloadReplay(snackBar, replay, replayUrl) }
                    isMenuExpandedState.value = false
                }
            )
        }

        DropdownMenuItem(
            text = { Text("Delete") },
            onClick = {
                guardedChange { viewModel.showRemoveReplayDialog(replay) }
                isMenuExpandedState.value = false
            }
        )
    }
}

@Composable
internal fun VsText(
    currentPlayer: Player,
    opponentPlayer: Player,
    gameOutcome: GameOutcome,
    isInternalMatch: Boolean,
    replay: ReplayAnalytics,
    modifier: Modifier = Modifier,
    // no player is the team's: which one to see it from is unknown
    isUnidentified: Boolean = false,
    // in its series' card, which already tells the opponent: the game's number is enough
    inSeries: Boolean = false,
    // the card is folded: its notes aren't shown
    showNotesIcon: Boolean = false,
) {
    val gameTitle = replay.bestOf?.takeIf { inSeries }?.let { "Game ${it.game}" }
    val text = when {
        gameTitle != null -> gameTitle
        // in the replay's order, as neither is the team's
        isUnidentified -> "${replay.player1.name.value} VS ${replay.player2.name.value}"
        gameOutcome == GameOutcome.UNKNOWN -> "${currentPlayer.name.value} VS ${opponentPlayer.name.value}"
        // both players are the user's: the outcome is the first one's
        isInternalMatch -> "${currentPlayer.name.value} VS ${opponentPlayer.name.value}"
        else -> "VS ${opponentPlayer.name.value}"
    }
    Column(modifier = modifier.padding(start = 8.dp)) {
        SelectionContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (gameTitle != null) FontWeight.Bold else null,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
        }
        val details = replayDetails(replay, inSeries = inSeries)
        val hasNotesIcon = showNotesIcon && !replay.notes.isNullOrBlank()
        if (details.isNotEmpty() || hasNotesIcon) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasNotesIcon) {
                    Icon(
                        painter = painterResource(Res.drawable.notes),
                        contentDescription = "Has notes",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isInternalMatch) {
            Text(
                text = "Internal match, not counted in the stats",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isUnidentified) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WarningIcon()
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Neither player is among the team's Showdown names",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.warningColors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun NoReplay(viewModel: TeamlyticsFiltersTabViewModel) {
    // the message below the filters, not under them: on mobile, the filters reach the middle of the screen
    Column(Modifier.fillMaxSize()) {
        FiltersBar(viewModel, Modifier.padding(16.dp))
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Text(if (!viewModel.useCase.hasFilteredReplays) "No replays were found" else "No replays matched the filters")
        }
    }
}
