package com.tambapps.pokemon.alakastats.ui.screen.ladder

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.infrastructure.repository.METAROLL_URL
import com.tambapps.pokemon.alakastats.ui.composables.ClearTextButton
import com.tambapps.pokemon.alakastats.ui.composables.DropdownField
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.composables.ScrollToTopButton
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.service.LocalPokemonImageService
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

// the rows don't stretch on wide screens
private val MAX_CONTENT_WIDTH = 900.dp

private val RANK_WIDTH = 48.dp
private val RANK_CHANGE_WIDTH = 48.dp
private val RATING_WIDTH = 88.dp
private val GAMES_WIDTH = 64.dp
// the flags are 3:2 or wider: the image keeps their ratio inside
private val FLAG_WIDTH = 21.dp
private val FLAG_HEIGHT = 14.dp
private val RECORD_WIDTH = 96.dp
private val WIN_RATE_WIDTH = 72.dp

/**
 * The top trainers of Pokémon Champions' in-game ladders, from MetaRoll
 */
@Composable
fun LadderScreen() {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LadderList(listState)
        ScrollToTopButton(listState, Modifier.align(Alignment.BottomEnd))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LadderList(listState: LazyListState) {
    val viewModel = koinViewModel<LadderViewModel>()
    val isCompact = LocalIsCompact.current
    val contentModifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxWidth()
    val ladder = viewModel.ladder?.ladder
    val trainers = viewModel.shownTrainers
    LazyColumnWithScrollbar(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (isCompact) Modifier.safeContentPadding() else Modifier),
        state = listState,
        // room for the scroll to top button below the last trainer
        contentPadding = if (isCompact) PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 80.dp)
        else PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Ladder", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                LadderSubtitle(ladder)
                PoweredByMetaRoll()
            }
        }
        item { LadderControls(viewModel, contentModifier.padding(bottom = 12.dp)) }
        if (viewModel.cutoffs.isNotEmpty()) {
            item { CutoffsBanner(viewModel.cutoffs, contentModifier.padding(bottom = 12.dp)) }
        }
        viewModel.error?.let { error ->
            item { LadderError(error, hasLadder = ladder != null, onRetry = viewModel::retry, modifier = contentModifier) }
        }
        when {
            ladder == null -> if (viewModel.isFetching) item { LadderLoading(contentModifier) }
            trainers.isEmpty() -> item {
                Text(
                    "No trainer matches the filters",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = contentModifier.padding(vertical = 24.dp),
                )
            }
            else -> {
                if (!isCompact) {
                    // stays at the top while scrolling, for the columns to be known
                    stickyHeader(key = "header") { LadderHeaderRow(contentModifier) }
                }
                itemsIndexed(trainers, key = { _, trainer -> trainer.id }) { index, trainer ->
                    Column(contentModifier) {
                        if (isCompact) LadderTrainerRowMobile(trainer, ladder)
                        else LadderTrainerRowDesktop(trainer, ladder)
                        // between the last trainer shown within it and the first one shown below it, the filters
                        // possibly hiding the trainer at the cutoff
                        val next = trainers.getOrNull(index + 1)
                        if (trainer.rank <= CHAMPIONS_CUTOFF_RANK && next != null && next.rank > CHAMPIONS_CUTOFF_RANK) {
                            ChampionsCutoffLine()
                        } else {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

/** e.g. Doubles · Season M-9 · Updated 25 min ago */
@Composable
private fun LadderSubtitle(ladder: TrainerLadder?) {
    if (ladder == null) return
    val parts = listOfNotNull(
        "Pokémon Champions",
        ladder.season?.let { "Season $it" },
        "Updated ${timeAgo(ladder.capturedAt, Clock.System.now())}",
    )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** MetaRoll asks to be named as the source, with a link to its site */
@Composable
private fun PoweredByMetaRoll() {
    val linkColor = if (isDarkThemeEnabled()) Color(0xFF90CAF9) else Color(0xFF1565C0)
    Text(
        buildAnnotatedString {
            append("Powered by ")
            withLink(LinkAnnotation.Url(METAROLL_URL)) {
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append("metaroll.app")
                }
            }
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LadderControls(viewModel: LadderViewModel, modifier: Modifier) {
    val formatChips = @Composable {
        for (format in LadderFormat.entries) {
            FilterChip(
                selected = viewModel.format == format,
                onClick = { viewModel.selectFormat(format) },
                label = { Text(format.displayedName) },
            )
        }
    }
    val searchField = @Composable { fieldModifier: Modifier ->
        OutlinedTextField(
            value = viewModel.query,
            onValueChange = { viewModel.query = it },
            label = { Text("Trainer") },
            singleLine = true,
            trailingIcon = if (viewModel.query.isNotEmpty()) {
                { ClearTextButton(onClick = { viewModel.query = "" }) }
            } else null,
            modifier = fieldModifier,
        )
    }
    // the web app has no emoji font: it would draw boxes
    val withEmoji = LocalIsCompact.current && platform.type != PlatformType.Web
    val countryField = @Composable { fieldModifier: Modifier ->
        val countries = listOf<LadderCountry?>(null) + viewModel.countries
        DropdownField(
            label = "Country",
            selected = countries.find { it?.name == viewModel.country },
            options = countries,
            optionText = { country ->
                if (country == null) "All countries"
                else {
                    val emoji = if (withEmoji) country.iso?.let(::flagEmoji)?.let { "$it " }.orEmpty() else ""
                    "$emoji${country.name} (${country.trainers})"
                }
            },
            onSelect = { viewModel.country = it?.name },
            modifier = fieldModifier,
        )
    }
    if (LocalIsCompact.current) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { formatChips() }
            searchField(Modifier.fillMaxWidth())
            countryField(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            formatChips()
            searchField(Modifier.weight(1f))
            countryField(Modifier.weight(1f))
        }
    }
}

/**
 * The rating needed to be in the top 300, which MetaRoll calls the Champions rank cutoff. On desktop, the other
 * places' too
 */
@Composable
private fun CutoffsBanner(cutoffs: List<LadderCutoff>, modifier: Modifier) {
    val isCompact = LocalIsCompact.current
    val champions = cutoffs.find { it.rank == CHAMPIONS_CUTOFF_RANK }
    val others = if (isCompact) emptyList() else cutoffs.filter { it.rank != CHAMPIONS_CUTOFF_RANK }
    if (champions == null && others.isEmpty()) return
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (champions != null) {
                Column(Modifier.weight(1f)) {
                    Text("Champions cutoff (#${champions.rank})", style = MaterialTheme.typography.labelLarge)
                    Text(formatRating(champions.rating), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            for (cutoff in others) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("#${cutoff.rank}", style = MaterialTheme.typography.labelMedium)
                    Text(formatRating(cutoff.rating), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Below the trainers within the Champions rank cutoff */
@Composable
private fun ChampionsCutoffLine() {
    val color = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = color)
        Text(
            "Champions cutoff",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = color)
    }
}

@Composable
private fun LadderLoading(modifier: Modifier) {
    Box(modifier.padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/** @param hasLadder whether the one kept on the device is shown */
@Composable
private fun LadderError(error: String, hasLadder: Boolean, onRetry: () -> Unit, modifier: Modifier) {
    Row(modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (hasLadder) "$error. Showing the ladder downloaded before." else error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun LadderHeaderRow(modifier: Modifier) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(modifier) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderCell("Rank", Modifier.width(RANK_WIDTH), TextAlign.End)
                Box(Modifier.width(RANK_CHANGE_WIDTH))
                HeaderCell("Trainer", Modifier.weight(1f))
                HeaderCell("Country", Modifier.weight(0.6f))
                HeaderCell("Rating", Modifier.width(RATING_WIDTH), TextAlign.End)
                HeaderCell("Games", Modifier.width(GAMES_WIDTH), TextAlign.End)
                HeaderCell("W-L", Modifier.width(RECORD_WIDTH), TextAlign.End)
                HeaderCell("Win rate", Modifier.width(WIN_RATE_WIDTH), TextAlign.End)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier, textAlign: TextAlign = TextAlign.Start) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun LadderTrainerRowDesktop(trainer: LadderTrainer, ladder: TrainerLadder) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RankText(trainer, Modifier.width(RANK_WIDTH).padding(horizontal = 4.dp))
        RankChange(trainer, ladder, Modifier.width(RANK_CHANGE_WIDTH).padding(horizontal = 4.dp))
        CellText(trainer.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Row(Modifier.weight(0.6f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CountryFlag(trainer, Modifier.padding(end = 8.dp))
            Text(
                trainer.country.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CellText(formatRating(trainer.rating), Modifier.width(RATING_WIDTH), TextAlign.End, FontWeight.SemiBold)
        CellText("${trainer.games}", Modifier.width(GAMES_WIDTH), TextAlign.End)
        CellText(record(trainer), Modifier.width(RECORD_WIDTH), TextAlign.End)
        CellText(trainer.winRate?.let { "${formatTenths(it)}%" } ?: "-", Modifier.width(WIN_RATE_WIDTH), TextAlign.End)
    }
}

@Composable
private fun CellText(
    text: String,
    modifier: Modifier,
    textAlign: TextAlign = TextAlign.Start,
    fontWeight: FontWeight? = null,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/**
 * The rank on the left, the trainer and their record in the middle, the rating on the right
 */
@Composable
private fun LadderTrainerRowMobile(trainer: LadderTrainer, ladder: TrainerLadder) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(RANK_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
            RankText(trainer)
            RankChange(trainer, ladder)
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                trainer.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CountryFlag(trainer, Modifier.padding(end = 6.dp))
                Text(
                    listOfNotNull(
                        // the flag says it, except for the regions the game doesn't name
                        trainer.country.takeIf { trainer.countryIso == null },
                        if (trainer.games == 1) "1 game" else "${trainer.games} games",
                        record(trainer) + (trainer.winRate?.let { " (${formatTenths(it)}%)" } ?: ""),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(formatRating(trainer.rating), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Nothing for the regions the game doesn't name (Other) */
@Composable
private fun CountryFlag(trainer: LadderTrainer, modifier: Modifier = Modifier) {
    val iso = trainer.countryIso ?: return
    LocalPokemonImageService.current.FlagImage(
        countryIso = iso,
        contentDescription = trainer.country.orEmpty(),
        modifier = modifier.size(width = FLAG_WIDTH, height = FLAG_HEIGHT),
    )
}

@Composable
private fun RankText(trainer: LadderTrainer, modifier: Modifier = Modifier) {
    Text(
        "${trainer.rank}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}

/**
 * How many places the trainer won or lost since the previous reading: nothing without one, new for a trainer who
 * wasn't in it
 */
@Composable
private fun RankChange(trainer: LadderTrainer, ladder: TrainerLadder, modifier: Modifier = Modifier) {
    if (ladder.comparedTo == null) return
    val previous = trainer.previousRank
    val change = previous?.let { it - trainer.rank }
    val isDark = isDarkThemeEnabled()
    val (text, color) = when {
        change == null -> "new" to MaterialTheme.colorScheme.primary
        change > 0 -> "+$change" to (if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32))
        change < 0 -> "-${abs(change)}" to MaterialTheme.colorScheme.error
        else -> "=" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, style = MaterialTheme.typography.labelMedium, color = color, modifier = modifier)
}

private fun record(trainer: LadderTrainer) =
    if (trainer.draws > 0) "${trainer.wins}-${trainer.losses}-${trainer.draws}" else "${trainer.wins}-${trainer.losses}"

/** With its 3 decimals, as the game gives it, e.g. 2098.709 */
internal fun formatRating(rating: Double): String {
    val thousandths = (rating * 1000).roundToLong()
    return "${thousandths / 1000}.${(thousandths % 1000).toString().padStart(3, '0')}"
}

/** With at most one decimal, e.g. 80.9, 68 */
internal fun formatTenths(value: Double): String {
    val tenths = (value * 10).roundToLong()
    val decimal = tenths % 10
    return if (decimal == 0L) "${tenths / 10}" else "${tenths / 10}.$decimal"
}

/**
 * A country's flag as an emoji, its code in regional indicator symbols, null for a code that isn't a country's
 *
 * @param iso its ISO 3166-1 alpha-2 code, e.g. jp
 */
internal fun flagEmoji(iso: String): String? {
    val code = iso.lowercase()
    if (code.length != 2 || code.any { it !in 'a'..'z' }) return null
    return buildString {
        for (letter in code) {
            // outside the basic plane: a surrogate pair
            val codePoint = 0x1F1E6 + (letter - 'a') - 0x10000
            append((0xD800 + (codePoint shr 10)).toChar())
            append((0xDC00 + (codePoint and 0x3FF)).toChar())
        }
    }
}

/** e.g. 25 min ago */
internal fun timeAgo(instant: Instant, now: Instant): String {
    val elapsed = now - instant
    return when {
        elapsed.inWholeMinutes < 1 -> "just now"
        elapsed.inWholeHours < 1 -> "${elapsed.inWholeMinutes} min ago"
        elapsed.inWholeDays < 1 -> "${elapsed.inWholeHours} h ago"
        elapsed.inWholeDays == 1L -> "1 day ago"
        else -> "${elapsed.inWholeDays} days ago"
    }
}
