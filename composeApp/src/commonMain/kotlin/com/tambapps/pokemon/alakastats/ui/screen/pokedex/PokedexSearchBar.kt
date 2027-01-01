package com.tambapps.pokemon.alakastats.ui.screen.pokedex

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.ability
import alakastats.composeapp.generated.resources.close
import alakastats.composeapp.generated.resources.search
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.PokedexAbility
import com.tambapps.pokemon.alakastats.domain.model.PokedexEntry
import com.tambapps.pokemon.alakastats.domain.model.PokedexItem
import com.tambapps.pokemon.alakastats.domain.model.PokedexMove
import com.tambapps.pokemon.alakastats.domain.model.PokedexSpecies
import com.tambapps.pokemon.alakastats.domain.model.PokedexType
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.ClearTextButton
import com.tambapps.pokemon.alakastats.ui.composables.searchKeyboardOptions
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.InterceptBack
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.service.MoveTypeImage
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

// a single letter would match about everything
private const val MIN_CHARS_TO_SEARCH = 2
private const val MAX_RESULTS = 8
private val HEADER_SEARCH_WIDTH = 320.dp

/** The sheet of an entry of the Pokédex, null when it doesn't have one: an item, a type, a form only taken in battle */
internal val PokedexEntry.sheetRoute: AppRoute?
    get() = when (this) {
        is PokedexSpecies -> if (isBattleOnly) null else AppRoute.PokedexPokemon(id)
        is PokedexMove -> AppRoute.PokedexMove(id)
        is PokedexAbility -> AppRoute.PokedexAbility(id)
        is PokedexItem, is PokedexType -> null
    }

/** The Pokémon, abilities and moves matching a query in English or French, the best matches first */
internal fun Pokedex.searchSheets(query: String): List<PokedexEntry> =
    if (query.trim().length < MIN_CHARS_TO_SEARCH) emptyList()
    else searchByName(query, MAX_RESULTS) { it.sheetRoute != null }

/**
 * The top of a sheet of the Pokédex: the back button, the title and the search of the whole Pokédex, to go from a sheet
 * to any other. On mobile, the search is a button, its field taking the place of the title once opened
 *
 * @param route the sheet shown, which isn't opened again when it's picked in the search
 */
@Composable
internal fun PokedexSheetHeader(title: String, route: AppRoute) {
    val navigator = LocalAppNavigator.current
    if (!LocalIsCompact.current) {
        // the title stays centered, the same room being given to both of its sides
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackIconButton(navigator) }
            HeaderTitle(title, Modifier.padding(horizontal = 16.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                PokedexSearchBar(Modifier.widthIn(max = HEADER_SEARCH_WIDTH).fillMaxWidth(), currentRoute = route)
            }
        }
        return
    }
    var isSearching by remember { mutableStateOf(false) }
    if (isSearching) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        val focusManager = LocalFocusManager.current
        // the focus is cleared first for the keyboard to close too: iOS has no button to close it
        val close = {
            focusManager.clearFocus()
            isSearching = false
        }
        // the back closes the search rather than the sheet
        InterceptBack(close)
        Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PokedexSearchBar(
                Modifier.weight(1f),
                currentRoute = route,
                focusRequester = focusRequester,
                onPicked = { isSearching = false },
            )
            IconButton(onClick = close) {
                Icon(painterResource(Res.drawable.close), contentDescription = "Close the search")
            }
        }
    } else {
        Box(Modifier.fillMaxWidth()) {
            BackIconButton(navigator, Modifier.align(Alignment.CenterStart))
            // clear of the buttons
            HeaderTitle(title, Modifier.align(Alignment.Center).padding(horizontal = 48.dp))
            IconButton(onClick = { isSearching = true }, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(painterResource(Res.drawable.search), contentDescription = "Search the Pokédex")
            }
        }
    }
}

@Composable
private fun HeaderTitle(title: String, modifier: Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/**
 * Searches the whole Pokédex at once, its Pokémon, abilities and moves, and opens the sheet of the one picked. Enter
 * opens the highlighted result, the first one unless the arrow keys moved it
 *
 * @param currentRoute the screen shown, which isn't opened again when it's picked
 * @param onPicked called once a result is picked
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PokedexSearchBar(
    modifier: Modifier = Modifier,
    currentRoute: AppRoute? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onPicked: () -> Unit = {},
) {
    val repository = koinInject<PokedexRepository>()
    val pokedex by produceState<Pokedex?>(null, repository) { value = repository.getPokedex().getOrNull() }
    val navigator = LocalAppNavigator.current
    val focusManager = LocalFocusManager.current
    val isCompact = LocalIsCompact.current

    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val results = remember(pokedex, query) { pokedex?.searchSheets(query).orEmpty() }
    var highlighted by remember(results) { mutableIntStateOf(0) }
    val isMenuShown = expanded && pokedex != null && query.trim().length >= MIN_CHARS_TO_SEARCH

    val open: (PokedexEntry) -> Unit = { entry ->
        // ready for the next search: going from a Pokémon to another keeps the screen
        query = ""
        expanded = false
        focusManager.clearFocus()
        onPicked()
        entry.sheetRoute?.takeIf { it != currentRoute }?.let(navigator::push)
    }
    // the keys move the highlight in the results, the text field keeping the focus
    val onKeyEvent: (KeyEvent) -> Boolean = handler@{ event ->
        if (!isMenuShown || event.type != KeyEventType.KeyDown) return@handler false
        when (event.key) {
            Key.Enter, Key.NumPadEnter -> { results.getOrNull(highlighted)?.let(open); true }
            Key.DirectionDown -> { highlighted = (highlighted + 1).coerceAtMost((results.size - 1).coerceAtLeast(0)); true }
            Key.DirectionUp -> { highlighted = (highlighted - 1).coerceAtLeast(0); true }
            // closes the results rather than the screen
            Key.Escape -> { expanded = false; true }
            else -> false
        }
    }

    ExposedDropdownMenuBox(expanded = isMenuShown, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                expanded = true
            },
            placeholder = { Text("Pokémon, ability, move...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = searchKeyboardOptions,
            keyboardActions = KeyboardActions(onSearch = {
                val result = results.getOrNull(highlighted)
                if (result != null) open(result) else focusManager.clearFocus()
            }),
            leadingIcon = { Icon(painterResource(Res.drawable.search), contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                { ClearTextButton(onClick = { query = "" }) }
            } else null,
            modifier = Modifier.fillMaxWidth()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent(onKeyEvent)
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = isMenuShown, onDismissRequest = { expanded = false }) {
            if (results.isEmpty()) {
                DropdownMenuItem(text = { Text("No result") }, onClick = {}, enabled = false)
            }
            results.forEachIndexed { index, entry ->
                // there are no arrow keys on a phone
                val isHighlighted = !isCompact && index == highlighted
                SearchResultItem(entry, isHighlighted) { open(entry) }
            }
        }
    }
}

/** A result: its image (a Pokémon's sprite, a move's type), its name, and what it is */
@Composable
private fun SearchResultItem(entry: PokedexEntry, isHighlighted: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                if (entry is PokedexSpecies) entry.displayName else entry.name.en,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                when (entry) {
                    is PokedexSpecies -> PokemonSprite(entry.pokemonName, Modifier.size(32.dp))
                    is PokedexMove -> MoveTypeImage(entry.type, Modifier.size(24.dp))
                    is PokedexAbility -> Icon(painterResource(Res.drawable.ability), contentDescription = null, Modifier.size(24.dp))
                    is PokedexItem, is PokedexType -> Unit
                }
            }
        },
        trailingIcon = {
            Text(
                when (entry) {
                    is PokedexSpecies -> "Pokémon"
                    is PokedexMove -> "Move"
                    is PokedexAbility -> "Ability"
                    is PokedexItem -> "Item"
                    is PokedexType -> "Type"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onClick,
        modifier = Modifier.background(if (isHighlighted) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent),
    )
}
