package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.content_paste
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.ui.composables.DropdownField
import com.tambapps.pokemon.alakastats.ui.composables.MyCard
import com.tambapps.pokemon.alakastats.ui.composables.SelectPokemonDialog
import com.tambapps.pokemon.alakastats.ui.composables.SuggestionTextField
import com.tambapps.pokemon.alakastats.ui.composables.cardGradientColors
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.MoveTypeImage
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.champions.data.ChampionsDex
import com.tambapps.pokemon.champions.engine.Battlefield
import com.tambapps.pokemon.champions.engine.SideConditions
import com.tambapps.pokemon.champions.engine.Status
import com.tambapps.pokemon.champions.engine.returnsDefenderMove
import org.jetbrains.compose.resources.painterResource


private val TYPE_TINT_LENGTH = 320.dp

/**
 * A pokemon of the desktop layout's damage calc, with text fields suggesting values instead of dialogs
 *
 * @param opponent the other pokemon of the calc, whose moves Counter-like moves return
 * @param field the field of the calc, for the final speed
 */
@Composable
internal fun DamageCalcPokemonColumn(
    state: DamageCalcPokemonState,
    side: DamageCalcSide,
    team: Teamlytics?,
    opponent: DamageCalcPokemonState,
    field: Battlefield,
    // changes the conditions of this pokemon's side of the field
    onSideConditionsChange: (SideConditions) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    // no field effects here, only on the field's card: drawn behind this much text, they would get in the way of reading
    MyCard(modifier = modifier, gradientBackgroundColors = cardGradientColors) {
        Column(
            Modifier.typeTint(state, side, diagonalLength = TYPE_TINT_LENGTH).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // the defender's mirrors the attacker's, the sprite on the right
            val isAttacker = side == DamageCalcSide.ATTACKER
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isAttacker) Arrangement.Start else Arrangement.End,
            ) {
                val sprite = @Composable {
                    // the attacker faces right, towards its target
                    DamageCalcPokemonSprite(
                        state,
                        facingDirection = if (isAttacker) FacingDirection.RIGHT else FacingDirection.LEFT,
                        modifier = Modifier.size(80.dp),
                    )
                }
                // in the top corner (right for the attacker, left for the defender), taking the width the title leaves
                val corner = @Composable {
                    HeaderCorner(
                        state,
                        horizontalAlignment = if (isAttacker) Alignment.End else Alignment.Start,
                        modifier = Modifier.align(Alignment.Top).weight(1f),
                    )
                }
                if (isAttacker) {
                    sprite()
                    Spacer(Modifier.width(8.dp))
                } else {
                    corner()
                }
                PokemonHeaderTitle(state, side)
                if (!isAttacker) {
                    Spacer(Modifier.width(8.dp))
                    sprite()
                } else {
                    corner()
                }
            }
            // the conditions on for this pokemon's side of the field, seen with it at all times. A click removes one
            val sideConditions = if (isAttacker) field.attackerSide else field.defenderSide
            SideConditionBadges(
                conditions = sideConditions,
                onClick = { onSideConditionsChange(it.remove(sideConditions)) },
                alignment = if (isAttacker) Alignment.Start else Alignment.End,
                modifier = Modifier.fillMaxWidth(),
            )
            // in a battle, the player's Pokémon on the left and the opponent's on the right, put on this side as they are
            // in it. A team each is enough: the moves of both sides are calculated, there's no need to swap them
            val battle = LocalDamageCalcBattle.current
            if (battle != null) {
                BattlePokemonRow(
                    battle, isMine = isAttacker, state, side, TEAM_SPRITE_SIZE, TEAM_BUTTONS_SPACING,
                    maxButtonSize = TEAM_SPRITE_SIZE + 8.dp,
                )
            }
            // the team next to the set's fields, to switch between its pokemon in one click. On the side of the field
            // (right of the attacker, left of the defender), mirrored like the header. The stats and the HP are next to
            // it too, the team being taller than the set's fields alone
            val teamButtons = @Composable {
                if (battle == null && team != null) TeamPokemonButtons(team, state, side)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isAttacker) teamButtons()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetFields(state, side, team, onPasteClick = { showPasteDialog = true })
                    // separating the stats from the set's fields
                    Spacer(Modifier.height(8.dp))
                    StatPointsHeader(state)
                    val finalSpeed = state.finalSpeed(field, side)
                    STATS.forEach { StatPointsSlider(state, it, finalSpeed, isDesktop = true) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            CurrentHpSlider(state)
                        }
                        CurrentHpField(state)
                    }
                    ResetBattleStateButton(state, Modifier.align(Alignment.End))
                }
                if (isAttacker) teamButtons()
            }
            Text("Moves", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val moveCatalog = rememberMoveCatalog(state)
            state.moves.forEachIndexed { index, move ->
                MoveRow(state, index, move, moveCatalog)
                // Counter-like moves return one of the opponent's moves, picked like in the source calculator
                if (state.championsMove(index)?.returnsDefenderMove == true) {
                    DropdownField(
                        label = "Returns",
                        selected = state.counteredMoveIndex(index),
                        options = opponent.moves.indices.toList(),
                        optionText = { opponent.moves.getOrNull(it)?.ifBlank { null } ?: "-" },
                        onSelect = { state.setCounteredMoveIndex(index, it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    if (showPasteDialog) {
        // the same as the mobile layout's: a pokemon name or a pokepaste
        SelectPokemonDialog(
            onSelect = { state.pickSpecies(it) },
            onDismissRequest = { showPasteDialog = false },
            title = "Paste ${side.desktopName}",
            confirmButtonText = "Fill",
            allPokemons = rememberPickablePokemonNames(team),
            onPokepasteSelect = { state.fillFrom(it) },
            // the pokemon name is typed in the column's text field
            label = "Pokepaste",
        )
    }
}

/**
 * The fields of the pokemon's set: species (or a pokepaste), form, ability, item, nature, status
 */
@Composable
private fun SetFields(
    state: DamageCalcPokemonState,
    side: DamageCalcSide,
    // the team whose regulation's Pokémon are suggested, all of them without
    team: Teamlytics?,
    onPasteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val battle = LocalDamageCalcBattle.current
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (battle != null) {
                // both teams, e.g. for a move on the player's own ally; no pokepaste in a battle
                CatalogTextField(
                    label = "Pokémon",
                    value = battle.nameOf(state),
                    catalog = rememberBattleCatalog(battle),
                    onValueSelected = { name -> battle.named(name)?.let { battle.pick(side, it) } },
                    modifier = Modifier.weight(1f),
                )
            } else {
                CatalogTextField(
                    label = "Pokémon",
                    value = ChampionsDex.speciesOrNull(state.name)?.name?.value ?: state.name.value,
                    catalog = rememberPokemonCatalog(team),
                    onValueSelected = { state.pickSpecies(PokemonName(it)) },
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onPasteClick, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(painterResource(Res.drawable.content_paste), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("From Paste", maxLines = 1, softWrap = false)
                }
            }
        }
        if (state.availableForms.size > 1 && state.megaFormOfItem == null) {
            DropdownField(
                label = "Form",
                selected = state.form,
                options = state.availableForms,
                optionText = { it.pretty },
                onSelect = { state.selectForm(it) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // a grid of 2 columns, a field alone on its row taking the whole width
        FieldPairRow(
            first = { modifier -> AbilityField(state, modifier) },
            second = { modifier ->
                CatalogTextField(
                    label = "Item",
                    value = state.item,
                    catalog = ITEM_CATALOG,
                    onValueSelected = { state.item = it },
                    leadingIcon = state.item.ifBlank { null }
                        ?.let { { DamageCalcItemIcon(it, Modifier.size(ITEM_ICON_SIZE)) } },
                    modifier = modifier,
                )
            },
        )
        FieldPairRow(
            first = { modifier ->
                NatureField(state.nature, onSelect = { state.nature = it }, modifier = modifier)
            },
            second = { modifier ->
                DropdownField(
                    label = "Status",
                    selected = state.status,
                    options = Status.entries,
                    optionText = { it.displayName },
                    onSelect = { state.status = it },
                    modifier = modifier,
                )
            },
        )
        // the settings shown for some abilities and statuses only
        FieldPairRow(
            // the ability settings the source calculator shows for these abilities only
            first = when (state.resolvedAbility) {
                Ability.RIVALRY -> { modifier ->
                    DropdownField(
                        label = "Rivalry",
                        selected = state.rivalry,
                        options = RivalryRelation.entries,
                        optionText = { it.displayName },
                        onSelect = { state.rivalry = it },
                        modifier = modifier,
                    )
                }
                Ability.SUPREME_OVERLORD -> { modifier ->
                    DropdownField(
                        label = "Fainted Allies",
                        selected = state.faintedAllyCount,
                        options = FAINTED_ALLY_COUNTS.toList(),
                        optionText = ::faintedAlliesText,
                        onSelect = { state.faintedAllyCount = it },
                        modifier = modifier,
                    )
                }
                else -> null
            },
            second = if (state.status == Status.BADLY_POISONED) {
                { modifier ->
                    DropdownField(
                        label = "Toxic Damage",
                        selected = state.toxicCounter,
                        options = TOXIC_COUNTERS.toList(),
                        optionText = ::toxicCounterText,
                        onSelect = { state.toxicCounter = it },
                        modifier = modifier,
                    )
                }
            } else null,
        )
    }
}

/**
 * The side (Pokémon 1/2) as an overline, the pokemon's form and its types. Aligned on the sprite's side
 */
@Composable
private fun PokemonHeaderTitle(state: DamageCalcPokemonState, side: DamageCalcSide) {
    val horizontalAlignment = if (side == DamageCalcSide.ATTACKER) Alignment.Start else Alignment.End
    Column(horizontalAlignment = horizontalAlignment, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            side.desktopName,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PokemonFormTitle(state, horizontalAlignment)
    }
}

/**
 * The corner of the header: the pokemon's set, and under it the mega switch of a pokemon holding its mega stone
 * (instead of a form selection) or Dondozo's Commander button
 */
@Composable
private fun HeaderCorner(
    state: DamageCalcPokemonState,
    horizontalAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    // without the touch targets' margins, for both to fit in the sprite's height
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Column(modifier, horizontalAlignment = horizontalAlignment, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // only for the species having preset sets
            if (state.presetSets.isNotEmpty()) SetChip(state)
            // at its real size, to be aligned with the set and not too close to it
            if (state.hasMegaSwitchOrCommander) MegaSwitchOrCommander(state, megaSwitchScale = 1f)
        }
    }
}

/**
 * The pokemon's set, opening a menu to choose another one. Its name is ellipsized when it's too long, and shown whole
 * when hovering the chip
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetChip(state: DamageCalcPokemonState) {
    var expanded by remember { mutableStateOf(false) }
    val setName = state.setChoice.text
    // the same padding as the mega switch and the Commander button under it
    Box(Modifier.padding(horizontal = 8.dp)) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(setName) } },
            state = rememberTooltipState(),
        ) {
            FilterChip(
                selected = false,
                onClick = { expanded = true },
                label = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Set", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                        Text(
                            setName,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = calcChipColors(),
                border = calcChipBorder(selected = false),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.setChoices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.text, fontWeight = if (choice == state.setChoice) FontWeight.Bold else null) },
                    onClick = {
                        state.chooseSet(choice)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * The ability, with its "ability on" toggle for the abilities the source calculator has one for
 */
@Composable
private fun AbilityField(state: DamageCalcPokemonState, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CatalogTextField(
            label = "Ability",
            value = state.ability,
            catalog = rememberAbilityCatalog(),
            onValueSelected = { state.ability = it },
            modifier = Modifier.weight(1f),
        )
        if (state.hasAbilityToggle) {
            FilterChip(
                selected = state.isAbilityActive,
                onClick = { state.isAbilityActive = !state.isAbilityActive },
                label = {
                    Text(
                        "Active",
                        fontWeight = if (state.isAbilityActive) FontWeight.Bold else null,
                        maxLines = 1,
                        softWrap = false,
                    )
                },
                // like the field panel's chips, the default selected color barely standing out on the card
                colors = calcChipColors(),
                border = calcChipBorder(state.isAbilityActive),
            )
        }
    }
}

/**
 * A row of the set's grid: two fields sharing the width, a single one taking all of it, nothing without fields. Each
 * field is given the modifier to apply
 */
@Composable
internal fun FieldPairRow(
    first: (@Composable (Modifier) -> Unit)?,
    second: (@Composable (Modifier) -> Unit)?,
) {
    if (first == null && second == null) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        first?.invoke(Modifier.weight(1f))
        second?.invoke(Modifier.weight(1f))
    }
}

/**
 * One button per pokemon of the team, filling this pokemon with its set
 */
@Composable
private fun TeamPokemonButtons(team: Teamlytics, state: DamageCalcPokemonState, side: DamageCalcSide) {
    Column(verticalArrangement = Arrangement.spacedBy(TEAM_BUTTONS_SPACING)) {
        team.pokePaste.pokemons.forEach { pokemon ->
            TeamPokemonButton(pokemon, state, side, TEAM_SPRITE_SIZE, Modifier.size(TEAM_SPRITE_SIZE + 8.dp))
        }
    }
}

/**
 * A button filling [state] with the set of [pokemon], a pokemon of the team. Highlighted while [state] still has its set
 */
@Composable
internal fun TeamPokemonButton(
    pokemon: Pokemon,
    state: DamageCalcPokemonState,
    side: DamageCalcSide,
    spriteSize: Dp,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = { state.fillFrom(pokemon) },
        border = if (state.hasSetOf(pokemon)) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else CardDefaults.outlinedCardBorder(),
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // like the header's sprite, the attacker faces right, towards its target
            PokemonSprite(
                pokemon.name,
                Modifier.size(spriteSize),
                facingDirection = if (side == DamageCalcSide.ATTACKER) FacingDirection.RIGHT else FacingDirection.LEFT,
            )
        }
    }
}

private val TEAM_SPRITE_SIZE = 64.dp
private val TEAM_BUTTONS_SPACING = 8.dp

@Composable
private fun StatPointsHeader(state: DamageCalcPokemonState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Stat Points", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        if (state.exceedsMaxTotalStatPoints) {
            Text(
                "${-state.remainingStatPoints} over",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Text("${state.remainingStatPoints} left", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * A move, with its settings (crit, 2x BP...) next to it
 */
@Composable
private fun MoveRow(state: DamageCalcPokemonState, index: Int, move: String, catalog: SuggestionCatalog) {
    val championsMove = state.championsMove(index)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CatalogTextField(
            label = "Move ${index + 1}",
            value = move,
            catalog = catalog,
            onValueSelected = { state.setMove(index, it) },
            leadingIcon = championsMove?.let { { MoveTypeImage(it.type, Modifier.size(MOVE_TYPE_ICON_SIZE)) } },
            modifier = Modifier.weight(1f),
        )
        if (move.isNotBlank()) {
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
                    useMenu = true,
                )
            }
            state.selectableHitCounts(index)?.let {
                HitCountChip(
                    hits = state.hitCount(index),
                    selectableHitCounts = it,
                    onHitCountSelected = { hits -> state.selectHitCount(index, hits) },
                    useMenu = true,
                )
            }
        }
    }
}

/**
 * Field to type the exact current HP points
 */
@Composable
private fun CurrentHpField(state: DamageCalcPokemonState) {
    val currentHp = state.currentHp ?: return
    val maxHp = state.maxHp ?: return
    var text by remember(currentHp) { mutableStateOf(currentHp.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { newText ->
            text = newText.filter { it.isDigit() }.take(4)
            text.toIntOrNull()?.let(state::setCurrentHp)
        },
        label = { Text("HP") },
        singleLine = true,
        isError = text.toIntOrNull()?.let { it > maxHp } ?: true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.width(96.dp),
    )
}

/**
 * Text field suggesting the values of [catalog]. A value is only applied once it's one of [catalog] (with its
 * spelling, see [SuggestionCatalog.match]), the field being in error until then
 */
@Composable
private fun CatalogTextField(
    label: String,
    value: String,
    catalog: SuggestionCatalog,
    onValueSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    var text by remember(value) { mutableStateOf(value) }
    SuggestionTextField(
        value = text,
        onValueChange = { newText ->
            text = newText
            val match = catalog.match(newText)
            if (match != null && match != value) onValueSelected(match)
        },
        suggestions = catalog.values,
        suggestionText = { it },
        label = label,
        modifier = modifier,
        isError = catalog.match(text) == null,
        suggestionLeadingContent = catalog.suggestionLeadingContent,
        suggestionTrailingContent = catalog.suggestionTrailingContent,
        leadingIcon = leadingIcon,
    )
}
