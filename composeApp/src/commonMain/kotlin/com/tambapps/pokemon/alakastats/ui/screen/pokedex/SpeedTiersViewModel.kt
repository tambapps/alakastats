package com.tambapps.pokemon.alakastats.ui.screen.pokedex

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import kotlinx.coroutines.launch
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.PokedexSpecies
import com.tambapps.pokemon.alakastats.domain.model.foldName
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository

/**
 * A column of the speed tiers: the base speed, or a level 50 speed of it. Any can be hidden, to learn only the others
 *
 * @property label its column's header
 * @property description what it is, for the legend
 */
internal enum class SpeedTierColumn(val label: String, val description: String) {
    BASE("Base", "The base speed"),
    MAX("Max", "All the stat points, a boosting nature"),
    NEUTRAL("Neu", "All the stat points, a neutral nature"),
    NO_STAT_POINTS("0 SP", "No stat points, a neutral nature"),
    MIN("Min", "No stat points, a lowering nature (Trick Room)"),
    SCARF_MAX("Scarf", "Max, with a Choice Scarf"),
    SCARF_NEUTRAL("Scarf Neu", "Neutral, with a Choice Scarf"),
    TAILWIND_MAX("Tailwind", "Max, under Tailwind"),
    ;

    fun valueOf(tier: SpeedTier): Int = valueOf(tier.baseSpeed, tier.stats)

    fun valueOf(baseSpeed: Int, stats: LevelFiftyStats): Int = when (this) {
        BASE -> baseSpeed
        MAX -> stats.max
        NEUTRAL -> stats.neutral
        NO_STAT_POINTS -> stats.noStatPoints
        MIN -> stats.min
        SCARF_MAX -> stats.max * 3 / 2
        SCARF_NEUTRAL -> stats.neutral * 3 / 2
        TAILWIND_MAX -> stats.max * 2
    }

    companion object {
        val DEFAULTS = listOf(BASE, MAX, NEUTRAL, MIN, SCARF_MAX)
    }
}

/**
 * The Pokémon of a base speed, and their level 50 speeds
 *
 * @property matchesQuery whether one of them matches the search
 */
internal data class SpeedTier(
    val baseSpeed: Int,
    val pokemons: List<PokedexSpecies>,
    val stats: LevelFiftyStats,
    val matchesQuery: Boolean,
)

/**
 * The speed tiers, a cheat sheet of the level 50 speeds: the Pokémon of the Pokédex grouped by base speed, fastest
 * first. In revision mode, the speeds are hidden until revealed one by one. The columns shown and whether the Megas are
 * listed are kept in the preferences, the revision mode isn't
 */
internal class SpeedTiersViewModel(
    private val pokedexRepository: PokedexRepository,
    private val preferences: AppPreferencesRepository,
) : ViewModel() {

    var query by mutableStateOf("")
    var columns by mutableStateOf(SpeedTierColumn.DEFAULTS)
        private set
    // listed by default, unlike in the Pokédex's list: a Mega has its own base speed
    var includeMegas by mutableStateOf(true)
        private set
    var revisionMode by mutableStateOf(false)
        private set
    // the speeds revealed in revision mode, by base speed and column
    var revealed by mutableStateOf(emptySet<Pair<Int, SpeedTierColumn>>())
        private set
    var isLoading by mutableStateOf(true)
        private set
    var loadingFailed by mutableStateOf(false)
        private set
    private var pokedex by mutableStateOf<Pokedex?>(null)

    val tiers: List<SpeedTier> by derivedStateOf {
        val pokedex = pokedex ?: return@derivedStateOf emptyList()
        val folded = foldName(query)
        pokedex.species.asSequence()
            .filter { !it.isBattleOnly && (includeMegas || !it.isMega) }
            .groupBy { it.baseStats.speed }
            .entries
            .sortedByDescending { it.key }
            .map { (baseSpeed, pokemons) ->
                SpeedTier(
                    baseSpeed = baseSpeed,
                    pokemons = pokemons.sortedBy { it.num },
                    stats = levelFiftyStats(pokemons.first().baseStats, Stat.SPEED),
                    matchesQuery = folded.isNotEmpty() && pokemons.any { it.matches(folded) },
                )
            }
    }

    /** The index of the first tier matching the search, null for none */
    val firstMatchIndex: Int? by derivedStateOf { tiers.indexOfFirst { it.matchesQuery }.takeIf { it >= 0 } }

    suspend fun load() {
        if (pokedex != null) return
        isLoading = true
        val saved = preferences.get()
        // a column a later version removed is ignored
        columns = saved.speedTiersColumns
            ?.let { names -> SpeedTierColumn.entries.filter { it.name in names } }
            ?.takeIf { it.isNotEmpty() }
            ?: SpeedTierColumn.DEFAULTS
        includeMegas = saved.speedTiersIncludeMegas
        pokedexRepository.getPokedex()
            .onRight { pokedex = it }
            .onLeft { loadingFailed = true }
        isLoading = false
    }

    fun toggleColumn(column: SpeedTierColumn) {
        columns = if (column in columns) {
            // at least one column is shown
            if (columns.size == 1) columns else columns - column
        } else {
            // in the order of the columns, whatever the order they were chosen in
            SpeedTierColumn.entries.filter { it in columns || it == column }
        }
        val names = columns.map { it.name }
        viewModelScope.launch { preferences.update { it.copy(speedTiersColumns = names) } }
    }

    fun toggleMegas() {
        includeMegas = !includeMegas
        val include = includeMegas
        viewModelScope.launch { preferences.update { it.copy(speedTiersIncludeMegas = include) } }
    }

    fun toggleRevisionMode() {
        revisionMode = !revisionMode
        revealed = emptySet()
    }

    // the base speed is a hint, never hidden: to do without, its column is removed
    fun isHidden(tier: SpeedTier, column: SpeedTierColumn) =
        revisionMode && column != SpeedTierColumn.BASE && (tier.baseSpeed to column) !in revealed

    fun toggleReveal(tier: SpeedTier, column: SpeedTierColumn) {
        if (!revisionMode || column == SpeedTierColumn.BASE) return
        val cell = tier.baseSpeed to column
        revealed = if (cell in revealed) revealed - cell else revealed + cell
    }

    /** Hides all the speeds again, to start the revision over */
    fun hideAll() {
        revealed = emptySet()
    }

    /** Whether the Pokémon's English or French name contains the search (ignoring the case and accents) */
    fun matchesQuery(pokemon: PokedexSpecies): Boolean {
        val folded = foldName(query)
        return folded.isNotEmpty() && pokemon.matches(folded)
    }

    private fun PokedexSpecies.matches(folded: String) = folded in foldName(name.en) || folded in foldName(name.fr)
}
