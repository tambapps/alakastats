@file:OptIn(ExperimentalMaterial3Api::class)

package com.tambapps.pokemon.alakastats.ui.screen.videoimport

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.movie
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.recorder.formatVideoTime
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.DropdownField
import com.tambapps.pokemon.alakastats.ui.composables.LazyColumnWithScrollbar
import com.tambapps.pokemon.alakastats.ui.composables.MyCard
import com.tambapps.pokemon.alakastats.ui.getFilePickerSettings
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

/** Sent once battles of a video are saved, for the screens showing their teams to load them again */
data class VideoBattlesSaved(val teamIds: Set<Uuid>)

private val BATTLE_LIST_WIDTH = 300.dp
private val MAX_MESSAGE_WIDTH = 480.dp
private const val WHAT_IS_READ = "A battle is read from its team preview to the menu shown after it. " +
    "Battles watched in spectator mode are read too."

/**
 * Reads the battles of a video of Pokémon Champions, to save them as manual replays of the teams they were played with
 *
 * @param teamId the team it was opened from, chosen among the teams looking as much like the one of a battle. Null when
 * opened from the navigation drawer
 */
@Composable
fun VideoImportScreen(teamId: Uuid?) {
    val session = koinInject<VideoImportSession>()
    val state by session.state.collectAsState()
    val navigator = LocalAppNavigator.current
    val snackBar = LocalSnackBar.current
    val resultEventBus = LocalResultEventBus.current
    val scope = rememberCoroutineScope()
    val isCompact = LocalIsCompact.current

    val pickVideo: () -> Unit = {
        scope.launch {
            val video = FileKit.openFilePicker(
                dialogSettings = getFilePickerSettings("Choose a video of battles"),
                type = FileKitType.File("mp4", "mov", "m4v"),
            )
            if (video != null) session.start(video, teamId)
        }
    }
    val save: (VideoImportState.Read) -> Unit = save@{ read ->
        // the user has to complete it first, rather than it being left out
        val incomplete = read.toSave.firstOrNull { it.missing != null }
        if (incomplete != null) {
            snackBar.show("${incomplete.title(read.battles.indexOf(incomplete))}: ${incomplete.missing}", SnackBar.Severity.ERROR)
            return@save
        }
        scope.launch {
            val result = session.save()
            if (result.teamIds.isNotEmpty()) resultEventBus.sendResult(VideoBattlesSaved(result.teamIds))
            if (result.errors.isNotEmpty()) {
                snackBar.show("Couldn't save: ${result.errors.joinToString()}", SnackBar.Severity.ERROR)
            } else {
                val already = if (result.alreadyThere > 0) ", ${result.alreadyThere} already in their team" else ""
                snackBar.show("${result.saved} ${plural(result.saved, "battle")} saved$already", SnackBar.Severity.SUCCESS)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import from a Video") },
                navigationIcon = {
                    // opened from the drawer, its menu button is there
                    if (teamId != null) BackIconButton(navigator) else Spacer(Modifier.width(if (isCompact) 48.dp else 64.dp))
                },
                actions = {
                    (state as? VideoImportState.Read)?.let { read ->
                        TextButton(onClick = session::clear) { Text("Other video") }
                        if (!isCompact) {
                            SaveButton(read, Modifier.padding(horizontal = 8.dp)) { save(read) }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val current = state
            when {
                !session.isAvailable -> Message("Battles can be imported from videos in the iOS and Mac apps only.")
                current is VideoImportState.Idle -> ChooseVideo(pickVideo)
                current is VideoImportState.Reading -> ReadingVideo(current, onCancel = session::cancel)
                current is VideoImportState.Failed -> Message("Couldn't read ${current.videoName}: ${current.message}") {
                    Button(onClick = pickVideo) { Text("Choose a video") }
                }
                current is VideoImportState.Read && current.battles.isEmpty() ->
                    Message("No battle was found in ${current.videoName}. $WHAT_IS_READ") {
                        Button(onClick = pickVideo) { Text("Choose another video") }
                    }
                current is VideoImportState.Read ->
                    if (isCompact) BattlesMobile(session, current) { save(current) }
                    else BattlesDesktop(session, current)
            }
        }
    }
}

private fun plural(count: Int, word: String) = if (count == 1) word else "${word}s"

@Composable
private fun SaveButton(read: VideoImportState.Read, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val count = read.toSave.size
    Button(onClick = onClick, enabled = count > 0, modifier = modifier) {
        Text(if (count > 0) "Save $count ${plural(count, "battle")}" else "Save")
    }
}

@Composable
private fun Message(text: String, action: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = MAX_MESSAGE_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(Res.drawable.movie), contentDescription = null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text(text, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
private fun ChooseVideo(pickVideo: () -> Unit) = Message(
    "Read the battles of a video of Pokémon Champions, played in French, into replays of your teams. $WHAT_IS_READ"
) {
    Button(onClick = pickVideo) { Text("Choose a video") }
}

@Composable
private fun ReadingVideo(state: VideoImportState.Reading, onCancel: () -> Unit) = Message(state.videoName) {
    val progress = state.progress
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                progress == null -> "Opening the video…"
                progress.fraction >= 0.999 -> "Finding the battles…"
                else -> "Reading the video: ${formatVideoTime(progress.seconds)} of ${formatVideoTime(progress.durationSeconds)}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        if (progress == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { progress.fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "About 3 minutes for 10 minutes of video. You can leave this screen: the reading goes on.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun BattleRow(
    session: VideoImportSession,
    index: Int,
    battle: ImportedVideoBattle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(battle.title(index), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(battle.times, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VideoBattleChips(battle, Modifier.padding(top = 4.dp))
        }
        Checkbox(
            checked = battle.checked,
            onCheckedChange = { session.setChecked(index, it) },
            // a battle can only be saved in a team
            enabled = !battle.saved && battle.replay != null,
        )
    }
}

@Composable
private fun TeamSelector(session: VideoImportSession, read: VideoImportState.Read, index: Int, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val battle = read.battles[index]
    DropdownField<TeamlyticsPreview?>(
        label = "Team",
        selected = battle.team,
        options = read.teams,
        optionText = { it?.name ?: "No team looks like it: choose one" },
        onSelect = { team -> if (team != null) scope.launch { session.setTeam(index, team.id) } },
        modifier = modifier,
    )
}

/** Which player the user is: nothing for a battle played, as it's the one who recorded it */
@Composable
private fun PlayerSelector(session: VideoImportSession, battle: ImportedVideoBattle, index: Int, modifier: Modifier = Modifier) {
    val otherSide = battle.battle.otherSide ?: return
    if (battle.saved) return
    val scope = rememberCoroutineScope()
    DropdownField(
        label = "You are",
        selected = false,
        options = listOf(false, true),
        optionText = { other ->
            if (other) otherSide.playerName ?: "The other player" else battle.battle.playerName ?: "This player"
        },
        onSelect = { other -> scope.launch { session.setPlayer(index, other) } },
        modifier = modifier,
    )
}

/** The species of the opponent's nicknames the battle doesn't tell, among the few it may be: nothing when all are known */
@Composable
private fun NicknameSelectors(session: VideoImportSession, battle: ImportedVideoBattle, index: Int, modifier: Modifier = Modifier) {
    val nicknames = battle.nicknamesToTell
    if (nicknames.isEmpty()) return
    val scope = rememberCoroutineScope()
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        nicknames.forEach { nickname ->
            DropdownField(
                label = "Opponent's \"${nickname.nickname}\"",
                selected = battle.nicknames[nickname.nickname],
                options = listOf(null) + battle.candidates(nickname),
                optionText = { id -> id?.let { PokemonName(it).pretty } ?: "Not known" },
                onSelect = { id -> scope.launch { session.setNickname(index, nickname.nickname, id) } },
                modifier = Modifier.width(240.dp),
            )
        }
    }
}

@Composable
private fun ReviewButton(battle: ImportedVideoBattle, index: Int, modifier: Modifier = Modifier) {
    val navigator = LocalAppNavigator.current
    OutlinedButton(
        onClick = { navigator.push(AppRoute.VideoImportBattle(index)) },
        enabled = battle.replay != null && !battle.saved,
        modifier = modifier,
    ) {
        Text("Review and correct")
    }
}

/** The battles on the left, the one selected on the right */
@Composable
private fun BattlesDesktop(session: VideoImportSession, read: VideoImportState.Read) {
    var selected by rememberSaveable(read.videoName) { mutableIntStateOf(0) }
    val index = selected.coerceIn(read.battles.indices)
    Row(Modifier.fillMaxSize()) {
        LazyColumnWithScrollbar(Modifier.width(BATTLE_LIST_WIDTH).fillMaxHeight()) {
            itemsIndexed(read.battles) { i, battle ->
                BattleRow(
                    session, i, battle,
                    modifier = if (i == index) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
                ) { selected = i }
                HorizontalDivider()
            }
        }
        VerticalDivider()
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val battle = read.battles[index]
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(battle.title(index), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                PlayerSelector(session, battle, index, Modifier.width(180.dp))
                TeamSelector(session, read, index, Modifier.width(280.dp))
                ReviewButton(battle, index)
            }
            NicknameSelectors(session, battle, index, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp))
            VideoBattleDetails(battle, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** A card by battle, opening its review */
@Composable
private fun BattlesMobile(session: VideoImportSession, read: VideoImportState.Read, onSave: () -> Unit) {
    val navigator = LocalAppNavigator.current
    Column(Modifier.fillMaxSize()) {
        LazyColumnWithScrollbar(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(read.battles) { index, battle ->
                MyCard {
                    BattleRow(session, index, battle) {
                        if (battle.replay != null && !battle.saved) navigator.push(AppRoute.VideoImportBattle(index))
                    }
                    PlayerSelector(session, battle, index, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
                    TeamSelector(session, read, index, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
                    NicknameSelectors(session, battle, index, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
                }
            }
        }
        SaveButton(read, Modifier.fillMaxWidth().padding(12.dp), onClick = onSave)
    }
}
