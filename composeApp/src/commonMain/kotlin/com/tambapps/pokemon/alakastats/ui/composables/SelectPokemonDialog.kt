package com.tambapps.pokemon.alakastats.ui.composables

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.close
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.foldName
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.domain.repository.StaticFormatDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.StaticPokemonDataRepository
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.service.availablePokemonNames
import com.tambapps.pokemon.alakastats.ui.service.imageName
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.pokepaste.parser.PokePasteParseException
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

private const val POKEPASTE_MAX_LINES = 10
private val DESKTOP_DIALOG_WIDTH = 520.dp
private val DESKTOP_DIALOG_HEIGHT = 640.dp

@Composable
fun SelectPokemonDialog(
    containsValidator: (PokemonName) -> Boolean,
    asLead: Boolean,
    onAdd: (PokemonFilter) -> Unit,
    onDismissRequest: () -> Unit,
    title: String,
    confirmButtonText: String,
    format: Format = Format.NONE,
) = SelectPokemonDialog(
    onSelect = { onAdd.invoke(PokemonFilter(it, asLead)) },
    onDismissRequest = onDismissRequest,
    title = title,
    confirmButtonText = confirmButtonText,
    containsValidator = containsValidator,
    format = format,
)

/**
 * A search of a Pokémon by its English or French name, its results listed under the text field: a Pokémon is selected
 * by a click on it. On desktop, the first result is highlighted, Up/Down move the highlight and Enter selects it,
 * without leaving the text field. On mobile, the dialog takes the whole screen for the results to be between the text
 * field and the keyboard
 *
 * @param confirmButtonText the text of the button importing a pokepaste
 * @param containsValidator whether a Pokémon was already selected: listed, but not selectable
 * @param allPokemons the Pokémon listed when the regulation's legal Pokémon aren't known
 * @param format the regulation whose legal Pokémon are listed, instead of [allPokemons] (e.g. the Megas that have no
 * entry in the sprites' mapping). [allPokemons] when they aren't known (e.g. no regulation)
 */
@Composable
fun SelectPokemonDialog(
    onSelect: (PokemonName) -> Unit,
    onDismissRequest: () -> Unit,
    title: String,
    confirmButtonText: String,
    containsValidator: (PokemonName) -> Boolean = { false },
    // the pokemons that can be selected, without a regulation's legal Pokémon
    allPokemons: List<PokemonName> = availablePokemonNames(),
    // if set, the text field is multiline and also accepts a pokepaste, whose first pokemon is selected
    onPokepasteSelect: ((Pokemon) -> Unit)? = null,
    // to replace the text field's default label
    label: String? = null,
    format: Format = Format.NONE,
) {
    var text by remember { mutableStateOf("") }
    val staticFormatDataRepository = koinInject<StaticFormatDataRepository>()
    val legalPokemons by produceState(emptyList<PokemonName>(), format) {
        value = staticFormatDataRepository.get(format).legalPokemons
    }
    // the forms only taken in battle (e.g. Morpeko-Hangry) aren't picked: a team can't have them
    val staticPokemonDataRepository = koinInject<StaticPokemonDataRepository>()
    val battleOnlyForms by produceState(emptyList<PokemonName>()) {
        value = staticPokemonDataRepository.get().battleOnlyForms
    }
    // for the French names (a Pokémon is searched by its English or French name), and the cosmetic forms
    val pokedexRepository = koinInject<PokedexRepository>()
    val pokedex by produceState<Pokedex?>(null) { value = pokedexRepository.getPokedex().getOrNull() }
    val selectablePokemons = remember(allPokemons, legalPokemons, battleOnlyForms, pokedex) {
        val cosmeticForms = pokedex?.species?.flatMap { it.cosmeticForms }.orEmpty()
        selectablePokemons(allPokemons, legalPokemons, battleOnlyForms, cosmeticForms)
    }
    // more than one line: a pokepaste
    val isPokepaste = onPokepasteSelect != null && text.trim().contains('\n')
    val frenchNames = remember(pokedex, selectablePokemons) {
        val loaded = pokedex ?: return@remember emptyMap()
        selectablePokemons.mapNotNull { name -> loaded.frenchNameOf(name)?.let { name to it } }.toMap()
    }
    val pokemons = remember(text, selectablePokemons, frenchNames) {
        if (isPokepaste) emptyList() else matchingPokemons(selectablePokemons, text, frenchNames::get)
    }
    val pokepasteParser = koinInject<PokepasteParser>()
    var error: String? by remember { mutableStateOf(null) }
    val isCompact = LocalIsCompact.current
    // the result Enter selects on desktop: the first one that can be, for each new search
    var highlighted by remember(pokemons) { mutableIntStateOf(firstSelectable(pokemons, containsValidator)) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(pokemons) { listState.scrollToItem(0) }
    LaunchedEffect(highlighted) { if (highlighted >= 0) listState.keepVisible(highlighted) }

    val select: (PokemonName) -> Unit = { pokemonName ->
        if (!containsValidator(pokemonName)) {
            onSelect(pokemonName)
            onDismissRequest()
        }
    }
    val importPokepaste: () -> Unit = {
        try {
            onPokepasteSelect?.invoke(pokepasteParser.parse(text).pokemons.first())
            onDismissRequest()
        } catch (e: PokePasteParseException) {
            error = "Invalid pokepaste: ${e.message}"
        }
    }
    // on desktop, the keys move the highlight in the results, the text field keeping the focus
    val onKeyEvent: (KeyEvent) -> Boolean = handler@{ event ->
        if (isCompact || isPokepaste || pokemons.isEmpty() || event.type != KeyEventType.KeyDown) return@handler false
        when (event.key) {
            // Shift+Enter is left to the multiline text field, for a pokepaste
            Key.Enter, Key.NumPadEnter -> if (event.isShiftPressed) false else {
                pokemons.getOrNull(highlighted)?.let(select)
                true
            }
            Key.DirectionDown -> { highlighted = (highlighted + 1).coerceAtMost(pokemons.lastIndex); true }
            Key.DirectionUp -> { highlighted = (highlighted - 1).coerceAtLeast(0); true }
            else -> false
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        // on mobile, the whole screen
        properties = DialogProperties(usePlatformDefaultWidth = !isCompact),
    ) {
        Surface(
            shape = if (isCompact) RoundedCornerShape(0.dp) else MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = if (isCompact) Modifier.fillMaxSize() else Modifier.widthIn(max = DESKTOP_DIALOG_WIDTH).heightIn(max = DESKTOP_DIALOG_HEIGHT),
        ) {
            Column(
                Modifier.then(if (isCompact) Modifier.safeDrawingPadding().imePadding() else Modifier)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissRequest) {
                        Icon(painterResource(Res.drawable.close), contentDescription = "Cancel")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onPreviewKeyEvent(onKeyEvent),
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    isError = error != null,
                    singleLine = onPokepasteSelect == null,
                    maxLines = if (onPokepasteSelect == null) 1 else POKEPASTE_MAX_LINES,
                    // a pokepaste is multiline, its return key has to make new lines. Otherwise, the keyboard's
                    // action selects the first result
                    keyboardOptions = if (onPokepasteSelect == null) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default,
                    keyboardActions = KeyboardActions(onSearch = { pokemons.getOrNull(highlighted)?.let(select) }),
                    supportingText = error?.let { ({ Text(it) }) },
                    label = {
                        Text(label ?: if (onPokepasteSelect == null) "Pokemon Name" else "Pokemon Name or Pokepaste")
                    },
                )
                Spacer(Modifier.height(8.dp))
                when {
                    isPokepaste -> Button(onClick = importPokepaste, modifier = Modifier.align(Alignment.End)) {
                        Text(confirmButtonText)
                    }
                    pokemons.isEmpty() -> Text(
                        "No Pokémon matches \"${text.trim()}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                    ) {
                        itemsIndexed(pokemons, key = { _, pokemon -> pokemon.value }) { index, pokemon ->
                            PokemonResult(
                                pokemon,
                                isHighlighted = !isCompact && index == highlighted,
                                alreadySelected = containsValidator(pokemon),
                                onClick = { select(pokemon) },
                            )
                        }
                    }
                }
                if (!isCompact) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onDismissRequest, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

/**
 * A result of the search: the Pokémon's sprite and English name (the app is in English, the French one only being
 * searched), and whether it was already selected
 */
@Composable
private fun PokemonResult(
    pokemon: PokemonName,
    isHighlighted: Boolean,
    alreadySelected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (isHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .clickable(enabled = !alreadySelected, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .alpha(if (alreadySelected) 0.4f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PokemonSprite(pokemon, Modifier.size(44.dp))
        Text(
            pokemon.pretty,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (alreadySelected) {
            Text(
                "Already selected",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Scrolls the list just enough for an item to be fully visible */
private suspend fun LazyListState.keepVisible(index: Int) {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return
    val first = visible.first().index
    val last = visible.last().index
    when {
        index <= first -> scrollToItem(index)
        index >= last -> scrollToItem((index - (last - first) + 1).coerceAtLeast(0))
    }
}

/**
 * The Pokémon the picker lists: a regulation's legal Pokémon when they're known, but its cosmetic forms (e.g.
 * Vivillon-Polar, the same Pokémon as Vivillon); else all of them. Never the forms only taken in battle
 */
internal fun selectablePokemons(
    allPokemons: List<PokemonName>,
    legalPokemons: List<PokemonName>,
    battleOnlyForms: List<PokemonName>,
    cosmeticForms: List<PokemonName>,
): List<PokemonName> =
    if (legalPokemons.isNotEmpty()) withoutForms(legalPokemons, battleOnlyForms + cosmeticForms)
    else withoutForms(allPokemons, battleOnlyForms)

/** The Pokémon but some forms (e.g. the forms only taken in battle), compared by their names without case and punctuation */
internal fun withoutForms(pokemons: List<PokemonName>, forms: List<PokemonName>): List<PokemonName> {
    if (forms.isEmpty()) return pokemons
    val excluded = forms.mapTo(HashSet()) { foldName(it.value) }
    return pokemons.filterNot { foldName(it.value) in excluded }
}

/** The index of the first Pokémon that can be selected (not already selected), -1 for none */
internal fun firstSelectable(pokemons: List<PokemonName>, alreadySelected: (PokemonName) -> Boolean): Int =
    pokemons.indexOfFirst { !alreadySelected(it) }

/**
 * The Pokémon whose English or French name matches the query, ignoring the case, accents and punctuation (e.g.
 * "dracaufeu" or "mr mime"), all of them for no query. The ones having a name or a word of their name starting with
 * the query (e.g. "rime" for Mr. Rime), else the ones whose name contains it: the most relevant first
 *
 * @param frenchName a Pokémon's French name, null when it isn't known (e.g. a Pokémon not in the Pokédex)
 */
internal fun matchingPokemons(
    pokemons: List<PokemonName>,
    query: String,
    frenchName: (PokemonName) -> String?,
): List<PokemonName> {
    val folded = foldName(query)
    if (folded.isEmpty()) return pokemons
    val names = pokemons.associateWith { listOfNotNull(it.value, frenchName(it)) }
    val starting = pokemons.filter { pokemon -> names.getValue(pokemon).any { startsWith(it, folded) } }
    if (starting.isNotEmpty()) return starting
    return pokemons.filter { pokemon -> names.getValue(pokemon).any { folded in foldName(it) } }
}

// whether a name, or one of its words (separated by anything but letters and digits), starts with a folded query
private fun startsWith(name: String, folded: String) =
    foldName(name).startsWith(folded)
        || name.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').any { foldName(it).startsWith(folded) }

/**
 * The French name of a Pokémon of the app, found by its name or, for a name of the damage calc's dex (e.g. Mega
 * Charizard X, Gourgeist-Average), by the name of its image, which follows the Pokédex's
 */
internal fun Pokedex.frenchNameOf(name: PokemonName): String? =
    (species(name) ?: species(PokemonName(name.imageName)))?.name?.fr
