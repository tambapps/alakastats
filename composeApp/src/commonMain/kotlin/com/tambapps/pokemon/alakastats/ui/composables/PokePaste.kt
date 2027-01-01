package com.tambapps.pokemon.alakastats.ui.composables

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.mega
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.PokemonData
import com.tambapps.pokemon.alakastats.domain.model.displayNameOf
import com.tambapps.pokemon.alakastats.domain.model.usesLegacySystem
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.service.ItemImage
import com.tambapps.pokemon.alakastats.ui.service.MoveSpecImages
import com.tambapps.pokemon.alakastats.ui.service.PokemonArtwork
import com.tambapps.pokemon.alakastats.ui.service.TeraTypeImage
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import com.tambapps.pokemon.alakastats.ui.viewmodels.PokepasteEditingViewModel
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.natureText
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import com.tambapps.pokemon.util.MegaUtils
import org.jetbrains.compose.resources.painterResource

@Composable
fun Pokepaste(
    pokePaste: PokePaste,
    format: Format,
    modifier: Modifier = Modifier,
    pokemonNotes: Map<Pokemon, String>? = null
) {
    val isCompact = LocalIsCompact.current
    if (isCompact) {
        VerticalPokepaste(pokePaste, format, modifier, pokemonNotes)
    } else {
        DesktopPokepaste(pokePaste, format, modifier, pokemonNotes)
    }
}

val verticalPokemonSpace = 32.dp

@Composable
fun VerticalPokepaste(
    pokePaste: PokePaste,
    format: Format,
    modifier: Modifier = Modifier,
    pokemonNotes: Map<Pokemon, String>? = null) {
    Column(modifier = modifier) {
        Spacer(Modifier.height(verticalPokemonSpace))
        for (pokemon in pokePaste.pokemons) {
            val notes = pokemonNotes?.get(pokemon)
            PokepastePokemon(pokePaste.isOts, pokemon, pokemonData = null, format, Modifier.fillMaxWidth(), notes)
            Spacer(Modifier.height(verticalPokemonSpace))
        }

    }
}

@Composable
private fun DesktopPokepaste(pokePaste: PokePaste, format: Format, modifier: Modifier, pokemonNotes: Map<Pokemon, String>? = null) {
    Column(modifier = modifier) {
        for (pokemonBlock in pokePaste.pokemons.chunked(3)) {
            DesktopPokemonRow(pokePaste.isOts, pokemonBlock, format, pokemonNotes)
        }
    }
}

@Composable
 fun DesktopPokemonRow(
    isOts: Boolean,
    pokemons: List<Pokemon>,
    format: Format,
    pokemonNotes: Map<Pokemon, String>?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = verticalPokemonSpace)
    ) {
        pokemons.forEachIndexed { index, pokemon ->
            if (index > 0) {
                Spacer(Modifier.width(16.dp))
            }
            val notes = pokemonNotes?.get(pokemon)
            PokepastePokemon(isOts, pokemon, pokemonData = null, format, Modifier.weight(1f), notes)
        }
    }
}
@Composable
fun PokemonStatsRow(pokemon: Pokemon, pokemonData: PokemonData?, format: Format, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = pokemon.name,
        transitionSpec = { (fadeIn() + slideInVertically { it }) togetherWith (fadeOut() + slideOutVertically { -it }) },
        modifier = modifier
    ) {
        StaticPokemonStatsRow(pokemon, pokemonData, format)
    }
}
@Composable
fun StaticPokemonStatsRow(pokemon: Pokemon, pokemonData: PokemonData?, format: Format, modifier: Modifier = Modifier) {
    Row(modifier=modifier) {
        for (stat in listOf(Stat.HP, Stat.ATTACK, Stat.DEFENSE, Stat.SPECIAL_ATTACK, Stat.SPECIAL_DEFENSE, Stat.SPEED)) {
            val statModifier = if (LocalIsCompact.current) Modifier.weight(1f) else Modifier.padding(horizontal = 4.dp)
            PokemonStatColumn(pokemon, stat, pokemon.ivs, pokemon.evs, pokemonData?.baseStatsOf(pokemon.name), format, statModifier)
        }
    }
}
@Composable
fun PokemonMoves(pokemon: Pokemon, modifier: Modifier = Modifier) {
    val pokedex = rememberPokedex()
    Column(modifier) {
        pokemon.moves.forEachIndexed { index, move ->
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconModifier = Modifier.size(32.dp)
                MoveSpecImages(move, iconModifier = iconModifier)
                Spacer(Modifier.width(8.dp))
                Text(pokedex.displayNameOf(move), textAlign = TextAlign.Start, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            }
            if (index < pokemon.moves.lastIndex) {
                Spacer(Modifier.height(8.dp))
            }
         }
    }
}

@Composable
private fun PokemonStatColumn(
    pokemon: Pokemon,
    stat: Stat,
    ivs: PokeStats,
    evs: PokeStats,
    baseStats: PokeStats?,
    format: Format,
    modifier: Modifier = Modifier) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val textColor = natureStatColor(pokemon.nature, stat)
        Text(stat.shortName, color = textColor, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        val usesLegacySystem = remember(evs) { format.usesLegacySystem(evs) }
        if (baseStats != null) {
            val stats = remember(baseStats) {
                PokeStats.compute(
                    baseStats = baseStats,
                    evs = pokemon.evs,
                    ivs = pokemon.ivs,
                    nature = pokemon.nature ?: Nature.QUIRKY,
                    level = pokemon.level,
                    legacySystem = usesLegacySystem
                )
            }
            StatText(stats[stat], textColor)
        } else {
            StatText(evs[stat], textColor)
            if (usesLegacySystem) {
                StatText(ivs[stat], textColor)
            }
        }
    }
}

internal val Stat.shortName get() = when(this) {
    Stat.ATTACK -> "Atk"
    Stat.DEFENSE -> "Def"
    Stat.SPECIAL_ATTACK -> "SpA"
    Stat.SPECIAL_DEFENSE -> "SpD"
    Stat.SPEED -> "Spe"
    Stat.HP -> "HP"
}

@Composable
internal fun natureStatColor(nature: Nature?, stat: Stat) = when {
    nature?.bonusStat == stat -> if (isDarkThemeEnabled()) Color(0xFFE57373) else Color.Red
    nature?.malusStat == stat -> if (isDarkThemeEnabled()) Color(0xFF64B5F6) else Color.Blue
    else -> Color.Unspecified
}

@Composable
private fun StatText(value: Int, textColor: Color) {
    Text(value.toString(), color = textColor, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun PokepastePokemon(
    isOts: Boolean,
    pokemon: Pokemon,
    pokemonData: PokemonData?,
    format: Format,
    modifier: Modifier = Modifier,
    notes: String? = null,
    onClick: (() -> Unit)? = null,
) = PokepastePokemon(
    isOts,
    pokemon,
    pokemonData,
    format,
    modifier,
    notes,
    onClick
) {
    if (!notes.isNullOrBlank()) {
        CollapsibleNotes(notes)
    }
}

private const val COLLAPSED_NOTES_MAX_LINES = 4

/** The notes of a Pokémon, folded when they are long so that its stats and moves stay in sight */
@Composable
private fun CollapsibleNotes(notes: String) {
    var expanded by remember { mutableStateOf(false) }
    var isLong by remember { mutableStateOf(false) }
    Text(
        notes,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_NOTES_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        // when expanded nothing overflows, but the button is still needed to fold the notes back
        onTextLayout = { isLong = it.hasVisualOverflow || it.lineCount > COLLAPSED_NOTES_MAX_LINES }
    )
    if (isLong) {
        // the offset aligns the button's text, rather than its padding, with the notes
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.offset(x = (-12).dp)) {
            Text(if (expanded) "Show less" else "Show more")
        }
    } else {
        Spacer(Modifier.height(16.dp))
    }
}

fun pokemonForm(
    pokemon: Pokemon,
    megaPokemon: PokemonName?,
    megaSelected: Boolean
    // using base because some pokepaste explicitly reference mega-pokemon but we also want to be able to see the base pokemon
) = if (megaPokemon != null) pokemon.copy(name = if (megaSelected) megaPokemon else pokemon.name.baseNormalized) else pokemon

@Composable
fun PokepastePokemon(
    isOts: Boolean,
    pokemon: Pokemon,
    pokemonData: PokemonData?,
    format: Format,
    modifier: Modifier = Modifier,
    notes: String? = null,
    onClick: (() -> Unit)? = null,
    notesComposer: @Composable ColumnScope.() -> Unit
) {
    val megaPokemon = MegaUtils.getMegaPokemon(pokemon.item)
    var megaSelected by remember { mutableStateOf(true) }
    PokepastePokemonCard(
        isOts = isOts,
        pokemon = remember(megaPokemon, megaSelected) { pokemonForm(pokemon, megaPokemon, megaSelected) },
        pokemonData = pokemonData,
        format = format,
        modifier = modifier,
        notes = notes,
        onClick = onClick,
        notesComposer = notesComposer,
        megaSwitch = if (megaPokemon != null) ({ MegaSwitch(megaSelected, onCheckedChange = { megaSelected = it }) })
        else null
    )
}

const val MEGA_SWITCH_SCALE = 1.2f

@Composable
fun MegaSwitch(
    megaSelected: Boolean,
    enabled: Boolean = true,
    // only drawn bigger, the switch then overflowing the space it takes
    scale: Float = MEGA_SWITCH_SCALE,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        megaSelected,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = Modifier.scale(scale).padding(horizontal = 8.dp),
        thumbContent = {
            Icon(
                painter = painterResource(Res.drawable.mega),
                contentDescription = "Mega"
            )

        }
    )
}

@Composable
fun BoxScope.artworkModifier(pokemonName: PokemonName, contentWidth: Dp) = Modifier.align(Alignment.BottomEnd)
    .height(if (LocalIsCompact.current) 175.dp else 200.dp)
    // to avoid artworks like basculegion's to take the whole width and make the moves difficult to read
    .widthIn(max = remember(contentWidth) { contentWidth * 0.75f })
    .offset(y = if (pokemonName.isMega) 32.dp else 16.dp)

@Composable
private fun PokepastePokemonCard(
    isOts: Boolean,
    pokemon: Pokemon,
    pokemonData: PokemonData?,
    format: Format,
    modifier: Modifier = Modifier,
    notes: String? = null,
    onClick: (() -> Unit)? = null,
    megaSwitch: (@Composable () -> Unit)? = null,
    notesComposer: @Composable ColumnScope.() -> Unit
) {
    PokemonCard(
        modifier = modifier,
        onClick=onClick,
        pokemonArtwork = { contentWidth, contentHeight ->
            Crossfade(
                targetState = pokemon.name,
                modifier = artworkModifier(pokemon.name, contentWidth),
            ) { name ->
                PokemonArtwork(name = name)
            }
        }
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
        ) {
            PokepastePokemonHeader(pokemon, format=format, megaSwitch=megaSwitch)
            Spacer(Modifier.height(16.dp))
            PokepastePokemonItemAndAbility(pokemon)
            Spacer(Modifier.height(16.dp))
            pokemon.nature?.takeIf { isOts }?.let { nature ->
                // its name, then its boosted stat in red and its lowered one in blue, as in the damage calc
                Text(natureText(nature), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
            }

            if (notes != null) {
                notesComposer.invoke(this)
            }
            if (!isOts) {
                PokemonStatsRow(pokemon, pokemonData, format, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
            PokemonMoves(pokemon)
        }
    }
}


@Composable
fun PokepastePokemonHeader(
    pokemon: Pokemon,
    megaSwitch: @Composable (() -> Unit)? = null,
    format: Format
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = pokemon.name.pretty,
            transitionSpec = { (fadeIn() + slideInVertically { it }) togetherWith (fadeOut() + slideOutVertically { -it }) },
            modifier = Modifier.weight(1f)
        ) { name ->
            Text(name, style = MaterialTheme.typography.headlineLarge)
        }
        if (format.allowedMechanics.contains(Mechanic.MEGA_EVOLUTION)) {
            megaSwitch?.invoke()
        }
        if (format.allowedMechanics.contains(Mechanic.TERASTALLIZATION)) {
            pokemon.teraType?.let { teraType ->
                TeraTypeImage(
                    teraType,
                    modifier = Modifier.size(if (LocalIsCompact.current) 50.dp else 60.dp)
                )
            }
        }
    }
}

@Composable
fun PokepastePokemonItemAndAbility(pokemon: Pokemon) {
    val pokedex = rememberPokedex()
    Row(verticalAlignment = Alignment.CenterVertically) {
        pokemon.item?.let { item ->
            ItemImage(
                item,
                modifier = Modifier.size(if (LocalIsCompact.current) 32.dp else 42.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        val item = pokemon.item?.let { pokedex.displayNameOf(it) } ?: "<no item>"
        val ability = pokemon.ability?.let { pokedex.displayNameOf(it) } ?: "<no ability>"
        Text("$item | $ability", style = MaterialTheme.typography.bodyLarge)
    }

}
@Composable
fun PokePasteInput(viewModel: PokepasteEditingViewModel) {
    Column {
        if (platform.type == PlatformType.Web) {
            Text(
                text = "Pokepaste",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pokepaste",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(16.dp))
                OutlinedButton(onClick = { viewModel.showPokepasteUrlDialog() }) {
                    Text("Load from URL")
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = viewModel.pokepaste,
            onValueChange = viewModel::updatePokepaste,
            placeholder = { Text("The pokepaste content (not the URL)") },
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
            minLines = 8,
            maxLines = 12,
            isError = viewModel.pokepasteError != null,
            supportingText = viewModel.pokepasteError?.let { error ->
                { Text(text = error) }
            }
        )

        if (viewModel.showPokePasteUrlDialog) {
            PokepasteUrlLoadDialog(viewModel)
        }
    }
}

@Composable
private fun PokepasteUrlLoadDialog(viewModel: PokepasteEditingViewModel) {
    val url = viewModel.pokePasteUrlInput
    val snackBar = LocalSnackBar.current
    val load = { viewModel.loadPokepasteFromUrl { snackBar.show(it, SnackBar.Severity.ERROR) } }
    AlertDialog(
        onDismissRequest = { viewModel.hidePokepasteUrlDialog() },
        title = { Text("Load from URL") },
        text = {
            Column {
                Text(
                    text = "Enter a PokePaste or VRPaste URL:",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = viewModel::updatePokepasteUrlInput,
                    label = { Text("URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = doneKeyboardOptions,
                    keyboardActions = doneKeyboardActions(
                        canConfirm = viewModel.isPokepasteUrlValid && !viewModel.isLoadingPokepasteUrl,
                        onConfirm = load
                    ),
                    enabled = !viewModel.isLoadingPokepasteUrl,
                    isError = (url.isNotBlank() && !viewModel.isPokepasteUrlValid) || viewModel.pokepasteUrlError != null,
                    supportingText = when {
                        viewModel.pokepasteUrlError != null -> { { Text(viewModel.pokepasteUrlError!!) } }
                        url.isNotBlank() && !viewModel.isPokepasteUrlValid -> { { Text("Please enter a valid URL starting with http:// or https://") } }
                        else -> null
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = load,
                enabled = viewModel.isPokepasteUrlValid && !viewModel.isLoadingPokepasteUrl
            ) {
                Text(if (viewModel.isLoadingPokepasteUrl) "Loading..." else "Load")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { viewModel.hidePokepasteUrlDialog() },
                enabled = !viewModel.isLoadingPokepasteUrl
            ) {
                Text("Cancel")
            }
        }
    )
}
