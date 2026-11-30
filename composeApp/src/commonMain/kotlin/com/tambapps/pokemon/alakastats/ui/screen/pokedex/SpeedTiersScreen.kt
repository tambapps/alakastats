package com.tambapps.pokemon.alakastats.ui.screen.pokedex

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.check
import alakastats.composeapp.generated.resources.close
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.PokedexSpecies
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.composables.ScrollToTopButton
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardActions
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

// the tiers come after the options and the header in the list
private const val FIRST_TIER_INDEX = 2
private const val HIGHLIGHT_ALPHA = 0.16f
private const val ODD_ROW_ALPHA = 0.04f

/**
 * The speed tiers: the Pokémon grouped by base speed, fastest first, with their level 50 speeds, to learn them. In
 * revision mode, a speed is hidden until tapped. A sprite opens the Pokémon's sheet
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedTiersScreen() {
    val viewModel = koinViewModel<SpeedTiersViewModel>()
    val navigator = LocalAppNavigator.current
    val isCompact = LocalIsCompact.current
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    // measured, for the options to fade as they scroll away and a tier not to be under the header
    var optionsHeight by remember { mutableIntStateOf(0) }
    var headerHeight by remember { mutableIntStateOf(0) }
    // a search goes to the first tier matching it, right under the header
    val firstMatchIndex = viewModel.firstMatchIndex
    LaunchedEffect(firstMatchIndex) {
        if (firstMatchIndex != null) {
            listState.animateScrollToItem(firstMatchIndex + FIRST_TIER_INDEX, scrollOffset = -headerHeight)
        }
    }
    val valueWidth = if (isCompact) 46.dp else 64.dp
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .then(if (isCompact) Modifier.safeContentPadding() else Modifier.padding(all = 16.dp))
        ) {
            Box(Modifier.fillMaxWidth()) {
                BackIconButton(navigator, Modifier.align(Alignment.CenterStart))
                Text(
                    "Speed tiers",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().widthIn(max = 1000.dp).align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp)
            ) {
                // kept on top: a search scrolls the list
                SearchField(viewModel)
                Spacer(Modifier.height(8.dp))
                when {
                    viewModel.isLoading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    viewModel.loadingFailed -> Text(
                        "The Pokédex couldn't be loaded",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                    else -> LazyColumnWithScrollbar(
                        state = listState,
                        // on desktop, room for the scrollbar on the right of the rows
                        contentPadding = PaddingValues(bottom = 16.dp, end = if (isCompact) 0.dp else 16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // the options scroll away, fading, to leave the room to the Pokémon
                        item(key = "options") {
                            SpeedTiersOptions(
                                viewModel,
                                Modifier.onSizeChanged { optionsHeight = it.height }.graphicsLayer {
                                    alpha = when {
                                        listState.firstVisibleItemIndex > 0 -> 0f
                                        optionsHeight == 0 -> 1f
                                        else -> 1f - listState.firstVisibleItemScrollOffset.toFloat() / optionsHeight
                                    }
                                },
                            )
                        }
                        stickyHeader(key = "header") {
                            HeaderRow(viewModel.columns, valueWidth, Modifier.onSizeChanged { headerHeight = it.height })
                        }
                        itemsIndexed(viewModel.tiers, key = { _, tier -> tier.baseSpeed }) { index, tier ->
                            TierRow(
                                tier = tier,
                                viewModel = viewModel,
                                odd = index % 2 == 1,
                                valueWidth = valueWidth,
                                spriteSize = if (isCompact) 48.dp else 64.dp,
                                onPokemonClick = { navigator.push(AppRoute.PokedexPokemon(it.id)) },
                            )
                        }
                    }
                }
            }
        }
        // shown once the options are scrolled away
        ScrollToTopButton(listState, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun SearchField(viewModel: SpeedTiersViewModel) {
    OutlinedTextField(
        value = viewModel.query,
        onValueChange = { viewModel.query = it },
        placeholder = { Text("Find a Pokémon...") },
        singleLine = true,
        keyboardOptions = searchKeyboardOptions,
        keyboardActions = searchKeyboardActions(),
        shape = RoundedCornerShape(12.dp),
        trailingIcon = {
            if (viewModel.query.isNotEmpty()) {
                IconButton(onClick = { viewModel.query = "" }) {
                    Icon(painterResource(Res.drawable.close), contentDescription = "Clear the search")
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The Pokémon listed, the revision mode, the speeds shown and what they are */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedTiersOptions(viewModel: SpeedTiersViewModel, modifier: Modifier) {
    Column(modifier.padding(bottom = 8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CheckChip("Megas", viewModel.includeMegas, viewModel::toggleMegas)
            CheckChip("Revision", viewModel.revisionMode, viewModel::toggleRevisionMode)
            if (viewModel.revisionMode && viewModel.revealed.isNotEmpty()) {
                TextButton(onClick = viewModel::hideAll) { Text("Hide all") }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            for (column in SpeedTierColumn.entries) {
                CheckChip(column.label, column in viewModel.columns) { viewModel.toggleColumn(column) }
            }
        }
        Text(
            // the base speed needs no explaining
            "Level 50. " + (viewModel.columns - SpeedTierColumn.BASE)
                .joinToString(" · ") { "${it.label}: ${it.description.lowercase()}" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CheckChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = if (selected) {
            { Icon(painterResource(Res.drawable.check), contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}

@Composable
private fun HeaderRow(columns: List<SpeedTierColumn>, valueWidth: Dp, modifier: Modifier) {
    // on the background: the rows scroll under it
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (column in columns) {
                HeaderText(column.label, Modifier.width(valueWidth))
            }
            HeaderText("Pokémon", Modifier.weight(1f).padding(horizontal = 8.dp), TextAlign.Start)
        }
        HorizontalDivider()
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier, textAlign: TextAlign = TextAlign.Center) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        maxLines = 2,
        modifier = modifier,
    )
}

/** A base speed, its Pokémon and their speeds. One matching the search is highlighted */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierRow(
    tier: SpeedTier,
    viewModel: SpeedTiersViewModel,
    odd: Boolean,
    valueWidth: Dp,
    spriteSize: Dp,
    onPokemonClick: (PokedexSpecies) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val background = when {
        tier.matchesQuery -> primary.copy(alpha = HIGHLIGHT_ALPHA)
        odd -> MaterialTheme.colorScheme.onSurface.copy(alpha = ODD_ROW_ALPHA)
        else -> Color.Transparent
    }
    Column {
        Row(
            Modifier.fillMaxWidth().background(background).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // the base speed and its speeds, read together
            for (column in viewModel.columns) {
                SpeedCell(
                    value = column.valueOf(tier),
                    emphasized = column == SpeedTierColumn.BASE,
                    hidden = viewModel.isHidden(tier, column),
                    // the base speed is never hidden: it doesn't look like it could be
                    revisionMode = viewModel.revisionMode && column != SpeedTierColumn.BASE,
                    onClick = { viewModel.toggleReveal(tier, column) },
                    modifier = Modifier.width(valueWidth),
                )
            }
            // the Pokémon take the rest of the width
            FlowRow(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                for (pokemon in tier.pokemons) {
                    val matches = tier.matchesQuery && viewModel.matchesQuery(pokemon)
                    PokemonSprite(
                        pokemon.pokemonName,
                        Modifier.size(spriteSize)
                            .clip(CircleShape)
                            .then(if (matches) Modifier.background(primary.copy(alpha = 0.3f)) else Modifier)
                            .clickable { onPokemonClick(pokemon) },
                        // facing their speeds, on their left
                        FacingDirection.LEFT,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/** A speed, or in revision mode a "?" revealing it when tapped (tapped again, it's hidden back) */
@Composable
private fun SpeedCell(
    value: Int,
    emphasized: Boolean,
    hidden: Boolean,
    revisionMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier.padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
        Text(
            if (hidden) "?" else value.toString(),
            // the base speed stands out from the speeds it gives
            style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = when {
                hidden -> MaterialTheme.colorScheme.onSurfaceVariant
                emphasized -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (revisionMode) {
                        Modifier.background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick)
                    } else Modifier
                )
                .padding(vertical = 4.dp),
        )
    }
}
