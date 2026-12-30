package com.tambapps.pokemon.alakastats.ui.screen.teamlytics

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.add
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swmansion.kmpwheelpicker.rememberWheelPickerState
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.PopularTeam
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.usecase.ManageReplayFiltersUseCase
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.composables.BotCheckStatus
import com.tambapps.pokemon.alakastats.ui.composables.SelectPokemonDialog
import com.tambapps.pokemon.alakastats.ui.composables.ClearTextButton
import com.tambapps.pokemon.alakastats.ui.composables.PokemonFilterChip
import com.tambapps.pokemon.alakastats.ui.composables.PopularTeamButton
import com.tambapps.pokemon.alakastats.ui.composables.PokemonWheelPicker
import com.tambapps.pokemon.alakastats.ui.composables.doneKeyboardActions
import com.tambapps.pokemon.alakastats.ui.composables.doneKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.composables.wheelPickerKeys
import com.tambapps.pokemon.alakastats.ui.composables.color
import com.tambapps.pokemon.alakastats.ui.composables.displayName
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.ui.text.font.FontWeight
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.alakastats.ui.model.ReplayFilters
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.TeamlyticsFiltersTabViewModel
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.defaultIconColor
import com.tambapps.pokemon.alakastats.util.isSdNameValid
import com.tambapps.pokemon.util.MegaUtils
import org.jetbrains.compose.resources.painterResource

private class FiltersViewModel(
    private val useCase: ManageReplayFiltersUseCase,
) {
    val filters get() = useCase.filters
    fun applyFilters(filters: ReplayFilters) = useCase.applyFilters(filters)
}

internal const val MAX_LEADS = 2

internal data class PokemonsFilter(
    val shortTitle: String,
    val title: String,
    val pokemons: List<PokemonFilter>,
    val allowLead: Boolean,
    val max: Int,
) {
    fun canAdd(pokemons: List<PokemonFilter>) = pokemons.size < max

    fun leadCount(pokemons: List<PokemonFilter>) = pokemons.count { it.asLead }

    // a lead can always stop leading, a Pokémon can lead while less than 2 do
    fun canToggleLead(pokemons: List<PokemonFilter>, pokemon: PokemonFilter) =
        allowLead && (pokemon.asLead || leadCount(pokemons) < MAX_LEADS)

    // the Pokémon switched to or from lead, the list unchanged when it can't be
    fun toggleLead(pokemons: List<PokemonFilter>, pokemon: PokemonFilter): List<PokemonFilter> =
        if (!canToggleLead(pokemons, pokemon)) pokemons
        else pokemons.map { if (it == pokemon) it.copy(asLead = !it.asLead) else it }
}

@Composable
fun FiltersBar(
    parentViewModel: TeamlyticsFiltersTabViewModel,
    modifier: Modifier = Modifier,
    additionalFilters: (@Composable () -> Unit)? = null,
    // displayed at the end of the title row, e.g. to sort what is filtered
    headerActions: (@Composable RowScope.() -> Unit)? = null,
) {
    val filters = parentViewModel.filters
    val viewModel = remember(filters) { FiltersViewModel(parentViewModel.useCase) }
    val opponentTeamFilter = remember(filters) {
        PokemonsFilter("Opp. Team", "Opponent's Team", filters.opponentTeam, allowLead = false, max = 6)
    }
    val opponentSelectionFilter = remember(filters) { PokemonsFilter("Opp. Selection", "Opponent's Selection", filters.opponentSelection, allowLead = true, max = 4) }
    val yourSelectionFilter = remember(filters) { PokemonsFilter("Your Selection", "Your Selection", filters.yourSelection, allowLead = true, max = 4) }
    val showPokemonDialogFilterState = remember { mutableStateOf<PokemonsFilter?>(null) }

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp).weight(1f))
                if (filters.hasAny()) {
                    TextButton(onClick = { viewModel.applyFilters(ReplayFilters()) }) {
                        Text("Clear all")
                    }
                }
                headerActions?.invoke(this)
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(filterButtonsSpacing),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                PokemonFilterButton(
                    filter = opponentTeamFilter,
                    dialogState = showPokemonDialogFilterState,
                    onClear = { viewModel.applyFilters(filters.copy(opponentTeam = emptyList())) }
                )

                PokemonFilterButton(
                    filter = opponentSelectionFilter,
                    dialogState = showPokemonDialogFilterState,
                    onClear = { viewModel.applyFilters(filters.copy(opponentSelection = emptyList())) }
                )

                PokemonFilterButton(
                    filter = yourSelectionFilter,
                    dialogState = showPokemonDialogFilterState,
                    onClear = { viewModel.applyFilters(filters.copy(yourSelection = emptyList())) }
                )

                UsernameButton(viewModel)

                GameOutcomeButton(viewModel)

                // the bots are looked for once it's on
                FilterBarToggle("No bots", selected = filters.noBots) {
                    viewModel.applyFilters(filters.copy(bots = if (filters.noBots) null else emptySet()))
                }

                additionalFilters?.invoke()
            }
            Spacer(Modifier.height(16.dp))
            parentViewModel.useCase.botCheck?.let { BotCheckStatus(it) }
        }
    }

    showPokemonDialogFilterState.value?.let { filter ->
        SetPokemonFilterDialog(
            filter = filter,
            onComplete = {
                when(filter) {
                    opponentTeamFilter -> viewModel.applyFilters(filters.copy(opponentTeam = it))
                    opponentSelectionFilter -> viewModel.applyFilters(filters.copy(opponentSelection = it))
                    yourSelectionFilter -> viewModel.applyFilters(filters.copy(yourSelection = it))
                }
            },
            onDismiss = { showPokemonDialogFilterState.value = null },
            myPokemons = when {
                filter == yourSelectionFilter -> remember { parentViewModel.useCase.originalTeam.pokePaste.pokemons.map { it.name } }
                else -> null
            },
            // only the Pokémon legal in the team's regulation are proposed
            format = parentViewModel.useCase.originalTeam.format,
            popularTeams = when (filter) {
                opponentTeamFilter -> parentViewModel.formatData?.popularTeams.orEmpty()
                else -> emptyList()
            },
        )
    }
}

@Composable
internal fun SetPokemonFilterDialog(
    filter: PokemonsFilter,
    onComplete: (List<PokemonFilter>) -> Unit,
    onDismiss: () -> Unit,
    myPokemons: List<PokemonName>? = null,
    // the regulation whose legal Pokémon only can be picked, all of them for none
    format: Format = Format.NONE,
    // teams applied as the filter in a click, e.g. the popular teams of the format for the opponent's team
    popularTeams: List<PopularTeam> = emptyList(),
) {
    val pokemons = remember { mutableStateListOf<PokemonFilter>().apply { addAll(filter.pokemons) } }
    var showAddPokemonDialog by remember { mutableStateOf(false) }

    AlertDialog(
        title = {
            Text(filter.title)
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    pokemons.forEach { pokemonFilter ->
                        PokemonFilterChip(
                            pokemonName = pokemonFilter.name,
                            onClick = { pokemons.remove(pokemonFilter) },
                            asLead = pokemonFilter.asLead,
                            onToggleLead = if (!filter.allowLead) null else ({
                                val toggled = filter.toggleLead(pokemons, pokemonFilter)
                                pokemons.clear()
                                pokemons.addAll(toggled)
                            }),
                            canToggleLead = filter.canToggleLead(pokemons, pokemonFilter),
                            onRemove = { pokemons.remove(pokemonFilter) },
                        )
                    }
                }

                if (filter.canAdd(pokemons)) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showAddPokemonDialog = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.add),
                            contentDescription = "Add Pokemon",
                            tint = MaterialTheme.colorScheme.defaultIconColor
                        )
                        Text("Add Pokemon")
                        Spacer(Modifier.width(8.dp))
                    }
                }

                if (popularTeams.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Popular Teams",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        popularTeams.forEach { team ->
                            PopularTeamButton(team, onClick = {
                                // the team only, not who leads: any lead of the team matches. A Mega is filtered as
                                // its base form: as a Mega, a game without OTS only matches if it Mega Evolved
                                onComplete(team.pokemons.map {
                                    PokemonFilter(if (it.isMega) MegaUtils.getPokemonOfMega(it) else it, asLead = false)
                                })
                                onDismiss()
                            })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onComplete(pokemons); onDismiss() }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text("Cancel")
            }

            TextButton(
                onClick = { pokemons.clear() }
            ) {
                Text("Clear")
            }
        },
        onDismissRequest = onDismiss
    )

    if (showAddPokemonDialog) {
        val pickOtherState = remember { mutableStateOf(false) }
        // added as a non-lead, the chip's "Lead" checkbox switching it
        val add = { name: PokemonName -> pokemons.add(PokemonFilter(name, asLead = false)) }
        if (!pickOtherState.value && myPokemons != null && myPokemons.isNotEmpty() && !LocalIsCompact.current) {
            // the wheel picker only suits a touch screen: the team is shown in a grid on desktop
            MyPokemonGridDialog(
                myPokemons = myPokemons,
                isSelected = { pName -> pokemons.any { it.name.matches(pName) } },
                onAdd = { add(it) },
                onDismissRequest = { showAddPokemonDialog = false },
                onPickAnother = { pickOtherState.value = true },
            )
        } else if (!pickOtherState.value && myPokemons != null && myPokemons.isNotEmpty()) {
            AddMyPokemonNameDialog(
                containsValidator = { pName -> pokemons.isNotEmpty() && pokemons.any { it.name.matches(pName) } },
                onDismissRequest = { showAddPokemonDialog = false },
                onAdd = { add(it) },
                myPokemons = myPokemons,
                pickOtherState = pickOtherState
            )
        } else {
            SelectPokemonDialog(
                containsValidator = { pName -> pokemons.isNotEmpty() && pokemons.any { it.name.matches(pName) } },
                onDismissRequest = { showAddPokemonDialog = false },
                onSelect = { add(it) },
                title = "Add Pokemon Filter",
                confirmButtonText = "Add",
                format = format,
            )
        }
    }
}

@Composable
fun FilterBarButton(
    onClick: () -> Unit,
    isCompact: Boolean = LocalIsCompact.current,
    contentPadding: PaddingValues = if (!isCompact) ButtonDefaults.ContentPadding else PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = FILTER_BUTTON_SHAPE,
        contentPadding = contentPadding,
        modifier = modifier,
        content=content)
}

private val FILTER_BUTTON_SHAPE = RoundedCornerShape(8.dp)

/** The space between the filters' buttons: less on a phone, where the room is scarce */
internal val filterButtonsSpacing: Dp
    @Composable get() = if (LocalIsCompact.current) 8.dp else 12.dp

/** A filter that is on or off, with the shape and size of the other filters' buttons: filled when on, as a selected chip */
@Composable
internal fun FilterBarToggle(text: String, selected: Boolean, onClick: () -> Unit) {
    val isCompact = LocalIsCompact.current
    OutlinedButton(
        onClick = onClick,
        shape = FILTER_BUTTON_SHAPE,
        contentPadding = if (!isCompact) ButtonDefaults.ContentPadding else PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = if (selected) ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) else ButtonDefaults.outlinedButtonColors(),
        border = if (selected) null else ButtonDefaults.outlinedButtonBorder(enabled = true),
        // told by the color only otherwise
        modifier = Modifier.semantics { this.selected = selected },
    ) {
        Text(text)
    }
}

@Composable
internal fun PokemonFilterButton(
    onClear: () -> Unit,
    dialogState: MutableState<PokemonsFilter?>,
    filter: PokemonsFilter,
) {
    val pokemons = filter.pokemons
    val isCompact = LocalIsCompact.current
    FilterBarButton(
        onClick = { dialogState.value = filter },
        contentPadding = if (!isCompact || pokemons.isEmpty()) ButtonDefaults.ContentPadding else PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Text(filter.shortTitle)

        if (pokemons.isNotEmpty()) {
            Spacer(Modifier.width(if (isCompact) 4.dp else 8.dp))

            val iconSize = if (isCompact) 32.dp else 40.dp
            // the leads first, as everywhere else ("Lead" then "Back"), on the lead chips' color of the dialog
            val (leads, others) = pokemons.partition { it.asLead }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (leads.isNotEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        FilterSpriteGrid(leads, iconSize)
                        Text(
                            "Lead",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                if (others.isNotEmpty()) {
                    FilterSpriteGrid(others, iconSize)
                }
            }
            Spacer(Modifier.width(18.dp))

            ClearIcon(onClear)
        }
    }
}

// up to 3 on a row, balanced: 4 Pokémon on 2 rows of 2, 5 on 3 + 2, 6 on 2 rows of 3
internal fun spriteGridColumns(count: Int) = if (count <= 3) count else (count + 1) / 2

@Composable
private fun FilterSpriteGrid(pokemons: List<PokemonFilter>, iconSize: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        pokemons.chunked(spriteGridColumns(pokemons.size)).forEach { row ->
            Row {
                row.forEach { p -> PokemonSprite(p.name, Modifier.size(iconSize)) }
            }
        }
    }
}

@Composable
private fun GameOutcomeButton(viewModel: FiltersViewModel) {
    GameOutcomeFilterButton(viewModel.filters.gameOutcome) { viewModel.applyFilters(viewModel.filters.copy(gameOutcome = it)) }
}

/**
 * The game outcome's filter button, also on the Showdown replays' screen, where only a win or a loss can be picked
 *
 * @param outcomes those the dialog offers
 * @param onChange called with null when the filter is cleared
 */
@Composable
internal fun GameOutcomeFilterButton(
    outcome: GameOutcome?,
    outcomes: List<GameOutcome> = GameOutcome.entries,
    onChange: (GameOutcome?) -> Unit,
) {
    val text = "Game Outcome"
    var showDialog by remember { mutableStateOf(false) }
    FilterBarButton(onClick = { showDialog = true }) {
        when (outcome) {
            null -> Text(text)
            else -> {
                Text("$text: ")
                Text(outcome.displayName, color = outcome.color, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(18.dp))
                ClearIcon(onClick = { onChange(null) })
            }
        }
    }
    if (showDialog) {
        GameOutcomeDialog(
            selected = outcome,
            outcomes = outcomes,
            onPicked = onChange,
            onDismissRequest = { showDialog = false }
        )
    }
}

/**
 * A button per outcome, in its color, picked in one click: a wheel would be too much for 3 outcomes.
 * In a row on desktop, stacked on a phone
 */
@Composable
private fun GameOutcomeDialog(
    selected: GameOutcome?,
    outcomes: List<GameOutcome>,
    onPicked: (GameOutcome) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val isCompact = LocalIsCompact.current
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Game Outcome") },
        text = {
            val buttons: @Composable (Modifier) -> Unit = { modifier ->
                outcomes.forEach { outcome ->
                    GameOutcomeChoiceButton(outcome, isSelected = outcome == selected, modifier) {
                        onPicked(outcome)
                        onDismissRequest()
                    }
                }
            }
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { buttons(Modifier.fillMaxWidth()) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { buttons(Modifier.weight(1f)) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Filled with the outcome's color when it's the one filtered, outlined with it otherwise
 */
@Composable
private fun GameOutcomeChoiceButton(
    outcome: GameOutcome,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = outcome.color
    val label: @Composable RowScope.() -> Unit = {
        Text(outcome.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    if (isSelected) {
        Button(
            onClick = onClick,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                // as on the outcome's card
                contentColor = if (isDarkThemeEnabled()) Color(0xFF222222) else Color.White
            ),
            content = label
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            border = BorderStroke(2.dp, color),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
            content = label
        )
    }
}

@Composable
private fun UsernameButton(viewModel: FiltersViewModel) {
    val text = "Username"
    var showDialog by remember { mutableStateOf(false) }
    FilterBarButton(onClick = { showDialog = true }) {
        val text = when {
            viewModel.filters.usernames.isNotEmpty() -> "$text: " + viewModel.filters.usernames.joinToString(separator = ", ", transform = { it.value })
            else -> text
        }
        Text(text)
        if (viewModel.filters.usernames.isNotEmpty()) {
            Spacer(Modifier.width(18.dp))
            ClearIcon(onClick = { viewModel.applyFilters(viewModel.filters.copy(usernames = emptySet())) })
        }
    }
    if (showDialog) {
        ShowdownNameDialog(
            onDismissRequest = { showDialog = false },
            initialValue = viewModel.filters.usernames.firstOrNull()?.value ?: "",
            onAdd = { viewModel.applyFilters(viewModel.filters.copy(usernames = setOf(UserName(it)))) }
        )
    }
}

@Composable
private fun AddMyPokemonNameDialog(
    myPokemons: List<PokemonName>,
    containsValidator: (PokemonName) -> Boolean,
    onAdd: (PokemonName) -> Unit,
    onDismissRequest: () -> Unit,
    pickOtherState: MutableState<Boolean>
) {
    val wheelState = rememberWheelPickerState(myPokemons.size, initialIndex = myPokemons.size / 2)
    val snackBar = LocalSnackBar.current
    val confirm = {
        val pokemonName = myPokemons.getOrNull(wheelState.index)
        if (pokemonName == null) {
            snackBar.show("No Pokemon was selected", SnackBar.Severity.ERROR)
        } else if (containsValidator.invoke(pokemonName)) {
            snackBar.show("${pokemonName.pretty} was already selected", SnackBar.Severity.ERROR)
        } else {
            onAdd.invoke(pokemonName)
        }
        onDismissRequest.invoke()
    }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Add Pokemon Filter") },
        text = {
            PokemonWheelPicker(
                pokemons = myPokemons,
                state = wheelState,
                modifier = Modifier.wheelPickerKeys(wheelState, confirm)
            )
        },
        confirmButton = {
            TextButton(onClick = confirm) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }

            TextButton(onClick = { pickOtherState.value = true }) {
                Text("Pick Another")
            }
        }
    )

}

/**
 * Dialog showing [myPokemons] in a grid, on desktop: a click on one adds it. The ones already in the filter
 * ([isSelected]) are greyed out and can't be clicked.
 */
@Composable
private fun MyPokemonGridDialog(
    myPokemons: List<PokemonName>,
    isSelected: (PokemonName) -> Boolean,
    onAdd: (PokemonName) -> Unit,
    onDismissRequest: () -> Unit,
    onPickAnother: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Add Pokemon Filter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                myPokemons.chunked(MY_POKEMON_GRID_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { pokemonName ->
                            MyPokemonGridCell(
                                pokemonName = pokemonName,
                                enabled = !isSelected(pokemonName),
                                onClick = {
                                    onAdd(pokemonName)
                                    onDismissRequest()
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onPickAnother) {
                Text("Pick Another")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun MyPokemonGridCell(pokemonName: PokemonName, enabled: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(MY_POKEMON_GRID_CELL_WIDTH)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(8.dp),
    ) {
        PokemonSprite(pokemonName, Modifier.size(MY_POKEMON_GRID_SPRITE_SIZE))
        Text(
            pokemonName.pretty,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

private const val MY_POKEMON_GRID_COLUMNS = 3
private val MY_POKEMON_GRID_CELL_WIDTH = 160.dp
private val MY_POKEMON_GRID_SPRITE_SIZE = 112.dp

@Composable
internal fun ShowdownNameDialog(
    onDismissRequest: () -> Unit,
    initialValue: String,
    onAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Showdown Name") },
        text = {
            Column {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Name") },
                    placeholder = { Text("Enter a Showdown username") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    trailingIcon = if (newName.isNotEmpty()) {
                        { ClearTextButton(onClick = { newName = "" }) }
                    } else null,
                    keyboardOptions = doneKeyboardOptions,
                    keyboardActions = doneKeyboardActions(isSdNameValid(newName)) {
                        onAdd(newName.trim())
                        onDismissRequest()
                    },
                    isError = !isSdNameValid(newName) && !newName.isEmpty(),
                    supportingText = {
                        when {
                            newName.contains('/') -> Text("Name cannot contain slash characters")
                            newName.length > 30 -> Text("Name must be 30 characters or less")
                            newName.isNotEmpty() && newName.isBlank() -> Text("Name cannot be empty")
                            else -> null
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(newName.trim()); onDismissRequest.invoke() },
                enabled = isSdNameValid(newName)
            ) {
                Text(
                    "Apply",
                    color = if (isSdNameValid(newName)) Color.Unspecified else Color.LightGray
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun ClearIcon(onClick: (() -> Unit)? = null) {
    Icon(
        modifier = Modifier.size(if (LocalIsCompact.current) 25.dp else 25.dp)
            .rotate(45f)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        painter = painterResource(Res.drawable.add),
        contentDescription = "Clear",
        tint = MaterialTheme.colorScheme.defaultIconColor
    )
}

