package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.UsualMega
import com.tambapps.pokemon.alakastats.ui.composables.ClearTextButton
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollError
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollLoading
import com.tambapps.pokemon.alakastats.ui.composables.MetaRollSubtitle
import com.tambapps.pokemon.alakastats.ui.composables.PoweredByMetaRoll
import com.tambapps.pokemon.alakastats.ui.composables.ScrollToTopButton
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardActions
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.service.FacingDirection
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs

// the rows don't stretch on wide screens
private val MAX_CONTENT_WIDTH = 700.dp

private val RANK_WIDTH = 48.dp
private val RANK_CHANGE_WIDTH = 48.dp
private val MEGA_SPRITE_SIZE = 28.dp

/**
 * The most used Pokémon on Pokémon Champions' doubles ladder, from MetaRoll
 */
@Composable
fun ChampionsUsageScreen() {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        UsageRankingList(listState)
        ScrollToTopButton(listState, Modifier.align(Alignment.BottomEnd))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UsageRankingList(listState: LazyListState) {
    val viewModel = koinViewModel<ChampionsUsageViewModel>()
    val navigator = LocalAppNavigator.current
    val isCompact = LocalIsCompact.current
    val contentModifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxWidth()
    val ranking = viewModel.ranking
    val pokemons = viewModel.shownPokemons
    LazyColumnWithScrollbar(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (isCompact) Modifier.safeContentPadding() else Modifier),
        state = listState,
        // room for the scroll to top button below the last Pokémon
        contentPadding = if (isCompact) PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 80.dp)
        else PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Champions Usage", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "The Pokémon played the most on the doubles ladder",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                if (ranking != null) MetaRollSubtitle(ranking.season, ranking.capturedAt)
                PoweredByMetaRoll()
            }
        }
        item { PokemonSearchField(viewModel, contentModifier.padding(bottom = 12.dp)) }
        viewModel.error?.let { error ->
            item {
                MetaRollError(error, shownInstead = if (ranking != null) "the ranking" else null, onRetry = viewModel::retry, modifier = contentModifier)
            }
        }
        when {
            ranking == null -> if (viewModel.isFetching) item { MetaRollLoading(contentModifier) }
            pokemons.isEmpty() -> item {
                Text(
                    if (ranking.pokemons.isEmpty()) "No Pokémon is ranked yet" else "No Pokémon matches \"${viewModel.query}\"",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = contentModifier.padding(vertical = 24.dp),
                )
            }
            else -> {
                stickyHeader(key = "header") { UsageHeaderRow(viewModel, contentModifier) }
                items(pokemons, key = { it.ranked.id }) { pokemon ->
                    Column(contentModifier) {
                        UsageRow(pokemon, viewModel, isCompact) {
                            navigator.push(AppRoute.ChampionsUsagePokemon(pokemon.ranked.id))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PokemonSearchField(viewModel: ChampionsUsageViewModel, modifier: Modifier) {
    OutlinedTextField(
        value = viewModel.query,
        onValueChange = { viewModel.query = it },
        label = { Text("Pokémon") },
        singleLine = true,
        keyboardOptions = searchKeyboardOptions,
        keyboardActions = searchKeyboardActions(),
        trailingIcon = if (viewModel.query.isNotEmpty()) {
            { ClearTextButton(onClick = { viewModel.query = "" }) }
        } else null,
        modifier = modifier,
    )
}

@Composable
private fun UsageHeaderRow(viewModel: ChampionsUsageViewModel, modifier: Modifier) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(modifier) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderCell("Rank", Modifier.width(RANK_WIDTH), TextAlign.Center)
                HeaderCell("Pokémon", Modifier.weight(1f).padding(start = 8.dp), TextAlign.Start)
                if (viewModel.hasDayChanges) HeaderCell("Day", Modifier.width(RANK_CHANGE_WIDTH), TextAlign.Center)
                if (viewModel.hasWeekChanges) HeaderCell("Week", Modifier.width(RANK_CHANGE_WIDTH), TextAlign.Center)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier, textAlign: TextAlign) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
private fun UsageRow(pokemon: ShownPokemon, viewModel: ChampionsUsageViewModel, isCompact: Boolean, onClick: () -> Unit) {
    val ranked = pokemon.ranked
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${ranked.rank}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(RANK_WIDTH),
        )
        PokemonSprite(pokemon.name.imageName, Modifier.size(if (isCompact) 48.dp else 56.dp), FacingDirection.RIGHT)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                pokemon.name.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ranked.mega?.let { MegaText(it) }
        }
        if (viewModel.hasDayChanges) RankChangeText(ranked.dayChange, Modifier.width(RANK_CHANGE_WIDTH))
        if (viewModel.hasWeekChanges) RankChangeText(ranked.weekChange, Modifier.width(RANK_CHANGE_WIDTH))
    }
}

@Composable
private fun MegaText(mega: UsualMega) {
    val name = PokemonName(mega.name)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PokemonSprite(name, Modifier.size(MEGA_SPRITE_SIZE), FacingDirection.RIGHT)
        Text(
            // the share of this Pokémon, not of the teams
            listOfNotNull(mega.percent?.let(::formatPercent), name.pretty).joinToString(" "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/** The places gained or lost: nothing when they aren't known */
@Composable
internal fun RankChangeText(change: RankChange, modifier: Modifier = Modifier) {
    val color = when (change) {
        RankChange.Unknown -> Color.Unspecified
        RankChange.New -> MaterialTheme.colorScheme.primary
        is RankChange.Moved -> when {
            change.places > 0 -> if (isDarkThemeEnabled()) Color(0xFF81C784) else Color(0xFF2E7D32)
            change.places < 0 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
    Text(
        formatRankChange(change),
        style = MaterialTheme.typography.labelLarge,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier,
    )
}

internal fun formatRankChange(change: RankChange): String = when (change) {
    RankChange.Unknown -> ""
    RankChange.New -> "new"
    is RankChange.Moved -> when {
        change.places > 0 -> "+${change.places}"
        change.places < 0 -> "-${abs(change.places)}"
        else -> "="
    }
}
