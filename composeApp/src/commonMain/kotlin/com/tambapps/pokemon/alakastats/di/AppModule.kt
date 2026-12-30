package com.tambapps.pokemon.alakastats.di

import androidx.compose.runtime.MutableState
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.FormatData
import com.tambapps.pokemon.alakastats.domain.repository.FormatDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.PresetSetRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamSetRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokemonBaseStatsRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokemonMovesRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.alakastats.domain.usecase.AddReplaysToTeamUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ConsultPokemonDetailUseCase
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import com.tambapps.pokemon.alakastats.ui.screen.home.HomeViewModel
import com.tambapps.pokemon.alakastats.ui.screen.editteam.EditTeamViewModel
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayLoaderViewModel
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayViewModel
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.VideoImportSession
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexPokemonListViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.SpeedTiersViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexMovesViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexMoveViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexAbilitiesViewModel
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexAbilityViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.QuizzesViewModel
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.NatureQuizSetupViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.NatureQuizViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.QuizDirection
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedStatQuizSetupViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedStatQuizViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsHomeSetupViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsMode
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsTeamSetupViewModel
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsViewModel
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.usecase.ConsultTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.quizzes.QuizzesTabViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.damagecalc.DamageCalcTabViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.TeamlyticsViewModel
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamOverviewUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamReplaysUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.EditTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageMatchupPlansUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageReplayFiltersUseCase
import com.tambapps.pokemon.alakastats.domain.usecase.ManageTeamlyticsListUseCase
import com.tambapps.pokemon.alakastats.infrastructure.repository.KStoreTeamlyticsRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.HttpFormatDataRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.HttpPresetSetRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.HybridFormatDataRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.HybridPresetSetRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.KStoreTeamSetRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalFormatDataRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPresetSetRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokemonBaseStatsRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.PokeApiPokemonMovesRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalStaticFormatDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.StaticFormatDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.FormatIndexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalFormatIndexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalStaticPokemonDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.StaticPokemonDataRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.KStorage
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createTeamlyticsKStorage
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createTeamlyticsPreviewKStorage
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createSyncStateKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createAppPreferencesKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createTeamSetsKStore
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClient
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.OAuthTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.cloud.drive.GoogleDriveCloudStorage
import com.tambapps.pokemon.alakastats.infrastructure.sync.KStoreSyncStateStore
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncingTeamlyticsRepository
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamWriteLock
import com.tambapps.pokemon.alakastats.ui.screen.cloudsync.CloudSyncViewModel
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsPreviewEntity
import com.tambapps.pokemon.alakastats.infrastructure.service.ReplayAnalyticsService
import com.tambapps.pokemon.alakastats.infrastructure.service.ShowdownReplayService
import com.tambapps.pokemon.alakastats.infrastructure.repository.KStoreShowdownReplayRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createShowdownReplayDayKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createShowdownReplayDaysKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createShowdownReplayFormatsKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.HttpShowdownBotRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createShowdownPlayerChecksKStore
import com.tambapps.pokemon.alakastats.domain.repository.ShowdownBotRepository
import com.tambapps.pokemon.alakastats.domain.repository.ShowdownReplayRepository
import com.tambapps.pokemon.alakastats.ui.screen.showdownreplays.ShowdownReplaysViewModel
import com.tambapps.pokemon.alakastats.ui.screen.ladder.LadderViewModel
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.MetaRollTrainerLadderRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createTrainerLadderKStore
import com.tambapps.pokemon.alakastats.domain.repository.ChampionsUsageRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.MetaRollChampionsUsageRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createPokemonUsageKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createUsageRankingKStore
import com.tambapps.pokemon.alakastats.ui.screen.championsusage.ChampionsUsageViewModel
import com.tambapps.pokemon.alakastats.ui.screen.championsusage.PokemonUsageViewModel
import com.tambapps.pokemon.alakastats.infrastructure.service.TeamlyticsSerializer
import com.tambapps.pokemon.alakastats.infrastructure.util.fetchErrorsAsExceptions
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.detail.PokemonDetailViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.detail.TeamPokemonStateState
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.detail.tabs.overview.PokemonDetailOverviewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.detail.tabs.speedscale.PokemonSpeedScaleViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.lead.LeadStatsViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.gameplan.MatchupPlansViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.gameplan.edit.MatchupPlanEditViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.opponent.MatchupsViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.usage.UsagesViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.overview.OverviewViewModel
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay.TeamReplayViewModel
import com.tambapps.pokemon.pokeapi.client.PokeApiGqlClient
import kotlinx.serialization.json.Json
import kotlin.uuid.Uuid
import org.koin.core.qualifier.named
import org.koin.dsl.module
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownRatingsClient
import com.tambapps.pokemon.alakastats.ui.screen.play.BattleReplaySaver
import com.tambapps.pokemon.alakastats.ui.screen.play.BattleCalcMemory
import com.tambapps.pokemon.alakastats.ui.screen.play.PlayBattleViewModel
import com.tambapps.pokemon.alakastats.ui.screen.play.PlayViewModel
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.HttpTimeout
import io.ktor.serialization.kotlinx.json.json
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind

val appModules = listOf(module {
    single { Json { ignoreUnknownKeys = true } }
    single<HttpClient> {
        HttpClient {
            fetchErrorsAsExceptions()
            install(ContentNegotiation) {
                json(get<Json>())
            }
            // so that a stalled request fails instead of blocking e.g. the cloud sync. The browser only supports the
            // request timeout
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
                requestTimeoutMillis = 60_000
            }
        }
    }
    single<PokepasteParser> { PokepasteParser() }
    single { AppPreferencesRepository(createAppPreferencesKStore()) }
    single<ReplayAnalyticsService> { ReplayAnalyticsService(get()) }
    singleOf(::ShowdownReplayService)
    singleOf(::AddReplaysToTeamUseCase)
    single<ShowdownReplayRepository> {
        KStoreShowdownReplayRepository(::createShowdownReplayDaysKStore, ::createShowdownReplayDayKStore, createShowdownReplayFormatsKStore())
    }
    single<ShowdownBotRepository> { HttpShowdownBotRepository(get(), createShowdownPlayerChecksKStore()) }
    single { PokeApiGqlClient(get()) }
    singleOf(::LocalPokemonBaseStatsRepository).bind(PokemonBaseStatsRepository::class)
    singleOf(::PokeApiPokemonMovesRepository).bind(PokemonMovesRepository::class)
    singleOf(::LocalPokedexRepository).bind(PokedexRepository::class)
    singleOf(::LocalStaticFormatDataRepository).bind(StaticFormatDataRepository::class)
    singleOf(::LocalFormatIndexRepository).bind(FormatIndexRepository::class)
    singleOf(::LocalStaticPokemonDataRepository).bind(StaticPokemonDataRepository::class)
    single<FormatDataRepository> {
        HybridFormatDataRepository(
            httpRepository = HttpFormatDataRepository(get(), get()),
            localRepository = LocalFormatDataRepository(get())
        )
    }
    single<PresetSetRepository> {
        HybridPresetSetRepository(
            httpRepository = HttpPresetSetRepository(get(), get()),
            localRepository = LocalPresetSetRepository(get())
        )
    }
    single<TeamSetRepository> { KStoreTeamSetRepository(createTeamSetsKStore()) }
    single<TrainerLadderRepository> {
        MetaRollTrainerLadderRepository(get(), get(), store = { format -> createTrainerLadderKStore(format.id) })
    }
    single<ChampionsUsageRepository> {
        MetaRollChampionsUsageRepository(get(), get(), rankingStore = ::createUsageRankingKStore, pokemonStore = ::createPokemonUsageKStore)
    }

    // need to name them as they have both the same signature after generic type erasure
    single<KStorage<Uuid, TeamlyticsEntity>>(named("teamsStorage")) { createTeamlyticsKStorage() }
    single<KStorage<Uuid, TeamlyticsPreviewEntity>>(named("previewsStorage")) { createTeamlyticsPreviewKStorage() }
    single { GoogleOAuthClient(get(), get()) }
    // shared by the app's saves and the sync
    single { TeamWriteLock() }
    single {
        // only bound on the platforms supporting the cloud sync
        val tokenProvider = getOrNull<OAuthTokenProvider>()
        TeamSyncService(
            cloudStorage = tokenProvider?.let { GoogleDriveCloudStorage(get(), it, get()) },
            tokenProvider = tokenProvider,
            teamsStorage = get(named("teamsStorage")),
            previewsStorage = get(named("previewsStorage")),
            stateStore = KStoreSyncStateStore(createSyncStateKStore()),
            pokepasteParser = get(),
            json = get(),
            writeLock = get(),
        )
    }
    single<TeamlyticsRepository> {
        SyncingTeamlyticsRepository(
            delegate = KStoreTeamlyticsRepository(
                teamsStorage = get(named("teamsStorage")),
                previewsStorage = get(named("previewsStorage")),
                pokepasteParser = get(),
                writeLock = get(),
            ),
            syncService = get(),
        )
    }

    singleOf(::EditTeamlyticsUseCase)
    singleOf(::ConsultPokemonDetailUseCase)
    singleOf(::ManageTeamlyticsListUseCase)
    singleOf(::ManageTeamlyticsUseCase)
    singleOf(::TeamlyticsSerializer)
    // reading a video goes on while the user goes elsewhere in the app. Only the iOS and Mac apps have a video recorder
    single { VideoImportSession(getOrNull(), get(), get(), get()) }

    // the file picker only exists on some platforms
    factory { HomeViewModel(get(), get(), get(), getOrNull()) }
    factoryOf(::CloudSyncViewModel)
    factoryOf(::EditTeamViewModel)
    factoryOf(::MatchupPlanEditViewModel)
    factoryOf(::QuizzesViewModel)
    factoryOf(::PokedexViewModel)
    factoryOf(::PokedexPokemonListViewModel)
    factoryOf(::PokedexMovesViewModel)
    factoryOf(::PokedexMoveViewModel)
    factoryOf(::PokedexAbilitiesViewModel)
    factoryOf(::PokedexAbilityViewModel)
    factoryOf(::SpeedTiersViewModel)
    factory { DamageCalcViewModel(get<PresetSetRepository>(), get<TeamSetRepository>()) }
    factoryOf(::NatureQuizSetupViewModel)
    factoryOf(::SpeedStatQuizSetupViewModel)
    factoryOf(::SpeedInteractionsHomeSetupViewModel)
    factoryOf(::ShowdownReplaysViewModel)
    // a battle goes on whatever the screen
    // no secure storage on the web, where the login isn't kept
    single { ShowdownClient(get(), getOrNull()) }
    singleOf(::ShowdownRatingsClient)
    factoryOf(::PlayViewModel)
    single { BattleReplaySaver(get(), get(), get(), get()) }
    // the spreads assumed for the opponents' Pokémon, kept from a game to the next of a best-of set
    single { BattleCalcMemory() }
    factory { (roomId: String) ->
        PlayBattleViewModel(roomId, get(), get(), get(), get<PresetSetRepository>(), get<TeamlyticsRepository>(), get(), get())
    }
    factory { LadderViewModel(get()) }
    factory { ChampionsUsageViewModel(get(), get()) }
    factory { (id: String) -> PokemonUsageViewModel(id, get(), get()) }

    factory { (natures: List<Nature>, direction: QuizDirection) ->
        NatureQuizViewModel(natures, direction)
    }

    factory { (format: Format, allowChoiceScarf: Boolean, useMaxStatPoints: Boolean, useSpeedBoostingNature: Boolean) ->
        SpeedStatQuizViewModel(format, allowChoiceScarf, useMaxStatPoints, useSpeedBoostingNature, get(), get())
    }

    factory { (mode: SpeedInteractionsMode) ->
        SpeedInteractionsViewModel(mode, get(), get(), get())
    }

    factory { (teamId: Uuid) ->
        SpeedInteractionsTeamSetupViewModel(teamId, get())
    }

    factory { (useCase: ConsultTeamlyticsUseCase) ->
        QuizzesTabViewModel(useCase)
    }

    factory { (useCase: ConsultTeamlyticsUseCase) ->
        DamageCalcTabViewModel(useCase, get())
    }

    factory { (teamId: Uuid) ->
        TeamlyticsViewModel(teamId, get(), get(), get(), get())
    }
    factory { (teamId: Uuid, replayReference: String?) ->
        ManualReplayLoaderViewModel(teamId, replayReference, get(), get())
    }
    factory { (team: Teamlytics, formatData: FormatData?) ->
        ManualReplayViewModel(team, formatData, get(), get())
    }
    factory { (teamId: Uuid, pokemonName: PokemonName) ->
        PokemonDetailViewModel(teamId, pokemonName, get())
    }
    factory { (useCase: ManageTeamOverviewUseCase) ->
        OverviewViewModel(useCase, get(), get())
    }
    factory { (state: TeamPokemonStateState.Loaded, megaSelectedState: MutableState<Boolean>) ->
        PokemonDetailOverviewModel(state.team, state.pokemon, state.megaPokemon, state.pokemonData, state.notes, state.usages, megaSelectedState)
    }
    factory { (state: TeamPokemonStateState.Loaded, megaSelectedState: MutableState<Boolean>) ->
        PokemonSpeedScaleViewModel(state.team, state.pokemon, state.megaPokemon, megaSelectedState.value, state.pokemonData, get(), get())
    }
    factory { (useCase: ManageTeamReplaysUseCase, formatData: FormatData?) ->
        TeamReplayViewModel(useCase, get(), formatData, get())
    }
    factory { (useCase: ManageReplayFiltersUseCase, formatData: FormatData?) ->
        LeadStatsViewModel(useCase, formatData)
    }
    factory { (useCase: ManageTeamReplaysUseCase, formatData: FormatData?) ->
        UsagesViewModel(useCase, formatData)
    }
    factory { (useCase: ManageReplayFiltersUseCase, formatData: FormatData?) ->
        MatchupsViewModel(useCase, formatData)
    }
    factory { (useCase: ManageMatchupPlansUseCase) ->
        MatchupPlansViewModel(useCase)
    }
})
