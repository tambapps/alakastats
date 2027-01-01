package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.restart_alt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.ui.composables.ExpansionTile
import com.tambapps.pokemon.alakastats.ui.composables.MyCard
import com.tambapps.pokemon.alakastats.ui.composables.PokemonWheelPickerDialog
import com.tambapps.pokemon.alakastats.ui.composables.SelectPokemonDialog
import com.tambapps.pokemon.alakastats.ui.composables.StatBoostStageChip
import com.tambapps.pokemon.alakastats.ui.composables.SuggestionTextField
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.alakastats.ui.composables.WheelPickerDialog
import com.tambapps.pokemon.alakastats.ui.composables.elevatedCardGradientColors
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.abbreviation
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.shortLabel
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.champions.engine.Battlefield
import com.tambapps.pokemon.champions.engine.Status
import com.tambapps.pokemon.champions.engine.returnsDefenderMove
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource

private val hpColor = Color(0xFF4CAF50)

// also the size of the sprites of the compact results (mobile and desktop)
internal val SMALL_SPRITE_SIZE = 54.dp
private val TEAM_BUTTONS_SPACING = 6.dp

@Composable
internal fun DamageCalcPokemonPanel(
    state: DamageCalcPokemonState,
    side: DamageCalcSide,
    team: Teamlytics?,
    // the other pokemon of the calc, whose moves Counter-like moves return
    opponent: DamageCalcPokemonState,
    // the field of the calc, for the final speed
    field: Battlefield,
    // what clicking one of the badges of this side's conditions does, e.g. going to the field's page
    onSideConditionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPokemonDialog by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var showSetDialog by remember { mutableStateOf(false) }
    var showNatureDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showToxicCounterDialog by remember { mutableStateOf(false) }
    var showAbilityDialog by remember { mutableStateOf(false) }
    var showItemDialog by remember { mutableStateOf(false) }
    var editedMoveIndex by remember { mutableStateOf<Int?>(null) }
    var showRivalryDialog by remember { mutableStateOf(false) }
    var showFaintedAlliesDialog by remember { mutableStateOf(false) }
    var counteredMoveDialogIndex by remember { mutableStateOf<Int?>(null) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // a pokemon holding its mega stone has a mega switch instead of a form selection, Dondozo its Commander
            // button: right of the attacker, left of the defender
            val showsMegaSwitch = state.hasMegaSwitchOrCommander
            if (showsMegaSwitch && side == DamageCalcSide.DEFENDER) {
                MegaSwitchOrCommander(state)
            }
            Box(Modifier.weight(1f)) {
                PokemonButton(state, side, onClick = { showPokemonDialog = true })
            }
            if (showsMegaSwitch && side == DamageCalcSide.ATTACKER) {
                MegaSwitchOrCommander(state)
            }
        }
        // the conditions on for this pokemon's side of the field, on its side like its sprite. A tap goes to the field's
        // page to change them, a badge being too small to remove one without mistakes
        SideConditionBadges(
            conditions = if (side == DamageCalcSide.ATTACKER) field.attackerSide else field.defenderSide,
            onClick = { onSideConditionClick() },
            alignment = if (side == DamageCalcSide.ATTACKER) Alignment.Start else Alignment.End,
            modifier = Modifier.fillMaxWidth(),
        )
        // the team's pokemon, to fill one in a single tap, sharing the width equally. In a battle, the player's Pokémon
        // of the battle then the opponent's, put on this side as they are in it
        val battle = LocalDamageCalcBattle.current
        if (battle != null) {
            BattlePokemonRow(battle, isMine = true, state, side, SMALL_SPRITE_SIZE, TEAM_BUTTONS_SPACING)
            BattlePokemonRow(battle, isMine = false, state, side, SMALL_SPRITE_SIZE, TEAM_BUTTONS_SPACING)
        } else if (team != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(TEAM_BUTTONS_SPACING)) {
                team.pokePaste.pokemons.forEach { pokemon ->
                    TeamPokemonButton(
                        pokemon, state, side,
                        spriteSize = SMALL_SPRITE_SIZE,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // the set in a grid of 2 columns, like the desktop layout. A tile alone on its row takes the whole width
        FieldPairRow(
            first = if (state.availableForms.size > 1 && state.megaFormOfItem == null) {
                { modifier -> PropertyTile("Form", state.form.pretty, onClick = { showFormDialog = true }, modifier) }
            } else null,
            // only for the species having preset sets
            second = if (state.presetSets.isNotEmpty()) {
                { modifier -> PropertyTile("Set", state.setChoice.text, onClick = { showSetDialog = true }, modifier) }
            } else null,
        )
        FieldPairRow(
            first = { modifier ->
                PropertyTile(
                    label = "Ability",
                    value = state.ability,
                    onClick = { showAbilityDialog = true },
                    modifier = modifier,
                    // only for the abilities the source calculator has an "ability on" toggle for
                    labelTrailingContent = if (state.hasAbilityToggle) {
                        {
                            ActiveToggle(
                                isActive = state.isAbilityActive,
                                onClick = { state.isAbilityActive = !state.isAbilityActive },
                            )
                        }
                    } else null,
                )
            },
            second = { modifier ->
                PropertyTile(
                    label = "Item",
                    value = state.item.ifBlank { "None" },
                    onClick = { showItemDialog = true },
                    modifier = modifier,
                    leadingIcon = state.item.ifBlank { null }
                        ?.let { { DamageCalcItemIcon(it, Modifier.size(ITEM_ICON_SIZE)) } },
                )
            },
        )
        FieldPairRow(
            first = { modifier ->
                PropertyTile("Nature", natureText(state.nature), onClick = { showNatureDialog = true }, modifier)
            },
            second = { modifier ->
                PropertyTile("Status", state.status.displayName, onClick = { showStatusDialog = true }, modifier)
            },
        )
        // the settings shown for some abilities and statuses only
        FieldPairRow(
            // the ability settings the source calculator shows for these abilities only
            first = when (state.resolvedAbility) {
                Ability.RIVALRY -> { modifier ->
                    PropertyTile("Rivalry", state.rivalry.displayName, onClick = { showRivalryDialog = true }, modifier)
                }
                Ability.SUPREME_OVERLORD -> { modifier ->
                    PropertyTile(
                        "Fainted Allies",
                        faintedAlliesText(state.faintedAllyCount),
                        onClick = { showFaintedAlliesDialog = true },
                        modifier,
                    )
                }
                else -> null
            },
            second = if (state.status == Status.BADLY_POISONED) {
                { modifier ->
                    PropertyTile(
                        "Toxic Damage",
                        toxicCounterText(state.toxicCounter),
                        onClick = { showToxicCounterDialog = true },
                        modifier,
                    )
                }
            } else null,
        )
        StatPointsTile(state, side, finalSpeed = state.finalSpeed(field, side))
        // needed on both sides, as some moves depend on the attacker's current HP
        CurrentHpSlider(state)
        ResetBattleStateButton(state, Modifier.fillMaxWidth())
        // on both sides for symmetry: the defender's moves are the ones calculated after a swap
        state.moves.forEachIndexed { index, move ->
            val selectableHitCounts = state.selectableHitCounts(index)
            val championsMove = state.championsMove(index)
            PropertyRow(
                label = "Move ${index + 1}",
                value = move.ifBlank { "-" },
                onClick = { editedMoveIndex = index },
                trailingContent = if (move.isNotBlank()) {
                    {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            CritChip(
                                isCritical = state.isCritical(index),
                                alwaysCrits = state.alwaysCrits(index),
                                onCriticalChange = { state.setCritical(index, it) },
                            )
                            if (championsMove?.canBePowerDoubled == true) {
                                FilterChip(
                                    selected = state.isPowerDoubled(index),
                                    onClick = { state.setPowerDoubled(index, !state.isPowerDoubled(index)) },
                                    label = { Text("2x BP", maxLines = 1, softWrap = false) },
                                )
                            }
                            if (championsMove?.hasStackingPower == true) {
                                StackCountChip(
                                    moveName = championsMove.name.value,
                                    count = state.stackCount(index),
                                    onCountSelected = { state.setStackCount(index, it) },
                                )
                            }
                            selectableHitCounts?.let {
                                HitCountChip(
                                    hits = state.hitCount(index),
                                    selectableHitCounts = it,
                                    onHitCountSelected = { hits -> state.selectHitCount(index, hits) },
                                )
                            }
                        }
                    }
                } else null,
            )
            // Counter-like moves return one of the opponent's moves, picked like in the source calculator
            if (championsMove?.returnsDefenderMove == true) {
                PropertyRow(
                    label = "Returns",
                    value = opponent.moves.getOrNull(state.counteredMoveIndex(index))?.ifBlank { null } ?: "-",
                    onClick = { counteredMoveDialogIndex = index },
                )
            }
        }
    }

    if (showRivalryDialog) {
        WheelPickerDialog(
            title = "Rivalry",
            items = RivalryRelation.entries,
            initialIndex = state.rivalry.ordinal,
            itemToText = { it.displayName },
            onPicked = { state.rivalry = it },
            onDismissRequest = { showRivalryDialog = false },
        )
    }
    if (showFaintedAlliesDialog) {
        val counts = FAINTED_ALLY_COUNTS.toList()
        WheelPickerDialog(
            title = "Fainted Allies",
            items = counts,
            initialIndex = counts.indexOf(state.faintedAllyCount).coerceAtLeast(0),
            itemToText = ::faintedAlliesText,
            onPicked = { state.faintedAllyCount = it },
            onDismissRequest = { showFaintedAlliesDialog = false },
        )
    }
    counteredMoveDialogIndex?.let { index ->
        val opponentMoveIndexes = opponent.moves.indices.toList()
        WheelPickerDialog(
            title = "Returned Move",
            items = opponentMoveIndexes,
            initialIndex = state.counteredMoveIndex(index).coerceIn(0, (opponentMoveIndexes.size - 1).coerceAtLeast(0)),
            itemToText = { opponent.moves[it].ifBlank { "-" } },
            onPicked = { state.setCounteredMoveIndex(index, it) },
            onDismissRequest = { counteredMoveDialogIndex = null },
        )
    }

    val battle = LocalDamageCalcBattle.current
    if (showPokemonDialog && battle != null) {
        // the opponent's Pokémon alone, the player's being in the row of buttons
        SelectPokemonDialog(
            onSelect = { name -> battle.opponentNamed(name.value)?.let { battle.pick(side, it) } },
            onDismissRequest = { showPokemonDialog = false },
            title = "Select ${side.displayName}",
            confirmButtonText = "Select",
            allPokemons = battle.opponentNames.map(::PokemonName),
        )
    } else if (showPokemonDialog) {
        SelectPokemonDialog(
            onSelect = { state.pickSpecies(it) },
            onDismissRequest = { showPokemonDialog = false },
            title = "Select ${side.displayName}",
            confirmButtonText = "Select",
            // forms are selected separately
            allPokemons = rememberPickablePokemonNames(team),
            onPokepasteSelect = { state.fillFrom(it) },
        )
    }
    if (showFormDialog) {
        val forms = state.availableForms
        PokemonWheelPickerDialog(
            title = "Select Form",
            pokemons = forms,
            initialIndex = forms.indexOf(state.form).coerceAtLeast(0),
            onPicked = { state.selectForm(forms[it]) },
            onDismissRequest = { showFormDialog = false },
        )
    }
    if (showSetDialog) {
        val choices = state.setChoices
        WheelPickerDialog(
            title = "Select Set",
            items = choices,
            // on the current set, the first one for a custom set
            initialIndex = choices.indexOf(state.setChoice).coerceAtLeast(0),
            itemToText = { it.text },
            onPicked = { state.chooseSet(it) },
            onDismissRequest = { showSetDialog = false },
        )
    }
    if (showNatureDialog) {
        NatureGridDialog(
            nature = state.nature,
            onSelect = { state.nature = it },
            onDismissRequest = { showNatureDialog = false },
        )
    }
    if (showStatusDialog) {
        WheelPickerDialog(
            title = "Select Status",
            items = Status.entries,
            initialIndex = state.status.ordinal,
            itemToText = { it.displayName },
            onPicked = { state.status = it },
            onDismissRequest = { showStatusDialog = false },
        )
    }
    if (showToxicCounterDialog) {
        val counters = TOXIC_COUNTERS.toList()
        WheelPickerDialog(
            title = "Select Toxic Damage",
            items = counters,
            initialIndex = counters.indexOf(state.toxicCounter).coerceAtLeast(0),
            itemToText = ::toxicCounterText,
            onPicked = { state.toxicCounter = it },
            onDismissRequest = { showToxicCounterDialog = false },
        )
    }
    if (showAbilityDialog) {
        EditWithSuggestionsDialog(
            title = "Edit Ability",
            label = "Ability",
            initialValue = state.ability,
            catalog = rememberAbilityCatalog(),
            onSave = { state.ability = it },
            onDismissRequest = { showAbilityDialog = false },
        )
    }
    if (showItemDialog) {
        EditWithSuggestionsDialog(
            title = "Edit Item",
            label = "Item",
            initialValue = state.item,
            catalog = ITEM_CATALOG,
            onSave = { state.item = it },
            onDismissRequest = { showItemDialog = false },
            // a blank item is no item
            noValue = "No item" to { state.item = "" },
        )
    }
    editedMoveIndex?.let { index ->
        EditWithSuggestionsDialog(
            title = "Edit Move",
            label = "Move",
            initialValue = state.moves[index],
            catalog = rememberMoveCatalog(state),
            onSave = { state.setMove(index, it) },
            onDismissRequest = { editedMoveIndex = null },
        )
    }
}

/**
 * Dialog to edit a value with a text field suggesting the values of [catalog]. Only a value of [catalog] can be saved,
 * with the catalog's spelling (e.g. "moonblast" is saved as "Moonblast"), see [SuggestionCatalog.match]
 *
 * @param noValue the text and action of a button saving no value (e.g. no item), none if null
 */
@Composable
private fun EditWithSuggestionsDialog(
    title: String,
    label: String,
    initialValue: String,
    catalog: SuggestionCatalog,
    onSave: (String) -> Unit,
    onDismissRequest: () -> Unit,
    noValue: Pair<String, () -> Unit>? = null,
) {
    var text by remember { mutableStateOf(initialValue) }
    var error: String? by remember { mutableStateOf(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            SuggestionTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                suggestions = catalog.values,
                suggestionText = { it },
                label = label,
                textFieldModifier = Modifier.focusRequester(focusRequester),
                isError = error != null,
                supportingText = error?.let { ({ Text(it) }) },
                suggestionLeadingContent = catalog.suggestionLeadingContent,
                suggestionTrailingContent = catalog.suggestionTrailingContent,
                // a picked suggestion is saved right away, it can only be valid
                onSuggestionPicked = { suggestion ->
                    onSave.invoke(suggestion)
                    onDismissRequest.invoke()
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = catalog.match(text)
                    if (value == null) {
                        error = if (text.isBlank()) "$label cannot be empty" else "Unknown ${label.lowercase()}"
                        return@TextButton
                    }
                    onSave.invoke(value)
                    onDismissRequest.invoke()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                noValue?.let { (text, onNoValue) ->
                    TextButton(
                        onClick = {
                            onNoValue.invoke()
                            onDismissRequest.invoke()
                        }
                    ) {
                        Text(text)
                    }
                }
                TextButton(onClick = onDismissRequest) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun PokemonButton(state: DamageCalcPokemonState, side: DamageCalcSide, onClick: () -> Unit) {
    MyCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        gradientBackgroundColors = elevatedCardGradientColors
    ) {
        // the defender's mirrors the attacker's, the sprite on the right
        val isAttacker = side == DamageCalcSide.ATTACKER
        Row(
            Modifier.fillMaxWidth().typeTint(state, side).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isAttacker) Arrangement.Start else Arrangement.End,
        ) {
            val sprite = @Composable {
                // the attacker faces right, towards its target
                DamageCalcPokemonSprite(
                    state,
                    facingDirection = if (isAttacker) FacingDirection.RIGHT else FacingDirection.LEFT,
                    modifier = Modifier.size(64.dp),
                )
            }
            if (isAttacker) {
                sprite()
                Spacer(Modifier.width(8.dp))
            }
            PokemonFormTitle(state, if (isAttacker) Alignment.Start else Alignment.End)
            if (!isAttacker) {
                Spacer(Modifier.width(8.dp))
                sprite()
            }
        }
    }
}

/**
 * A tile of the set's grid: its label above its value, the whole tile opening the value's picker
 */
@Composable
private fun PropertyTile(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    labelTrailingContent: (@Composable () -> Unit)? = null,
) = PropertyTile(label, AnnotatedString(value), onClick, modifier, leadingIcon, labelTrailingContent)

@Composable
private fun PropertyTile(
    label: String,
    value: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // optional icon displayed before the value (e.g. the item's)
    leadingIcon: (@Composable () -> Unit)? = null,
    // optional content at the end of the label's line (e.g. the ability's toggle)
    labelTrailingContent: (@Composable () -> Unit)? = null,
) {
    OutlinedCard(onClick = onClick, shape = TILE_SHAPE, modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.height(TILE_LABEL_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                labelTrailingContent?.invoke()
            }
            Row(Modifier.height(TILE_VALUE_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    value,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A small pill toggling whether the ability is active, fitting on the line of a tile's label. Styled like the calc's
 * toggle chips (see [calcChipColors]): in the theme's dark gold with a gold border when active
 */
@Composable
private fun ActiveToggle(isActive: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        "Active",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (isActive) colors.onPrimaryContainer else colors.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (isActive) Modifier.background(colors.primaryContainer).border(1.dp, colors.primary, CircleShape)
                else Modifier.border(1.dp, colors.outline, CircleShape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

private val TILE_SHAPE = RoundedCornerShape(12.dp)
private val TILE_LABEL_HEIGHT = 20.dp
private val TILE_VALUE_HEIGHT = 28.dp

@Composable
private fun PropertyRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    // optional content displayed after the button, e.g. a move's hit count
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp)
        )
        OutlinedButton(onClick = onClick, modifier = Modifier.weight(1f)) {
            // centered also when too long for one line (e.g. a move next to its chips)
            Text(value, textAlign = TextAlign.Center)
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            trailingContent()
        }
    }
}

/**
 * Chip displaying the number of hits considered for a multi-hit move, opening a wheel picker to select another one
 */
@Composable
internal fun HitCountChip(
    hits: Int,
    selectableHitCounts: IntRange,
    onHitCountSelected: (Int) -> Unit,
    // a menu instead of a wheel picker, on desktop
    useMenu: Boolean = false,
) {
    PickerChip(
        title = "Number of Hits",
        items = selectableHitCounts.toList(),
        selected = hits,
        itemToText = { if (it == 1) "1 hit" else "$it hits" },
        onPicked = onHitCountSelected,
        useMenu = useMenu,
    ) { onClick ->
        FilterChip(
            selected = true,
            onClick = onClick,
            label = { Text("×$hits", maxLines = 1, softWrap = false) },
            modifier = Modifier.width(HIT_COUNT_CHIP_WIDTH),
        )
    }
}

/**
 * A chip ([chip], given what to do when clicked) to pick one of [items], in a menu under it or in a wheel picker dialog
 */
@Composable
private fun <T> PickerChip(
    title: String,
    items: List<T>,
    selected: T,
    itemToText: (T) -> String,
    onPicked: (T) -> Unit,
    useMenu: Boolean,
    chip: @Composable (onClick: () -> Unit) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    // the box anchors the menu under the chip
    Box {
        chip { show = true }
        if (useMenu) {
            DropdownMenu(expanded = show, onDismissRequest = { show = false }) {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(itemToText(item), fontWeight = if (item == selected) FontWeight.Bold else null) },
                        onClick = {
                            onPicked(item)
                            show = false
                        },
                    )
                }
            }
        }
    }
    if (show && !useMenu) {
        WheelPickerDialog(
            title = title,
            items = items,
            initialIndex = items.indexOf(selected).coerceAtLeast(0),
            itemToText = itemToText,
            onPicked = onPicked,
            onDismissRequest = { show = false },
        )
    }
}

private val HIT_COUNT_CHIP_WIDTH = 60.dp

// like the source calculator, e.g. "2 down"
internal fun faintedAlliesText(count: Int) = "$count down"

/**
 * Chip displaying how many times Last Respects/Rage Fist's effect already stacked (e.g. "3 KOs", "2 hits"),
 * opening a wheel picker to select another count
 */
@Composable
internal fun StackCountChip(
    moveName: String,
    count: Int,
    onCountSelected: (Int) -> Unit,
    // a menu instead of a wheel picker, on desktop
    useMenu: Boolean = false,
) {
    PickerChip(
        title = stackCountTitle(moveName),
        items = STACK_COUNTS.toList(),
        selected = count,
        itemToText = { stackCountText(moveName, it) },
        onPicked = onCountSelected,
        useMenu = useMenu,
    ) { onClick ->
        FilterChip(
            selected = count > 0,
            onClick = onClick,
            label = { Text(stackCountText(moveName, count), maxLines = 1, softWrap = false) },
        )
    }
}

// what stacks the effect: Rage Fist's power grows with the hits its user took, Last Respects' with its fainted allies
private fun stackCountText(moveName: String, count: Int) = when (moveName) {
    "Rage Fist" -> if (count == 1) "1 hit" else "$count hits"
    "Last Respects" -> if (count == 1) "1 KO" else "$count KOs"
    else -> "${count}x effect"
}

private fun stackCountTitle(moveName: String) = when (moveName) {
    "Rage Fist" -> "Times Hit"
    "Last Respects" -> "Fainted Allies"
    else -> "Effect Stacks"
}

/**
 * Chip toggling whether a move is calculated as a critical hit. Moves that always crit have it
 * selected and disabled.
 */
@Composable
internal fun CritChip(isCritical: Boolean, alwaysCrits: Boolean, onCriticalChange: (Boolean) -> Unit) {
    FilterChip(
        selected = isCritical,
        enabled = !alwaysCrits,
        onClick = { onCriticalChange(!isCritical) },
        label = { Text("Crit", maxLines = 1, softWrap = false) },
        // the chip's colors, following its selected and disabled states
        leadingIcon = { CritIcon(Modifier.size(FilterChipDefaults.IconSize), tint = LocalContentColor.current) },
    )
}

@Composable
private fun StatPointsTile(state: DamageCalcPokemonState, side: DamageCalcSide, finalSpeed: Int?) {
    val hiddenStats = STATS.filter { it !in side.keyStats }
    ExpansionTile(
        // still expanded when coming back to its page
        saveExpandedState = true,
        title = { isExpanded ->
            Column(Modifier.weight(1f)) {
                Text("Stat Points", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                // so that boosts on hidden stats are not forgotten
                val hiddenBoosts = hiddenStats.filter { state.getBoost(it) != 0 }
                if (!isExpanded && hiddenBoosts.isNotEmpty()) {
                    Text(
                        hiddenBoosts.joinToString { "${boostText(state.getBoost(it))} ${it.abbreviation}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (state.exceedsMaxTotalStatPoints) {
                Text(
                    "${-state.remainingStatPoints} over",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text("${state.remainingStatPoints} left", style = MaterialTheme.typography.bodyMedium)
            }
        },
        subtitle = {
            Column {
                side.keyStats.forEach { StatPointsSlider(state, it, finalSpeed) }
            }
        },
    ) {
        Column {
            hiddenStats.forEach { StatPointsSlider(state, it, finalSpeed) }
        }
    }
}

private fun boostText(boost: Int) = if (boost > 0) "+$boost" else boost.toString()

/**
 * @param finalSpeed the speed the calc uses (see [DamageCalcPokemonState.finalSpeed]), shown instead of the speed stat
 */
@Composable
internal fun StatPointsSlider(
    state: DamageCalcPokemonState,
    stat: Stat,
    finalSpeed: Int?,
    // on desktop, the stat points can also be typed and the boost is picked in a menu (not a wheel picker)
    isDesktop: Boolean = false,
) {
    val statPoints = state.getStatPoints(stat)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stat.abbreviation, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(48.dp))
        Slider(
            value = statPoints.toFloat(),
            onValueChange = { state.setStatPoints(stat, it.roundToInt()) },
            valueRange = 0f..MAX_STAT_POINTS_PER_STAT.toFloat(),
            modifier = Modifier.weight(1f)
        )
        if (isDesktop) {
            StatPointsField(statPoints, onStatPointsChange = { state.setStatPoints(stat, it) })
        } else {
            Text(
                statPoints.toString(),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.End,
                modifier = Modifier.width(32.dp)
            )
        }
        // the final stat, "-" if the species isn't known to Champions. For the speed, the one the calc uses, colored when
        // something changes it (boosts, Choice Scarf, Tailwind...)
        val statValue = state.stats?.get(stat)
        val shownValue = if (stat == Stat.SPEED) finalSpeed ?: statValue else statValue
        Text(
            shownValue?.toString() ?: "-",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            color = if (shownValue != statValue) MaterialTheme.colorScheme.primary else Color.Unspecified,
            modifier = Modifier.width(FINAL_STAT_WIDTH)
        )
        Spacer(Modifier.width(8.dp))
        val boostModifier = Modifier.width(BOOST_CHIP_WIDTH)
        if (stat == Stat.HP) {
            // HP cannot be boosted, but keep the space to align the sliders
            Spacer(boostModifier)
        } else {
            StatBoostStageChip(
                stage = state.getBoost(stat),
                onValueChange = { state.setBoost(stat, it) },
                dialogTitle = "${stat.shortLabel} Stage",
                compact = true,
                modifier = boostModifier,
                useMenu = isDesktop,
            )
        }
    }
}

/**
 * Text field to type stat points, with the size of the text it replaces: no label, an underline showing it's editable.
 * Only a value from 0 to the max stat points is applied, the field being in error until then (and back to the current
 * value once left)
 */
@Composable
private fun StatPointsField(statPoints: Int, onStatPointsChange: (Int) -> Unit) {
    var text by remember(statPoints) { mutableStateOf(statPoints.toString()) }
    val isValid = text.toIntOrNull()?.let { it in 0..MAX_STAT_POINTS_PER_STAT } == true
    val color = if (isValid) LocalContentColor.current else MaterialTheme.colorScheme.error
    val underlineColor = if (isValid) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error
    BasicTextField(
        value = text,
        onValueChange = { newText ->
            text = newText.filter { it.isDigit() }.take(2)
            text.toIntOrNull()?.takeIf { it in 0..MAX_STAT_POINTS_PER_STAT }?.let(onStatPointsChange)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = color, textAlign = TextAlign.End),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.width(32.dp)
            .onFocusChanged { if (!it.isFocused) text = statPoints.toString() }
            .drawBehind {
                val y = size.height
                drawLine(underlineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            },
    )
}

private val BOOST_CHIP_WIDTH = 60.dp
private val FINAL_STAT_WIDTH = 44.dp

/**
 * Button resetting the battle settings of [state] (boosts, status, HP...), enabled only when one was changed
 */
@Composable
internal fun ResetBattleStateButton(state: DamageCalcPokemonState, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = { state.resetBattleState() },
        enabled = state.hasBattleState,
        modifier = modifier,
    ) {
        Icon(painterResource(Res.drawable.restart_alt), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Reset Battle State", maxLines = 1, softWrap = false)
    }
}

// like the source calculator, e.g. "3/16"
internal fun toxicCounterText(counter: Int) = "$counter/16"

@Composable
internal fun CurrentHpSlider(state: DamageCalcPokemonState) {
    val maxHp = state.maxHp
    val currentHp = state.currentHp
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row {
            Text("Current HP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            // both the HP points and the percentage, like the source calculator's two fields
            Text(
                if (maxHp != null && currentHp != null) "$currentHp/$maxHp (${state.currentHpPercent}%)"
                else "${state.currentHpPercent}%",
                style = MaterialTheme.typography.bodyLarge
            )
        }
        if (maxHp == null || currentHp == null) {
            // a pokemon unknown to Champions has no max HP to set exact HP points for
            Slider(
                value = state.currentHpPercent.toFloat(),
                onValueChange = { state.setCurrentHpPercent(it.roundToInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(activeTrackColor = hpColor),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // to reach an exact HP point, hard to hit on the slider
                IconButton(onClick = { state.setCurrentHp(currentHp - 1) }, enabled = currentHp > 0) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                Slider(
                    value = currentHp.toFloat(),
                    onValueChange = { state.setCurrentHp(it.roundToInt()) },
                    valueRange = 0f..maxHp.toFloat(),
                    colors = SliderDefaults.colors(activeTrackColor = hpColor),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { state.setCurrentHp(currentHp + 1) }, enabled = currentHp < maxHp) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
