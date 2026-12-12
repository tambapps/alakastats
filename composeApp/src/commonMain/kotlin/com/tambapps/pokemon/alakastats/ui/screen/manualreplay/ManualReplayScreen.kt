@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tambapps.pokemon.alakastats.ui.screen.manualreplay

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.rememberDiscardChangesGuard
import com.tambapps.pokemon.alakastats.ui.composables.FabLayout
import com.tambapps.pokemon.alakastats.ui.composables.HideKeyboardButton
import com.tambapps.pokemon.alakastats.ui.composables.keyboardAwarePadding
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardActions
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.service.ItemImage
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.service.availablePokemonNames
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.util.MegaUtils
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.uuid.Uuid

/**
 * The replay is sent as a result to the previous screen, which saves it
 *
 * @param replayReference the manual replay to edit, null to create one
 */
@Composable
fun ManualReplayScreen(teamId: Uuid, replayReference: String?) {
    val loader = koinViewModel<ManualReplayLoaderViewModel> { parametersOf(teamId, replayReference) }
    LaunchedEffect(Unit) {
        loader.load()
    }
    when (val state = loader.state) {
        ManualReplayLoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ManualReplayLoadState.Failed -> {
            val navigator = LocalAppNavigator.current
            val snackBar = LocalSnackBar.current
            LaunchedEffect(Unit) {
                snackBar.show(state.message, SnackBar.Severity.ERROR)
                navigator.pop()
            }
        }
        is ManualReplayLoadState.Loaded -> {
            val viewModel = koinViewModel<ManualReplayViewModel> { parametersOf(state.team, state.formatData) }
            val navigator = LocalAppNavigator.current
            val resultEventBus = LocalResultEventBus.current
            ManualReplayForm(viewModel, state.replayToEdit) { replay ->
                resultEventBus.sendResult(replay)
                navigator.pop()
            }
        }
    }
}

/**
 * The form of a manual replay
 *
 * @param replayToEdit the replay the form starts from, null for an empty one
 * @param onDone what to do with the replay once complete
 * @param sidePanel shown next to the form on a wide screen, as a last tab on a narrow one, e.g. what was read on a video
 */
@Composable
internal fun ManualReplayForm(
    viewModel: ManualReplayViewModel,
    replayToEdit: ReplayAnalytics?,
    title: String = if (replayToEdit != null) "Edit Replay" else "Add Replay Manually",
    sidePanelTitle: String = "",
    sidePanel: (@Composable (Modifier) -> Unit)? = null,
    onDone: (ReplayAnalytics) -> Unit,
) {
    val navigator = LocalAppNavigator.current
    val snackBar = LocalSnackBar.current
    val scope = rememberCoroutineScope()
    val pages = ManualReplayPage.entries
    val isCompact = LocalIsCompact.current
    // the side panel is a last tab on a narrow screen
    val panelTab = sidePanel != null && isCompact
    val tabTitles = pages.map { it.title } + if (panelTab) listOf(sidePanelTitle) else emptyList()
    val pagerState = rememberPagerState(pageCount = { tabTitles.size })
    LaunchedEffect(Unit) {
        if (replayToEdit != null) {
            viewModel.prepareEdition(replayToEdit)
        }
    }
    // the back button, and the system's and browser's back. Not Done, which keeps what was entered
    val onLeave = rememberDiscardChangesGuard(
        hasChanges = { viewModel.hasChanges },
        message = "This replay has unsaved changes. Leave without saving them?",
        onLeave = navigator::pop,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { BackIconButton(onClick = onLeave) }
            )
        }
    ) { scaffoldPadding ->
        Box(modifier = Modifier.fillMaxSize().keyboardAwarePadding(scaffoldPadding)) {
            Row(Modifier.fillMaxSize()) {
                // the Done FAB at the bottom of the form, not of the side panel
                Box(Modifier.weight(1f)) {
                    FabLayout(
                        fab = {
                            DoneButton(enabled = viewModel.canBuildReplayAnalytics) {
                                val error = viewModel.validationError
                                if (error == null) {
                                    onDone(viewModel.buildReplayAnalytics())
                                } else {
                                    // bring the user where the missing information is asked
                                    scope.launch { pagerState.animateScrollToPage(error.page.ordinal) }
                                    snackBar.show(error.message, SnackBar.Severity.ERROR)
                                }
                            }
                        }
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            SecondaryTabRow(selectedTabIndex = pagerState.currentPage) {
                                tabTitles.forEachIndexed { index, tabTitle ->
                                    Tab(
                                        selected = pagerState.currentPage == index,
                                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                                        text = { Text(tabTitle) }
                                    )
                                }
                            }
                            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
                                // so that no page starts stuck to the tabs
                                Box(Modifier.fillMaxSize().padding(top = 16.dp)) {
                                    when (pages.getOrNull(page)) {
                                        ManualReplayPage.YOU -> YouPage(viewModel)
                                        ManualReplayPage.OPPONENT -> OpponentPage(viewModel)
                                        ManualReplayPage.NOTES -> NotesPage(viewModel)
                                        null -> sidePanel?.invoke(Modifier.fillMaxSize())
                                    }
                                }
                            }
                        }
                    }
                }
                if (sidePanel != null && !panelTab) {
                    VerticalDivider()
                    sidePanel(Modifier.width(SIDE_PANEL_WIDTH).fillMaxHeight())
                }
            }
            // on the other side of the Done FAB, which completes the replay
            HideKeyboardButton(Modifier.align(Alignment.BottomStart).padding(16.dp), floating = true)
        }
    }

    if (viewModel.showSelectPokemonDialog) {
        SelectPokemonDialog(viewModel)
    }
    if (viewModel.showPopularTeamsDialog) {
        SelectPopularTeamDialog(viewModel)
    }
    if (viewModel.showPokepasteDialog) {
        OpponentPokepasteDialog(viewModel)
    }
    viewModel.megaStoneSelectionFor?.let {
        SelectMegaStoneDialog(viewModel, it)
    }
}

@Composable
private fun DoneButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // FABs have no enabled flag, the disabled look has to be done through the colors. It stays
    // clickable on purpose, to tell the user what is missing
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor =
            if (enabled) FloatingActionButtonDefaults.containerColor
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        contentColor =
            if (enabled) contentColorFor(FloatingActionButtonDefaults.containerColor)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    ) {
        Text("Done")
    }
}

// both pages display pokemon cards the same way, only the cards themselves differ
@Composable
internal fun <T> ManualPokemonGrid(
    pokemonStates: List<T>,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    addCard: @Composable ((Modifier) -> Unit)? = null,
    card: @Composable (T, Modifier) -> Unit
) {
    if (LocalIsCompact.current) {
        ManualPokemonGridMobile(pokemonStates, modifier, header, addCard, card)
    } else {
        ManualPokemonGridDesktop(pokemonStates, modifier, header, addCard, card)
    }
}

private const val MOBILE_POKEMONS_PER_LINE = 3

private val SIDE_PANEL_WIDTH = 340.dp

@Composable
private fun OpponentPokepasteDialog(viewModel: ManualReplayViewModel) {
    val isLoading = viewModel.isLoadingPokepaste
    AlertDialog(
        onDismissRequest = { viewModel.hidePokepasteDialog() },
        title = { Text("Opponent's PokéPaste") },
        text = {
            OutlinedTextField(
                value = viewModel.pokepasteInput,
                onValueChange = viewModel::updatePokepasteInput,
                label = { Text("PokéPaste") },
                placeholder = {
                    Text(
                        if (viewModel.canLoadPokepasteLinks) "The pokepaste URL, or its content"
                        else "The pokepaste content (not the URL)"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 12,
                enabled = !isLoading,
                isError = viewModel.pokepasteError != null,
                supportingText = viewModel.pokepasteError?.let { error -> { Text(error) } },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.loadOpponentPokepaste() },
                enabled = viewModel.pokepasteInput.isNotBlank() && !isLoading
            ) {
                Text(if (isLoading) "Loading..." else "OK")
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.hidePokepasteDialog() }, enabled = !isLoading) {
                Text("Cancel")
            }
        }
    )
}

// same display as the common filters of the filters bar, a team is recognized by its sprites
@Composable
private fun SelectPopularTeamDialog(viewModel: ManualReplayViewModel) {
    val isCompact = LocalIsCompact.current
    val iconSize = if (isCompact) 56.dp else 64.dp
    val offset = iconSize * -0.1f

    AlertDialog(
        onDismissRequest = { viewModel.hidePopularTeamsDialog() },
        title = { Text("Popular Teams") },
        text = {
            FlowRow(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Center
            ) {
                viewModel.popularTeams.forEach { popularTeam ->
                    // a phone is too narrow for a whole team on a single line
                    val lines =
                        if (isCompact) popularTeam.pokemons.chunked(MOBILE_POKEMONS_PER_LINE)
                        else listOf(popularTeam.pokemons)
                    OutlinedButton(
                        onClick = { viewModel.selectPopularTeam(popularTeam) },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(all = 8.dp)
                    ) {
                        Column {
                            lines.forEach { line ->
                                Row {
                                    line.forEach {
                                        PokemonSprite(
                                            it,
                                            Modifier.size(iconSize)
                                                .scale(1.5f)
                                                .padding(all = 4.dp)
                                                .offset(y = offset)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { viewModel.hidePopularTeamsDialog() }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SelectMegaStoneDialog(viewModel: ManualReplayViewModel, pokemonState: ManualPokemonState) {
    val megaStones = remember(pokemonState.name) { MegaUtils.getMegaStones(pokemonState.name).toList() }

    AlertDialog(
        onDismissRequest = { viewModel.hideMegaStoneSelectionDialog() },
        title = { Text("Select Mega Stone") },
        text = {
            Column {
                megaStones.forEach { megaStone ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectMegaStone(pokemonState, megaStone) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ItemImage(megaStone, Modifier.size(40.dp))
                        Text(megaStone.pretty)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { viewModel.hideMegaStoneSelectionDialog() }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SelectPokemonDialog(viewModel: ManualReplayViewModel) {
    val allPokemons = availablePokemonNames()
    var text by remember { mutableStateOf("") }
    val pokemons = remember(text, viewModel.opponentPokemonStates.size) {
        allPokemons.filter {
            !viewModel.containsOpponentPokemon(it) &&
                    (text.isBlank() || it.value.contains(text, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = { viewModel.hideSelectPokemonDialog() },
        title = { Text("Select Pokemon") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Pokemon Name") },
                    singleLine = true,
                    keyboardOptions = searchKeyboardOptions,
                    keyboardActions = searchKeyboardActions(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumnWithScrollbar(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(pokemons) { pokemon ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.addOpponentPokemon(pokemon) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PokemonSprite(pokemon, Modifier.size(40.dp))
                            Text(pokemon.pretty)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { viewModel.hideSelectPokemonDialog() }) {
                Text("Cancel")
            }
        }
    )
}
