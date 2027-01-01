package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.arrow_forward
import alakastats.composeapp.generated.resources.content_copy
import alakastats.composeapp.generated.resources.critical_hit
import alakastats.composeapp.generated.resources.swap_horiz
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokeType
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.composables.MEGA_SWITCH_SCALE
import com.tambapps.pokemon.alakastats.ui.composables.MegaSwitch
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.ItemImage
import com.tambapps.pokemon.alakastats.ui.service.MoveTypeImage
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import com.tambapps.pokemon.alakastats.util.copyToClipboard
import com.tambapps.pokemon.util.MegaUtils.isMegaStone
import com.tambapps.pokemon.champions.data.ChampionsDex
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/**
 * Reusable damage calculator component, used both in the teamlytics tab and in the standalone screen
 *
 * @param team if provided, allows to fill the attacker/defender with a pokemon of this team
 * @param pagerSwipeEnabled whether the mobile pager can be swiped. Should be disabled when the component
 * is itself displayed inside a horizontal pager
 * @param battle the battle the calc is opened from, whose Pokémon it picks rather than fills
 */
@Composable
fun DamageCalc(
    viewModel: DamageCalcViewModel,
    modifier: Modifier = Modifier,
    team: Teamlytics? = null,
    pagerSwipeEnabled: Boolean = true,
    battle: DamageCalcBattle? = null,
) {
    val isCompact = LocalIsCompact.current
    CompositionLocalProvider(LocalDamageCalcBattle provides battle) {
        if (isCompact) {
            DamageCalcMobile(viewModel, modifier, team, pagerSwipeEnabled)
        } else {
            DamageCalcDesktop(viewModel, modifier, team)
        }
    }
}

@Composable
internal fun DamageResultHeader(
    viewModel: DamageCalcViewModel,
    onFieldSummaryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = resultCardColors(),
        border = resultCardBorder(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    calcTitle(viewModel, viewModel.selectedMoveSide),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.swap() }) {
                    Icon(
                        painter = painterResource(Res.drawable.swap_horiz),
                        contentDescription = "Swap attacker and defender"
                    )
                }
            }
            when (val result = viewModel.result) {
                is DamageCalcResult.Success -> {
                    Text(
                        if (result.dealsNoDamage) result.shownDamageText
                        else "${result.damageRangeText} (${result.damagePercentText})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    // no bar when there's no damage to show
                    if (!result.dealsNoDamage) {
                        DamageRangeBar(
                            currentHpFraction = result.currentHpFraction,
                            damageFractionRange = result.damageFractionRange,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        )
                    }
                    Text(result.koChanceText, style = MaterialTheme.typography.bodyMedium)
                }
                is DamageCalcResult.Error -> Text(
                    result.message,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    // only what of the field changed the damage, also the link to the field page
                    Text(
                        viewModel.result.asSuccess()?.fieldEffectsText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onFieldSummaryClick)
                    )
                }
                viewModel.result.asSuccess()?.let { CopyCalcButton(it) }
            }
        }
    }
}

/**
 * The sprites of the pokemon using the selected move and of its target, facing each other (the user on the left), for
 * the compact results where no other part of the screen shows both
 */
@Composable
internal fun CalcPokemonSprites(viewModel: DamageCalcViewModel) {
    val user = viewModel.pokemonState(viewModel.selectedMoveSide)
    val target = viewModel.pokemonState(viewModel.selectedMoveSide.opponent)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PokemonSprite(user.form, Modifier.size(SMALL_SPRITE_SIZE), facingDirection = FacingDirection.RIGHT)
        Icon(
            painter = painterResource(Res.drawable.arrow_forward),
            contentDescription = "attacks",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        PokemonSprite(target.form, Modifier.size(SMALL_SPRITE_SIZE), facingDirection = FacingDirection.LEFT)
    }
}

// e.g. "Mega Charizard X → Incineroar", from the pokemon using the move on [side] to its target
internal fun calcTitle(viewModel: DamageCalcViewModel, side: DamageCalcSide) =
    "${viewModel.pokemonState(side).form.pretty} → ${viewModel.pokemonState(side.opponent).form.pretty}"

@Composable
internal fun CopyCalcButton(result: DamageCalcResult.Success) {
    val snackbar = LocalSnackBar.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    IconButton(onClick = {
        scope.launch {
            if (copyToClipboard(clipboard, label = "Damage calc", text = result.description)) {
                snackbar.show("Copied to clipboard")
            } else {
                snackbar.show("Copy to clipboard not supported", SnackBar.Severity.ERROR)
            }
        }
    }) {
        Icon(
            painter = painterResource(Res.drawable.content_copy),
            contentDescription = "Copy calc to clipboard"
        )
    }
}

/**
 * The defender's HP bar after one use of the move, from left to right:
 * - green: the HP left even after the highest roll
 * - orange: the damage range, the HP left depending on the roll
 * - red: the HP surely lost to the move (its lowest roll)
 * - grey: the HP already missing before the move (when the current HP isn't full)
 *
 * @param currentHpFraction the defender's current HP, as a fraction of its max HP
 * @param damageFractionRange the damage of one use of the move, as fractions of the defender's max HP
 */
@Composable
internal fun DamageRangeBar(
    currentHpFraction: Float,
    damageFractionRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val missingHpColor = MaterialTheme.colorScheme.surfaceVariant
    val colors = damageBarColors()
    Canvas(modifier.height(8.dp)) {
        val cornerRadius = CornerRadius(size.height / 2)
        fun drawUpTo(fraction: Float, color: Color) = drawRoundRect(
            color,
            size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
            cornerRadius = cornerRadius
        )
        // each part is drawn from the left over the wider ones, so the visible part of each is what's past the next one
        drawRoundRect(missingHpColor, cornerRadius = cornerRadius)
        drawUpTo(currentHpFraction, colors.surelyLost)
        drawUpTo(currentHpFraction - damageFractionRange.start, colors.dependsOnRoll)
        drawUpTo(currentHpFraction - damageFractionRange.endInclusive, colors.alwaysLeft)
    }
}

private class DamageBarColors(val alwaysLeft: Color, val dependsOnRoll: Color, val surelyLost: Color)

// with clearly different brightness, so that the parts stay distinct for red-green colorblind players
@Composable
private fun damageBarColors() = if (isDarkThemeEnabled()) {
    DamageBarColors(alwaysLeft = Color(0xFF66BB6A), dependsOnRoll = Color(0xFFFFB74D), surelyLost = Color(0xFFE53935))
} else {
    DamageBarColors(alwaysLeft = Color(0xFF4CAF50), dependsOnRoll = Color(0xFFFFA726), surelyLost = Color(0xFFC62828))
}

/**
 * The background of the result cards (mobile, desktop, compact): neutral in both themes, so that the damage bar's
 * colors stand out and the card does from the field effects (Sun, Sand, Electric being close to the theme's gold)
 */
@Composable
internal fun resultCardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

/**
 * The border of the result cards, gold like their title and the selected chips, in both themes
 */
@Composable
internal fun resultCardBorder() = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)

internal val MOVE_TYPE_ICON_SIZE = 24.dp
internal val ITEM_ICON_SIZE = 28.dp

/**
 * The item's icon, nothing for no item
 */
@Composable
internal fun DamageCalcItemIcon(item: String, modifier: Modifier = Modifier) {
    if (item.isNotBlank()) {
        ItemImage(ItemName(item), modifier)
    }
}

/**
 * The pokemon's form and the icons of its types under it, for the headers of both layouts
 */
@Composable
internal fun PokemonFormTitle(state: DamageCalcPokemonState, horizontalAlignment: Alignment.Horizontal) {
    val species = ChampionsDex.speciesOrNull(state.form)
    Column(horizontalAlignment = horizontalAlignment, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(state.form.pretty, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (species != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOfNotNull(species.primaryType, species.secondaryType).forEach {
                    MoveTypeImage(it, Modifier.size(HEADER_TYPE_ICON_SIZE))
                }
            }
        }
    }
}

private val HEADER_TYPE_ICON_SIZE = 20.dp

/**
 * The sprite of the pokemon with its held item's icon in the bottom corner, like in the team previews. Not for a mega
 * stone, the mega switch already showing it
 */
@Composable
internal fun DamageCalcPokemonSprite(
    state: DamageCalcPokemonState,
    facingDirection: FacingDirection,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        PokemonSprite(state.form, Modifier.fillMaxSize(), facingDirection = facingDirection)
        if (state.item.isNotBlank() && !ItemName(state.item).isMegaStone) {
            DamageCalcItemIcon(state.item, Modifier.align(Alignment.BottomEnd).fillMaxSize(0.4f))
        }
    }
}

/**
 * Where the pokemon's one-click mechanic is: the mega switch of a pokemon holding its mega stone, Dondozo's Commander
 * button. See [hasMegaSwitchOrCommander]
 */
@Composable
internal fun MegaSwitchOrCommander(state: DamageCalcPokemonState, megaSwitchScale: Float = MEGA_SWITCH_SCALE) {
    when {
        state.megaFormOfItem != null ->
            MegaSwitch(state.isMegaEvolved, scale = megaSwitchScale, onCheckedChange = { state.setMegaEvolved(it) })
        state.canBeCommanded -> CommanderChip(state.isCommanded, onClick = { state.setCommanded(!state.isCommanded) })
    }
}

internal val DamageCalcPokemonState.hasMegaSwitchOrCommander get() = megaFormOfItem != null || canBeCommanded

private val TATSUGIRI = PokemonName("Tatsugiri")

/**
 * A Tatsugiri commanding Dondozo, raising its stats by 2 stages: a toggle like the field's, with the mega switch's
 * padding
 */
@Composable
private fun CommanderChip(selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("Commander", fontWeight = if (selected) FontWeight.Bold else null, maxLines = 1, softWrap = false) },
        leadingIcon = { PokemonSprite(TATSUGIRI, Modifier.size(28.dp)) },
        colors = calcChipColors(),
        border = calcChipBorder(selected),
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/**
 * The type icon of a suggested move, nothing for a name that isn't a Champions move
 */
@Composable
internal fun MoveSuggestionTypeIcon(moveName: String) {
    ChampionsDex.moveOrNull(MoveName(moveName))?.let { MoveTypeImage(it.type, Modifier.size(MOVE_TYPE_ICON_SIZE)) }
}

/**
 * An explosion, after a move calculated as a critical hit wherever its crit toggle is out of sight, and in the toggle
 * itself to tie the two
 */
@Composable
internal fun CritIcon(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(painterResource(Res.drawable.critical_hit), contentDescription = "Critical hit", modifier = modifier, tint = tint)
}

/**
 * The type of the move at [index] of the [side] pokemon: the one it has in the calc when there's one (e.g. Weather Ball
 * in Rain), else its own
 */
internal fun DamageCalcViewModel.moveTypeOf(side: DamageCalcSide, index: Int): PokeType? =
    moveResults[side]?.getOrNull(index)?.asSuccess()?.moveType
        ?: pokemonState(side).championsMove(index)?.type

@Composable
internal fun MoveChips(viewModel: DamageCalcViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val attacker = viewModel.attacker
        attacker.moves.forEachIndexed { index, move ->
            // empty move slots are not selectable
            if (move.isBlank()) return@forEachIndexed
            val hits = attacker.hitCount(index)
            val moveType = viewModel.moveTypeOf(DamageCalcSide.ATTACKER, index)
            FilterChip(
                selected = viewModel.selectedMoveSide == DamageCalcSide.ATTACKER && viewModel.selectedMoveIndex == index,
                onClick = { viewModel.selectMove(DamageCalcSide.ATTACKER, index) },
                label = { Text(if (hits > 1) "$move ×$hits" else move) },
                leadingIcon = moveType?.let { { MoveTypeImage(it, Modifier.size(FilterChipDefaults.IconSize)) } },
                trailingIcon = if (attacker.isCritical(index)) {
                    { CritIcon(Modifier.size(FilterChipDefaults.IconSize)) }
                } else null,
                // opaque like the pages' tiles, the field effects being drawn behind
                colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
    }
}
