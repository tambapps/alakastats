package com.tambapps.pokemon.alakastats.infrastructure.repository

import arrow.core.Either
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.alakastats.domain.error.LoadPresetSetsError
import com.tambapps.pokemon.alakastats.domain.error.StorageError
import com.tambapps.pokemon.alakastats.domain.model.PresetSets
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.repository.TeamSetRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamSetEntity
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.MAX_STAT_POINTS_PER_STAT
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.evsToStatPoints
import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.extensions.getOrEmpty

class KStoreTeamSetRepository(
    private val store: KStore<List<TeamSetEntity>>,
) : TeamSetRepository {

    override suspend fun get(): Either<LoadPresetSetsError, PresetSets> = Either.catch {
        PresetSets(store.getOrEmpty().mapNotNull { it.set.toDomain(PokemonName(it.species)) })
    }.mapLeft { LoadPresetSetsError("Couldn't load the sets of the teams: ${it.message}", it) }

    override suspend fun addFrom(team: Teamlytics): Either<StorageError, Unit> = Either.catch {
        val teamId = team.id.toString()
        val sets = team.pokePaste.pokemons.map { TeamSetEntity(teamId, it.name.value, it.toPresetSetEntity(team.name)) }
        store.update { stored ->
            // the latest saved last
            stored.orEmpty().filter { old -> old.teamId != teamId && sets.none { it.hasSameSetAs(old) } } + sets
        }
        Unit
    }.mapLeft { StorageError("Couldn't save the sets of the team: ${it.message}", it) }
}

// same species and set, whatever its name (its team's)
private fun TeamSetEntity.hasSameSetAs(other: TeamSetEntity) =
    PokemonName(species).normalized == PokemonName(other.species).normalized && set.copy(name = "") == other.set.copy(name = "")

private fun Pokemon.toPresetSetEntity(name: String): PresetSetEntity {
    // a paste with EVs (some above the max stat points) has them converted, like when the calc is filled from a team
    val hasEvs = evs.any { it > MAX_STAT_POINTS_PER_STAT }
    fun statPoints(evs: Int) = (if (hasEvs) evsToStatPoints(evs) else evs).coerceIn(0, MAX_STAT_POINTS_PER_STAT)
    return PresetSetEntity(
        name = name,
        // the calc only proposes one neutral nature
        nature = (nature?.takeUnless { it.isNeutral } ?: Nature.SERIOUS).name,
        ability = ability?.value.orEmpty(),
        item = item?.value.orEmpty(),
        statPoints = PresetSetStatPointsEntity(
            hp = statPoints(evs.hp),
            atk = statPoints(evs.attack),
            def = statPoints(evs.defense),
            spa = statPoints(evs.specialAttack),
            spd = statPoints(evs.specialDefense),
            spe = statPoints(evs.speed),
        ),
        moves = moves.map { it.value },
    )
}
