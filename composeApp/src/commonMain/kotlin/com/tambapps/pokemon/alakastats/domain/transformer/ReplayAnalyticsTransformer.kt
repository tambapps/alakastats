package com.tambapps.pokemon.alakastats.domain.transformer

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.TeraType
import com.tambapps.pokemon.alakastats.domain.model.OpenTeamSheet
import com.tambapps.pokemon.alakastats.domain.model.OtsPokemon
import com.tambapps.pokemon.sd.replay.log.visitor.OtsPokemon as SdOtsPokemon
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.TeamPreviewPokemon
import com.tambapps.pokemon.alakastats.domain.model.MegaEvolution
import com.tambapps.pokemon.alakastats.domain.model.Terastallization
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ReplayAnalyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PlayerEntity
import com.tambapps.pokemon.alakastats.domain.model.RankedStanding
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.RankedStandingEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamPreviewEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamPreviewPokemonEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.OpenTeamSheetEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.OtsPokemonEntity
import com.tambapps.pokemon.alakastats.domain.model.BestOf
import com.tambapps.pokemon.alakastats.domain.model.GameEndReason
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.BestOfEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MegaEvolutionEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TerastallizationEntity

fun ReplayAnalytics.toEntity() = ReplayAnalyticsEntity(
    players = players.map { it.toEntity() },
    uploadTime = uploadTime,
    format = format,
    rating = rating,
    version = version,
    winner = winner?.value,
    url = url,
    reference = reference,
    nextBattleRef = nextBattleRef,
    notes = notes,
    bestOf = bestOf?.let { BestOfEntity(it.game, it.of, it.seriesRef) },
    turns = turns,
    pickCount = pickCount,
    endReason = endReason?.name,
)

fun ReplayAnalyticsEntity.toDomain() = ReplayAnalytics(
    players = players.map { it.toDomain() },
    uploadTime = uploadTime,
    format = format,
    rating = rating,
    version = version,
    winner = winner?.let(::UserName),
    url = url,
    reference = reference,
    nextBattleRef = nextBattleRef,
    notes = notes,
    bestOf = bestOf?.let { BestOf(it.game, it.of, it.seriesRef) },
    turns = turns,
    pickCount = pickCount,
    // ignores a reason a newer version of the app would know
    endReason = GameEndReason.entries.find { it.name == endReason },
)

fun Player.toEntity() = PlayerEntity(
    name = name.value,
    teamPreview = teamPreview.toEntity(),
    selection = selection.map { it.value },
    beforeElo = beforeElo,
    afterElo = afterElo,
    terastallization = terastallization?.toEntity(),
    megaEvolution = megaEvolution?.toEntity(),
    ots = ots?.toEntity(),
    movesUsage = movesUsage.entries.associate { (pName, usages) ->
        pName.value to usages.mapKeys { (key, _) -> key.value }
    },
    fainted = fainted.map { it.value },
    standingBefore = standingBefore?.toEntity(),
    standingAfter = standingAfter?.toEntity(),
    unseen = unseen.map { it.value },
)

fun RankedStanding.toEntity() = RankedStandingEntity(rank, level, rating, position)

fun RankedStandingEntity.toDomain() = RankedStanding(rank, level, rating, position)

fun PlayerEntity.toDomain() = Player(
    name = UserName(name),
    teamPreview = teamPreview.toDomain(),
    selection = selection.map { PokemonName(it) },
    beforeElo = beforeElo,
    afterElo = afterElo,
    terastallization = terastallization?.toDomain(),
    megaEvolution = megaEvolution?.toDomain(),
    ots = ots?.toDomain(),
    movesUsage = movesUsage.entries.associate { (pName, usages) ->
        PokemonName(pName) to usages.mapKeys { (key, _) ->
            MoveName(key)
        }
    },
    fainted = fainted.map(::PokemonName),
    standingBefore = standingBefore?.toDomain(),
    standingAfter = standingAfter?.toDomain(),
    unseen = unseen.map(::PokemonName),
)

fun TeamPreview.toEntity() = TeamPreviewEntity(
    pokemons = pokemons.map { it.toEntity() }
)

fun TeamPreviewEntity.toDomain() = TeamPreview(
    pokemons = pokemons.map { it.toDomain() }
)

fun TeamPreviewPokemon.toEntity() = TeamPreviewPokemonEntity(
    name = name.value,
    level = level
)

fun TeamPreviewPokemonEntity.toDomain() = TeamPreviewPokemon(
    name = PokemonName(name),
    level = level
)

fun OpenTeamSheet.toEntity() = OpenTeamSheetEntity(
    pokemons = pokemons.map { it.toEntity() }
)

fun OpenTeamSheetEntity.toDomain() = OpenTeamSheet(
    pokemons = pokemons.map { it.toDomain() }
)

fun OtsPokemon.toEntity() = OtsPokemonEntity(
    name = name.value,
    item = item.value,
    ability = ability.value,
    moves = moves.map { it.value },
    level = level,
    teraType = teraType?.name,
    nature = nature?.name
)

fun SdOtsPokemon.toEntity() = OtsPokemonEntity(
    name = name.value,
    item = item,
    ability = ability,
    moves = moves,
    level = level,
    teraType = teraType?.name,
    nature = nature?.name
)

fun OtsPokemonEntity.toDomain() = OtsPokemon(
    name = PokemonName(name),
    item = ItemName(item),
    ability = AbilityName(ability),
    moves = moves.map(::MoveName),
    level = level,
    teraType = teraType?.let(TeraType::valueOf),
    nature = nature?.let(Nature::valueOf)
)

fun Terastallization.toEntity() = TerastallizationEntity(
    pokemon = pokemon.value,
    type = type.name
)

fun TerastallizationEntity.toDomain() = Terastallization(
    pokemon = PokemonName(pokemon),
    type = TeraType.valueOf(type)
)

fun MegaEvolution.toEntity() = MegaEvolutionEntity(
    pokemon = pokemon.value,
    item = item.value
)

fun MegaEvolutionEntity.toDomain() = MegaEvolution(
    pokemon = PokemonName(pokemon),
    item = ItemName(item)
)
