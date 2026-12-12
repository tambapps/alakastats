package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.model.PokedexSpecies
import com.tambapps.pokemon.alakastats.domain.model.PokemonUsage
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.SpreadShare
import com.tambapps.pokemon.alakastats.domain.model.UsageMatchup
import com.tambapps.pokemon.alakastats.domain.model.UsageShare
import com.tambapps.pokemon.alakastats.domain.model.usageIdOf
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollError
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollLoading
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollSubtitle
import com.tambapps.pokemon.alakastats.ui.composables.MegaSwitch
import com.tambapps.pokemon.alakastats.ui.composables.MyCard
import com.tambapps.pokemon.alakastats.ui.composables.PokemonStatsRadar
import com.tambapps.pokemon.alakastats.ui.composables.PokemonWheelPickerDialog
import com.tambapps.pokemon.alakastats.ui.composables.PoweredByMetaRoll
import com.tambapps.pokemon.alakastats.ui.composables.formatTenths
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.ItemImage
import com.tambapps.pokemon.alakastats.ui.service.MoveTypeImage
import com.tambapps.pokemon.alakastats.ui.service.PokemonArtwork
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val MAX_CONTENT_WIDTH = 1000.dp
private val ICON_SIZE = 24.dp

// the API gives up to 30 of them, the last ones rarely played
private const val SHOWN_SPREADS = 6

// Pokémon Champions' battles: level 50, every IV at its best
private const val CHAMPIONS_LEVEL = 50
private const val CHAMPIONS_IV = 31

private val MEGA_CELL_WIDTH = 160.dp
private val MEGA_SPRITE_SIZE = 112.dp

/**
 * How a Pokémon is played on Pokémon Champions' doubles ladder, from MetaRoll
 *
 * @param id the id of the Pokémon in MetaRoll's API
 */
@Composable
fun PokemonUsageScreen(id: String) {
    val viewModel = koinViewModel<PokemonUsageViewModel> { parametersOf(id) }
    val navigator = LocalAppNavigator.current
    val isCompact = LocalIsCompact.current
    val usage = viewModel.usage
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (isCompact) Modifier.safeContentPadding() else Modifier.padding(all = 16.dp))
    ) {
        Box(Modifier.fillMaxWidth()) {
            BackIconButton(navigator, Modifier.align(Alignment.CenterStart))
            Text(
                viewModel.pokemonName.displayName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val contentModifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxWidth()
            viewModel.error?.let { error ->
                MetaRollError(error, shownInstead = if (usage != null) "the usage" else null, onRetry = viewModel::retry, modifier = contentModifier)
            }
            if (usage != null) {
                UsageHeader(usage, viewModel.pokemonName, isCompact)
                Spacer(Modifier.height(16.dp))
                UsageSections(usage, viewModel.names, isCompact, contentModifier)
                Spacer(Modifier.height(24.dp))
            } else if (viewModel.isFetching) {
                MetaRollLoading(contentModifier)
            }
        }
    }
}

@Composable
private fun UsageHeader(usage: PokemonUsage, name: UsagePokemonName, isCompact: Boolean) {
    val navigator = LocalAppNavigator.current
    PokemonArtwork(name.imageName, Modifier.size(if (isCompact) 140.dp else 180.dp), FacingDirection.RIGHT)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("#${usage.rank} on the doubles ladder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (usage.dayChange is RankChange.New || (usage.dayChange as? RankChange.Moved)?.places.let { it != null && it != 0 }) {
            RankChangeText(usage.dayChange)
        }
    }
    MetaRollSubtitle(usage.season, usage.capturedAt)
    PoweredByMetaRoll()
    name.species?.let { species ->
        OutlinedButton(
            onClick = { navigator.push(AppRoute.PokedexPokemon(species.id)) },
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text("See in the Pokédex")
        }
    }
    Text(
        "The percentages are out of the ${name.displayName} played, not out of all the teams",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun UsageSections(usage: PokemonUsage, names: UsageNames, isCompact: Boolean, modifier: Modifier) {
    // the stats card shows the nature and the spread picked, the most common ones at first
    var selectedNature by remember(usage.id) { mutableIntStateOf(0) }
    var selectedSpread by remember(usage.id) { mutableIntStateOf(0) }
    // the Mega whose stats are shown, null when it isn't mega evolved
    var selectedMega by remember(usage.id) { mutableStateOf<PokedexSpecies?>(null) }
    var showsMegaDialog by remember(usage.id) { mutableStateOf(false) }
    val species = names.pokemon(usage.name).species
    val megas = species?.let { names.megasOf(it) }.orEmpty()
    val stats = @Composable {
        StatsCard(
            usage,
            selectedMega ?: species,
            usage.natures.getOrNull(selectedNature),
            usage.spreads.getOrNull(selectedSpread),
            megaSwitch = if (megas.isEmpty()) null else ({
                MegaSwitch(selectedMega != null, onCheckedChange = { checked ->
                    when {
                        !checked -> selectedMega = null
                        // which one is picked in a dialog
                        megas.size > 1 -> showsMegaDialog = true
                        else -> selectedMega = megas.first()
                    }
                })
            }),
        )
    }
    if (showsMegaDialog) {
        if (isCompact) {
            PokemonWheelPickerDialog(
                title = "Select Mega",
                pokemons = megas.map { it.pokemonName },
                initialIndex = megas.indexOf(usualMega(usage, megas)).coerceAtLeast(0),
                onPicked = { selectedMega = megas[it] },
                onDismissRequest = { showsMegaDialog = false },
            )
        } else {
            MegaGridDialog(megas, onPicked = { selectedMega = it }, onDismissRequest = { showsMegaDialog = false })
        }
    }
    val natures = @Composable { modifier: Modifier ->
        NaturesCard(usage, selectedNature, onSelect = { selectedNature = it }, modifier)
    }
    val spreads = @Composable { modifier: Modifier ->
        SpreadsCard(usage, selectedSpread, onSelect = { selectedSpread = it }, modifier)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (isCompact) {
            MovesCard(usage, names)
            ItemsCard(usage)
            AbilitiesCard(usage, names)
            stats()
            natures(Modifier.fillMaxWidth())
            spreads(Modifier.fillMaxWidth())
            TeammatesCard(usage, names)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MovesCard(usage, names)
                    AbilitiesCard(usage, names)
                    TeammatesCard(usage, names)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ItemsCard(usage)
                    stats()
                }
            }
            // side by side, right under the stats they pick, both as tall as the longest
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (usage.natures.isNotEmpty()) natures(Modifier.weight(1f).fillMaxHeight())
                if (usage.spreads.isNotEmpty()) spreads(Modifier.weight(1f).fillMaxHeight())
            }
        }
        MatchupsCard(usage, names, isCompact)
    }
}

@Composable
private fun MovesCard(usage: PokemonUsage, names: UsageNames) = SharesCard("Moves", usage.moves) { MoveShareRow(it, names) }

@Composable
private fun ItemsCard(usage: PokemonUsage) = SharesCard("Items", usage.items) { item ->
    ShareRow(item.name, item.percent, icon = { ItemImage(ItemName(item.name), Modifier.size(ICON_SIZE)) })
}

@Composable
private fun AbilitiesCard(usage: PokemonUsage, names: UsageNames) = SharesCard("Abilities", usage.abilities) { share ->
    val navigator = LocalAppNavigator.current
    val ability = names.ability(share.name)
    ShareRow(
        ability?.name?.en ?: share.name,
        share.percent,
        onClick = ability?.let { { navigator.push(AppRoute.PokedexAbility(it.id)) } },
    )
}

@Composable
private fun NaturesCard(usage: PokemonUsage, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    if (usage.natures.isEmpty()) return
    UsageCard("Natures", modifier) {
        usage.natures.forEachIndexed { index, nature ->
            ShareRow(nature.name, nature.percent, onClick = { onSelect(index) }, selected = index == selected)
        }
    }
}

@Composable
private fun SpreadsCard(usage: PokemonUsage, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    if (usage.spreads.isEmpty()) return
    UsageCard("Stat Points", modifier) {
        usage.spreads.take(SHOWN_SPREADS).forEachIndexed { index, spread ->
            ShareRow(formatSpread(spread.statPoints), spread.percent, onClick = { onSelect(index) }, selected = index == selected)
        }
        Caption("The game doesn't tell which nature goes with which spread")
    }
}

/**
 * The stats of the nature and the spread picked in their cards
 *
 * @param species the form whose stats are shown: the Mega when it's mega evolved
 * @param megaSwitch to mega evolve it, null when it can't
 */
@Composable
private fun StatsCard(
    usage: PokemonUsage,
    species: PokedexSpecies?,
    nature: UsageShare?,
    spread: SpreadShare?,
    megaSwitch: (@Composable () -> Unit)?,
) {
    if (species == null || (usage.natures.isEmpty() && usage.spreads.isEmpty())) return
    val statPoints = spread?.statPoints ?: PokeStats.default(0)
    UsageCard("Stats", action = megaSwitch) {
        PokemonStatsRadar(
            baseStats = species.baseStats,
            nature = nature?.let { natureOf(it.name) },
            investments = statPoints,
            ivs = PokeStats.default(CHAMPIONS_IV),
            level = CHAMPIONS_LEVEL,
            usesLegacySystem = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            listOfNotNull(
                species.takeIf { it.isMega }?.displayName,
                nature?.name,
                spread?.let { formatSpread(it.statPoints) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Caption("Pick a nature and a spread to see their stats at level $CHAMPIONS_LEVEL")
    }
}

/** The Megas side by side, on desktop instead of a wheel picker: a click on one picks it */
@Composable
private fun MegaGridDialog(megas: List<PokedexSpecies>, onPicked: (PokedexSpecies) -> Unit, onDismissRequest: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Select Mega") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mega in megas) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(MEGA_CELL_WIDTH)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                onPicked(mega)
                                onDismissRequest()
                            }
                            .padding(8.dp),
                    ) {
                        PokemonSprite(mega.pokemonName, Modifier.size(MEGA_SPRITE_SIZE))
                        Text(
                            mega.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
    )
}

/** The Mega played the most, out of the ones it has: the one whose Mega Stone is held the most, the first one if none is */
private fun usualMega(usage: PokemonUsage, megas: List<PokedexSpecies>): PokedexSpecies? = megas.maxByOrNull { mega ->
    val stone = mega.megaStone?.name?.en ?: return@maxByOrNull -1.0
    usage.items.firstOrNull { it.name.equals(stone, ignoreCase = true) }?.percent ?: -1.0
}

private fun natureOf(name: String): Nature? = Nature.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeammatesCard(usage: PokemonUsage, names: UsageNames) {
    if (usage.teammates.isEmpty()) return
    val navigator = LocalAppNavigator.current
    UsageCard("Teammates") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (teammate in usage.teammates) {
                val name = names.pokemon(teammate)
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { navigator.push(AppRoute.ChampionsUsagePokemon(usageIdOf(teammate))) }
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PokemonSprite(name.imageName, Modifier.size(40.dp), FacingDirection.RIGHT)
                    Text(name.displayName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
        Caption("From the most common one")
    }
}

// MetaRoll calls the figures games won and lost, but they're too uneven for that (e.g. 1,221 against 13,078): they
// look like knockouts. So the labels don't tell what it is to beat
@Composable
private fun MatchupsCard(usage: PokemonUsage, names: UsageNames, isCompact: Boolean) {
    val beats = @Composable { modifier: Modifier ->
        MatchupsSection("Often beats", usage.beats, "With these moves", usage.beatsWith, usage.id, names, modifier)
    }
    val losesTo = @Composable { modifier: Modifier ->
        MatchupsSection("Often beaten by", usage.losesTo, "With these moves", usage.beatenBy, usage.id, names, modifier)
    }
    if (usage.beats.isEmpty() && usage.losesTo.isEmpty() && usage.beatsWith.isEmpty() && usage.beatenBy.isEmpty()) return
    UsageCard("Matchups") {
        Caption("How often it happens, which isn't the odds: the Pokémon met the most can be in both lists")
        if (isCompact) {
            beats(Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            losesTo(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                beats(Modifier.weight(1f))
                losesTo(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MatchupsSection(
    title: String,
    matchups: List<UsageMatchup>,
    movesTitle: String,
    moves: List<UsageShare>,
    usageId: String,
    names: UsageNames,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (matchups.isNotEmpty()) {
            SubTitle(title)
            for (matchup in matchups) MatchupRow(matchup, usageId, names)
        }
        if (moves.isNotEmpty()) {
            SubTitle(if (matchups.isEmpty()) "$title: ${movesTitle.lowercase()}" else movesTitle)
            for (move in moves) MoveShareRow(move, names)
        }
    }
}

@Composable
private fun MatchupRow(matchup: UsageMatchup, usageId: String, names: UsageNames) {
    val navigator = LocalAppNavigator.current
    val name = names.pokemon(matchup.name)
    val id = usageIdOf(matchup.name)
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (id != usageId) Modifier.clickable { navigator.push(AppRoute.ChampionsUsagePokemon(id)) } else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokemonSprite(name.imageName, Modifier.size(40.dp), FacingDirection.RIGHT)
        RowText(name.displayName, Modifier.weight(1f).padding(horizontal = 8.dp))
        matchup.times?.let { Text(formatTimes(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun MoveShareRow(share: UsageShare, names: UsageNames) {
    val navigator = LocalAppNavigator.current
    val move = names.move(share.name)
    ShareRow(
        move?.name?.en ?: share.name,
        share.percent,
        icon = { if (move != null) MoveTypeImage(move.type, Modifier.size(20.dp)) },
        onClick = move?.let { { navigator.push(AppRoute.PokedexMove(it.id)) } },
    )
}

@Composable
private fun SharesCard(title: String, shares: List<UsageShare>, row: @Composable (UsageShare) -> Unit) {
    if (shares.isEmpty()) return
    UsageCard(title) {
        for (share in shares) row(share)
    }
}

/** A name and its percentage, also as a bar behind them */
@Composable
private fun ShareRow(
    name: String,
    percent: Double?,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val fraction = ((percent ?: 0.0) / 100).coerceIn(0.0, 1.0).toFloat()
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth()
            // an outline rather than a fill: the fill is already the percentage's bar
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clip(shape)
            .drawBehind { drawRect(barColor, size = Size(size.width * fraction, size.height)) }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(ICON_SIZE), contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.size(8.dp))
        }
        RowText(name, Modifier.weight(1f), if (selected) FontWeight.SemiBold else null)
        if (percent != null) {
            Text(
                formatPercent(percent),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun RowText(text: String, modifier: Modifier, fontWeight: FontWeight? = null) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = fontWeight,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun UsageCard(
    title: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    MyCard(modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SubTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal fun formatPercent(percent: Double): String = if (percent < 0.05) "<0.1%" else "${formatTenths(percent)}%"

internal fun formatTimes(times: Int): String {
    val figures = times.toString().reversed().chunked(3).joinToString(",").reversed()
    return if (times == 1) "1 time" else "$figures times"
}

/** The Stat Points of a spread, without the stats having none */
internal fun formatSpread(statPoints: PokeStats): String = listOf(
    statPoints.hp to "HP",
    statPoints.attack to "Atk",
    statPoints.defense to "Def",
    statPoints.specialAttack to "SpA",
    statPoints.specialDefense to "SpD",
    statPoints.speed to "Spe",
).filter { (points, _) -> points > 0 }.joinToString(" / ") { (points, stat) -> "$points $stat" }.ifEmpty { "No Stat Points" }
