package com.tambapps.pokemon.alakastats.domain.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.CachedTrainerLadder
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat

interface TrainerLadderRepository {

    /** The ladder last downloaded, kept on the device, null if it never was */
    suspend fun cached(format: LadderFormat): CachedTrainerLadder?

    /** Downloads the ladder, and keeps it on the device */
    suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, CachedTrainerLadder>
}
