package com.tambapps.pokemon.alakastats.recorder

import com.tambapps.pokemon.alakastats.recorder.BattleEvent.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

/**
 * Finds the battles watched in spectator mode, e.g. from the lobby of a private battle.
 *
 * The player the spectator chose is on the left, the messages calling the other one's Pokémon "ennemi" as in a battle
 * played. But neither team preview has names nor items, only sprites, and the selections aren't shown: they're told by
 * the icons on both edges of the screen, where the Pokémon on the field are lit. As any of the players may be the one who
 * matters, each battle is given from both sides, see [RecordedBattle.otherSide]
 *
 * A battle may be joined after its team preview, or left and joined again
 */
internal class SpectatedBattleAnalyzer(
    private val dex: RecorderDex,
    private val sprites: SpriteMatcher?,
    private val messages: BattleAnalyzer,
) {
    /**
     * @property previews the times of the frames of the team preview: none for a battle joined after it
     * @property after the frames that follow, where the lobby tells who won
     * @property joinedLate whether something of it wasn't watched
     */
    private class Segment(val start: Double) {
        val previews = mutableListOf<FrameText>()
        val frames = mutableListOf<FrameText>()
        var after = listOf<FrameText>()
        var end = start
        var joinedLate = false
    }

    /**
     * The team preview of a battle, maybe the one of another battle of the series
     *
     * @property swapped whether the players are on the other sides on it
     */
    private class Preview(val times: List<Double>, val swapped: Boolean = false)

    /** what the icons told on a frame, and the names on the HP bars then */
    private class Sample(val t: Double, val icons: Map<Side, SideIcons>, val names: Map<Side, Set<String>>)

    /** what was read of a player */
    private class PlayerReading(
        val name: String?,
        val preview: List<String?>,
        /** those only probably recognized */
        val unsure: Set<String>,
        val images: List<ByteArray>,
        val leads: List<String>,
        val revealed: List<RevealedPokemon>,
        val warnings: List<String>,
        val unknownNicknames: List<UnknownNickname>,
    )

    suspend fun analyze(frames: List<FrameText>, video: BattleVideo): List<RecordedBattle> {
        val segments = joined(segments(frames))
            // e.g. another stream shown for a moment, not a battle
            .filter { segment -> segment.previews.isNotEmpty() || segment.frames.count(::isBattle) >= MIN_JOINED_FRAMES }
        val names = segments.map(::playerNames)
        return segments.mapIndexed { index, segment ->
            battle(segment, names[index], previews(index, segments, names), video)
        }
    }

    // segmentation

    private fun segments(frames: List<FrameText>): List<Segment> {
        val segments = mutableListOf<Segment>()
        var current: Segment? = null
        var lastSeen = 0.0
        fun close() {
            // left before the battle started
            current?.takeIf { it.frames.isNotEmpty() }?.let(segments::add)
            current = null
        }
        for (frame in frames) {
            when {
                isPreview(frame) -> {
                    if (current?.frames?.any(::isBattle) == true) close()
                    val segment = current ?: Segment(frame.t).also { current = it }
                    segment.frames.clear()
                    segment.previews.add(frame)
                    segment.end = frame.t
                    lastSeen = frame.t
                }
                isBattle(frame) -> {
                    val segment = current ?: Segment(frame.t).also { current = it }
                    segment.frames.add(frame)
                    segment.end = frame.t
                    lastSeen = frame.t
                }
                // e.g. the result, or an animation without the battle's display
                isLobby(frame) || frame.t - lastSeen > MAX_SECONDS_WITHOUT_DISPLAY -> close()
                else -> current?.frames?.add(frame)
            }
        }
        close()
        segments.removeAll { segment -> segment.frames.none(::isBattle) }
        segments.forEachIndexed { index, segment ->
            segment.joinedLate = segment.previews.isEmpty()
            val limit = minOf(segment.end + SECONDS_AFTER, segments.getOrNull(index + 1)?.start ?: Double.MAX_VALUE)
            segment.after = frames.filter { it.t > segment.end && it.t < limit }
        }
        return segments
    }

    /** The parts of a battle left and joined again, e.g. after a network error, as one */
    private fun joined(segments: List<Segment>): List<Segment> {
        val joined = mutableListOf<Segment>()
        for (segment in segments) {
            val previous = joined.lastOrNull()
            if (previous == null || segment.previews.isNotEmpty() || !continues(previous, segment)) {
                joined.add(segment)
                continue
            }
            previous.frames.addAll(segment.frames)
            previous.after = segment.after
            previous.end = segment.end
            previous.joinedLate = true
        }
        return joined
    }

    private fun continues(first: Segment, second: Segment): Boolean {
        val names = playerNames(first)
        val (left, right) = playerNames(second)
        if (!sameName(names.first, left) || !sameName(names.second, right)) return false
        if (winner(first, names.first, names.second) != null || messages.endReason(first.frames) != null) return false
        // the total time left goes down
        val before = first.frames.mapNotNull(::totalTime).minOrNull() ?: return true
        val after = second.frames.mapNotNull(::totalTime).maxOrNull() ?: return true
        return after <= before + 2
    }

    /** "TEMPS TOTAL 14:41", the time being sometimes read apart: in seconds */
    private fun totalTime(frame: FrameText): Int? = frame.lines
        .filter { it.y > 0.9 && it.midX in 0.4..0.62 }
        .firstNotNullOfOrNull { TIME.find(it.text) }
        // sometimes read "12: 1 7"
        ?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].filter(Char::isDigit).toInt() }

    private fun sameName(a: String?, b: String?) = a != null && b != null && similarity(fold(a), fold(b)) >= 0.7

    /** The names of the players on the left and on the right */
    private fun playerNames(segment: Segment): Pair<String?, String?> = with(messages) {
        fun preview(midX: ClosedFloatingPointRange<Double>) = segment.previews.map { frame ->
            frame.lines.firstOrNull { it.midX in midX && it.y in 0.1..0.15 && it.w < 0.2 }?.text
        }.mode()
        // above the time left to each player
        fun battle(midX: ClosedFloatingPointRange<Double>) = segment.frames.filter(::isBattle).map { frame ->
            frame.lines.firstOrNull { it.midX in midX && it.y in 0.785..0.82 && !TIME.containsMatchIn(it.text) }?.text
        }.mode()?.trim { !it.isLetterOrDigit() }
        (preview(0.12..0.22) ?: battle(0.05..0.15)) to (preview(0.78..0.88) ?: battle(0.86..0.95))
    }

    /**
     * The team previews a battle may have, the best one first: its own, else, when it was joined after it, those of the
     * other battles between the same players, the closest first
     */
    private fun previews(index: Int, segments: List<Segment>, names: List<Pair<String?, String?>>): List<Preview> {
        fun times(segment: Segment) = segment.previews.map { it.t }.let { times ->
            listOf(times.size / 2, times.size / 4, times.size * 3 / 4).distinct().map(times::get)
        }
        if (segments[index].previews.isNotEmpty()) return listOf(Preview(times(segments[index])))
        val (left, right) = names[index]
        return segments.indices.filter { it != index && segments[it].previews.isNotEmpty() }
            .sortedBy { abs(it - index) }
            .mapNotNull { other ->
                val (otherLeft, otherRight) = names[other]
                when {
                    sameName(left, otherLeft) && sameName(right, otherRight) -> Preview(times(segments[other]))
                    sameName(left, otherRight) && sameName(right, otherLeft) -> Preview(times(segments[other]), swapped = true)
                    else -> null
                }
            }
    }

    // battle

    private suspend fun battle(
        segment: Segment,
        names: Pair<String?, String?>,
        previews: List<Preview>,
        video: BattleVideo,
    ): RecordedBattle {
        val (leftName, rightName) = names
        val hpBarNames = Side.entries.associateWith { hpBarNames(segment.frames, it) }
        val read = messages.events(segment.frames, leftName, hpBarNames)
        val samples = samples(segment, hpBarNames, video)

        // the team preview of another battle is only the one of this battle if it has the Pokémon seen in it
        val own = segment.previews.isNotEmpty()
        val preview = previews.firstOrNull { preview ->
            own || Side.entries.all { side ->
                val cells = previewCells(preview, side, video)
                val species = hpBarNames.getValue(side).values.mapNotNull { it.species?.id }
                val unsure = cells.count { it.match?.sure != true }
                species.count { id -> cells.none { it.match?.sure == true && messages.sameSpecies(it.match.speciesId, id) } } <= unsure
            }
        }

        val events = mutableListOf<BattleEvent>()
        val readings = Side.entries.associateWith { side ->
            val name = if (side == Side.PLAYER) leftName else rightName
            val cells = preview?.let { previewCells(it, side, video) } ?: iconCells(side, samples, video)
            val (reading, its) = player(segment, side, name, preview, cells, read, samples, hpBarNames.getValue(side), video)
            events.addAll(its)
            reading
        }
        events.addAll(read.filter { it.side == null })
        events.sortBy { it.seconds }

        val left = readings.getValue(Side.PLAYER)
        val right = readings.getValue(Side.OPPONENT)
        val winner = winner(segment, leftName, rightName)
        val shared = buildList {
            if (segment.joinedLate) add("the battle wasn't watched from its start to its end: what happened meanwhile isn't known")
            if (winner == null) add("winner not found")
        }
        val format = segment.previews.firstNotNullOfOrNull { frame ->
            frame.lines.firstOrNull { it.y < 0.07 && fold(it.text).startsWith("combat p") }?.text
        }
        fun battle(player: PlayerReading, opponent: PlayerReading, flipped: Boolean, otherSide: RecordedBattle?) = RecordedBattle(
            startSeconds = segment.start,
            endSeconds = segment.end,
            format = format,
            player = playerSide(player),
            opponent = OpponentSide(
                name = opponent.name,
                revealed = opponent.revealed,
                leads = opponent.leads,
                previewImages = opponent.images,
                preview = opponent.preview,
                unknownNicknames = opponent.unknownNicknames,
            ),
            winner = winner?.first?.let { if (flipped) it.other else it },
            winnerSource = winner?.second,
            events = if (flipped) events.map { it.copy(side = it.side?.other) } else events,
            warnings = shared + playerWarnings(player) + opponentWarnings(opponent),
            endReason = messages.endReason(segment.frames),
            spectated = true,
            otherSide = otherSide,
        )
        return battle(left, right, flipped = false, otherSide = battle(right, left, flipped = true, otherSide = null))
    }

    private val Side.other get() = if (this == Side.PLAYER) Side.OPPONENT else Side.PLAYER

    private fun playerSide(player: PlayerReading): PlayerSide {
        val picks = (player.leads + player.revealed.map { it.speciesId }).distinct()
        return PlayerSide(
            name = player.name,
            team = player.preview.filterNotNull().distinct().map { id ->
                // the preview doesn't show the items: only the one revealed in battle, when there's no doubt
                val item = player.revealed.firstOrNull { it.speciesId == id }?.itemIds?.singleOrNull()
                    ?.let { itemId -> dex.items.firstOrNull { it.id == itemId } }
                TeamMember(
                    speciesId = id, species = speciesName(id),
                    itemId = item?.id, item = item?.name,
                    picked = id in picks, lead = id in player.leads,
                )
            },
            picks = picks,
            leads = player.leads,
        )
    }

    private fun playerWarnings(player: PlayerReading) = player.warnings + buildList {
        val brought = player.revealed.size
        if (brought < 4) add("only $brought of the 4 Pokémon of ${player.name ?: "the player"} were seen: the others aren't shown to spectators")
        if (player.leads.size < 2) add("${player.leads.size} leads of ${player.name ?: "the player"} found instead of 2")
    }

    private fun opponentWarnings(opponent: PlayerReading) = opponent.warnings + buildList {
        messages.opponentLeadsWarning(opponent.leads)?.let(::add)
        for (id in opponent.unsure) add("$id only probably in the opponent's team preview: check it")
    }

    private fun speciesName(id: String) = dex.species.firstOrNull { it.id == id }?.name ?: id

    // names

    /**
     * The names on the HP bars of a side, at the bottom of the screen: they stay there while the players choose, so are
     * read many times. Those read the most, each one a species or a nickname
     */
    private fun hpBarNames(frames: List<FrameText>, side: Side): Map<String, BattleAnalyzer.Named> {
        val names = linkedMapOf<String, BattleAnalyzer.Named>()
        val counts = frames.filter(::isBattle).flatMap { hpBarLines(it, side) }.groupingBy { it }.eachCount()
        for ((name, _) in counts.entries.filter { it.value >= MIN_NAME_READS }.sortedByDescending { it.value }) {
            val named = messages.named(name)
            val known = names.keys.any { other ->
                similarity(other, name) >= 0.7 && (named.species == null || names.getValue(other).species == null)
            } || named.species != null && names.values.any { it.species?.id == named.species.id }
            if (!known && (named.species != null || named.nickname != null)) names[name] = named
        }
        return names
    }

    private fun hpBarLines(frame: FrameText, side: Side) = frame.lines
        .filter { it.y in 0.87..0.915 && if (side == Side.PLAYER) it.x < 0.3 else it.x in 0.62..0.95 }
        .map { line -> fold(line.text).trim { !it.isLetterOrDigit() } }
        .filter { text -> text.length >= 3 && text.any(Char::isLetter) }

    // icons

    /** What the icons tell every few seconds of the battle, on the frames showing the HP bars when there are some */
    private suspend fun samples(
        segment: Segment,
        hpBarNames: Map<Side, Map<String, BattleAnalyzer.Named>>,
        video: BattleVideo,
    ): List<Sample> = segment.frames.filter(::isBattle)
        .groupBy { (it.t / SAMPLE_SECONDS).toInt() }.values
        .mapNotNull { frames ->
            val names = { frame: FrameText ->
                Side.entries.associateWith { side ->
                    hpBarLines(frame, side).mapNotNullTo(mutableSetOf()) { line ->
                        hpBarNames.getValue(side).keys.maxByOrNull { similarity(it, line) }?.takeIf { similarity(it, line) >= 0.7 }
                    }.toSet()
                }
            }
            val frame = frames.maxBy { frame -> names(frame).values.sumOf { it.size } }
            val icons = Side.entries.associateWith { side ->
                video.pixels(frame.t, SideIcons.column(left = side == Side.PLAYER))?.let(SideIcons::read)
                    // at most 2 are on the field: otherwise it's the light of an animation
                    ?.takeIf { it.onField.size <= 2 }
                    ?: SideIcons(emptySet(), emptySet())
            }
            Sample(frame.t, icons, names(frame))
        }

    /** The places in the column of the Pokémon brought: those on the field at some time, or fainted before it was watched */
    private fun brought(samples: List<Sample>, side: Side): List<Int> {
        val fainted = fainted(samples, side)
        return (0 until 6).associateWith { index -> samples.count { index in it.icons.getValue(side).onField } }
            .filter { (index, count) -> count >= MIN_ON_FIELD || index in fainted }
            .entries.sortedByDescending { it.value }.take(4).map { it.key }
    }

    /** Those whose badge is there at the end: a fainted Pokémon stays so, a badge seen now and then is something else */
    private fun fainted(samples: List<Sample>, side: Side): Set<Int> {
        val last = samples.takeLast(5)
        return (0 until 6).filter { index ->
            last.size >= 3 && last.count { index in it.icons.getValue(side).fainted } >= last.size - 1
        }.toSet()
    }

    /**
     * The place in the column of each Pokémon named on the HP bars: its icon is lit when its name is there, and not
     * otherwise. Those always on the field together can't be told apart so
     */
    private fun placesByName(names: Set<String>, samples: List<Sample>, side: Side, taken: Map<String, Int>): Map<String, Int> {
        val usable = samples.filter { sample ->
            sample.names.getValue(side).isNotEmpty() &&
                sample.names.getValue(side).size == sample.icons.getValue(side).onField.size
        }
        fun score(name: String, index: Int): Double {
            val both = usable.count { name in it.names.getValue(side) && index in it.icons.getValue(side).onField }
            val either = usable.count { name in it.names.getValue(side) || index in it.icons.getValue(side).onField }
            return if (either == 0) 0.0 else both.toDouble() / either
        }
        val places = taken.toMutableMap()
        do {
            val before = places.size
            for (name in names - places.keys) {
                val scores = (0 until 6).filter { it !in places.values }.map { it to score(name, it) }.sortedByDescending { it.second }
                val (index, best) = scores.firstOrNull() ?: continue
                val next = scores.getOrNull(1)?.second ?: 0.0
                if (best >= 0.6 && best - next >= 0.15) places[name] = index
            }
        } while (places.size > before)
        return places
    }

    /**
     * The places of the nicknames never read on the HP bars, e.g. of a Pokémon that fainted while the battle wasn't
     * watched: the only icon lit just after it's sent out, but those of the Pokémon whose place is known
     */
    private fun sentOutPlaces(
        events: List<BattleEvent>,
        places: Map<String, Int>,
        hpBarNames: Map<String, BattleAnalyzer.Named>,
        samples: List<Sample>,
        side: Side,
    ): Map<String, Int> {
        val known = hpBarNames.values.mapNotNull { it.nickname }
        return events.filter { it.kind == Kind.SWITCH_IN && it.nickname != null && it.nickname !in known }.mapNotNull { e ->
            val lit = samples.filter { it.t > e.seconds && it.t < e.seconds + 2 * SAMPLE_SECONDS }
                .flatMap { it.icons.getValue(side).onField }.toSet() - places.values.toSet()
            lit.singleOrNull()?.let { e.nickname!! to it }
        }.toMap()
    }

    // sprites

    private fun previewBox(left: Boolean, index: Int) =
        Box(if (left) PREVIEW_LEFT else PREVIEW_RIGHT, PREVIEW_TOP + index * PREVIEW_STEP, SPRITE_WIDTH, SPRITE_HEIGHT)

    private val cells = mutableMapOf<Pair<Double, Boolean>, List<BattleAnalyzer.OpponentCell>>()

    /** The 6 Pokémon of a team preview, those not recognized for sure on a frame being looked for on others */
    private suspend fun previewCells(preview: Preview, side: Side, video: BattleVideo): List<BattleAnalyzer.OpponentCell> {
        val left = (side == Side.PLAYER) != preview.swapped
        return cells.getOrPut(preview.times.first() to left) {
            var best = List(6) { BattleAnalyzer.OpponentCell(null, null) }
            for (t in preview.times) {
                if (best.all { it.match?.sure == true }) break
                val read = matched(best.indices.map { index ->
                    if (best[index].match?.sure == true) null else video.pixels(t, previewBox(left, index))
                }, best.indices.map { index ->
                    if (best[index].match?.sure == true) null else video.pixels(t, TypeIcons.box(previewBox(left, index)))
                })
                best = best.zip(read) { a, b ->
                    // a sure one first: the margins of the shapes and those of the colors don't compare
                    val better = b.match?.sure == true || (b.match?.margin ?: 0.0) > (a.match?.margin ?: 0.0)
                    if (a.match?.sure != true && better || a.pixels == null) b else a
                }
            }
            best
        }
    }

    /**
     * The Pokémon of a battle whose team preview wasn't seen, from their icons, smaller sprites: only those on the field at
     * some time, the others being greyed
     */
    private suspend fun iconCells(side: Side, samples: List<Sample>, video: BattleVideo): List<BattleAnalyzer.OpponentCell> {
        val width = SPRITE_WIDTH * ICON_SCALE
        val height = SPRITE_HEIGHT * ICON_SCALE
        return (0 until 6).map { index ->
            val times = samples.filter { index in it.icons.getValue(side).onField }.map { it.t }
            if (times.size < MIN_ON_FIELD) return@map BattleAnalyzer.OpponentCell(null, null)
            val box = Box(
                x = SideIcons.x(left = side == Side.PLAYER) - SPRITE_CENTER_X * width,
                y = SideIcons.y(index) - SPRITE_CENTER_Y * height,
                w = width, h = height,
            )
            // the first ones: once it mega evolved, its icon is its Mega's
            matched(times.take(3).map { video.pixels(it, box) }).maxBy { it.match?.margin ?: 0.0 }
        }
    }

    /** @param types the icons of the types of each one, on a team preview */
    private suspend fun matched(pixels: List<Pixels?>, types: List<Pixels?> = emptyList()) = coroutineScope {
        pixels.mapIndexed { index, cell ->
            async(Dispatchers.Default) {
                val match = if (cell == null || sprites == null) null else messages.recognized(cell, types.getOrNull(index), sprites)
                BattleAnalyzer.OpponentCell(cell, match)
            }
        }.awaitAll()
    }

    // player

    /** What was read of the player of the side, and the events of their Pokémon, whose nicknames are replaced by species */
    private suspend fun player(
        segment: Segment,
        side: Side,
        name: String?,
        preview: Preview?,
        cells: List<BattleAnalyzer.OpponentCell>,
        read: List<BattleEvent>,
        samples: List<Sample>,
        hpBarNames: Map<String, BattleAnalyzer.Named>,
        video: BattleVideo,
    ): Pair<PlayerReading, List<BattleEvent>> {
        val warnings = mutableListOf<String>()
        val own = read.filter { it.side == side }
        val named = (own.mapNotNull { it.speciesId } + hpBarNames.values.mapNotNull { it.species?.id }).distinct()

        // where each Pokémon is in the column
        val recognized = hpBarNames.mapNotNull { (key, it) ->
            val id = it.species?.id ?: return@mapNotNull null
            val index = cells.indexOfFirst { cell -> cell.match?.sure == true && messages.sameSpecies(cell.match.speciesId, id) }
            if (index < 0) null else key to index
        }.toMap()
        val places = placesByName(hpBarNames.keys, samples, side, recognized)

        // the species of the nicknames: their Mega, else their place, else the only one left
        val sure = messages.nicknamesForSure(own, side)
        val byPlace = places.mapNotNull { (key, index) ->
            val nickname = hpBarNames.getValue(key).nickname ?: return@mapNotNull null
            val match = cells[index].match ?: return@mapNotNull null
            if (nickname in sure || !match.sure && !fits(match.speciesId, own.filter { it.nickname == nickname })) null
            else nickname to match.speciesId
        }.toMap() + sentOutPlaces(own, places, hpBarNames, samples, side).mapNotNull { (nickname, index) ->
            cells[index].match?.takeIf { it.sure && nickname !in sure }?.let { nickname to it.speciesId }
        }
        val nicknames = sure + byPlace.filterValues { id -> named.none { messages.sameSpecies(it, id) } }

        // a Pokémon told by the battle is the one of its place, whatever its sprite looks like, e.g. a shiny one's
        val told = cells.mapIndexed { index, cell ->
            val key = places.entries.firstOrNull { it.value == index }?.key
            val id = key?.let { hpBarNames.getValue(it) }?.let { it.species?.id ?: nicknames[it.nickname] }
            if (id == null || cell.match?.sure == true) cell
            else BattleAnalyzer.OpponentCell(cell.pixels, SpriteMatch(cell.match?.speciesId?.takeIf { messages.sameSpecies(it, id) } ?: id, 0.0, Double.MAX_VALUE))
        }
        val firstPreview = messages.opponentPreview(told, named + nicknames.values, mutableListOf())
        val allNicknames = nicknames + messages.nicknamesByElimination(
            own.filter { it.nickname !in nicknames }, firstPreview, named + nicknames.values, side,
        )
        val owner = name ?: if (side == Side.PLAYER) "the left player" else "the right player"
        val species = messages.opponentPreview(told, named + allNicknames.values, if (preview != null) warnings else mutableListOf(), owner)
        val unknown = (own.mapNotNull { it.nickname } + hpBarNames.values.mapNotNull { it.nickname }).distinct()
            .filter { it !in allNicknames }
            .associateWith { "the species of the Pokémon of $owner named \"$it\" wasn't found" }
        warnings.addAll(unknown.values)

        // the form of the sprite when the name doesn't tell it, e.g. of a female Indeedee
        fun form(id: String) = species.firstOrNull { it != null && it.startsWith("$id-") } ?: id
        val events = own.map { e -> (e.speciesId ?: e.nickname?.let { allNicknames[it] })?.let { e.copy(speciesId = form(it)) } ?: e }

        val sentOut = messages.sentOutFirst(events, side).distinct()
        val leads = when {
            // those sent out first weren't seen, but are still there at the first turn
            segment.previews.isEmpty() -> firstTurn(segment, side, read, hpBarNames).mapNotNull { named ->
                (named.species?.id ?: allNicknames[named.nickname])?.let(::form)
            }.takeIf { it.size == 2 }.orEmpty()
            sentOut.size == 2 -> sentOut
            // e.g. one whose nickname wasn't told
            else -> samples.take(3).map { it.icons.getValue(side).onField }.firstOrNull { it.size == 2 }
                ?.mapNotNull { species[it] }?.takeIf { it.size > sentOut.size } ?: sentOut
        }
        val fainted = fainted(samples, side).mapNotNull { species[it] }
        val seen = linkedMapOf<String, Double>()
        for (id in leads) seen[id] = segment.start
        for (e in events) e.speciesId?.let { seen.getOrPut(it) { e.seconds } }
        for (it in hpBarNames.values) (it.species?.id ?: allNicknames[it.nickname])?.let { id -> seen.getOrPut(form(id)) { segment.start } }
        for (index in brought(samples, side)) {
            val id = species[index]
            if (id != null) {
                seen.getOrPut(id) { samples.firstOrNull { index in it.icons.getValue(side).onField }?.t ?: segment.start }
            } else if (preview != null) {
                warnings.add("the ${index + 1}th Pokémon of $owner was brought, but isn't recognized")
            }
        }
        if (seen.size > 4) warnings.add("${seen.size} Pokémon of $owner seen, more than 4: some are misread")

        val revealed = seen.entries.sortedBy { it.value }.map { (id, seconds) ->
            val its = events.filter { it.speciesId == id }
            RevealedPokemon(
                speciesId = id,
                species = speciesName(id),
                firstSeenSeconds = seconds,
                abilityIds = its.filter { it.kind == Kind.ABILITY }.mapNotNull { it.detail }.distinct(),
                itemIds = its.filter { it.kind == Kind.ITEM }.mapNotNull { it.detail }.distinct(),
                megaEvolved = its.any { it.kind == Kind.MEGA },
                fainted = its.any { it.kind == Kind.FAINT } || id in fainted,
            )
        }
        val images = if (preview == null) emptyList() else {
            val left = (side == Side.PLAYER) != preview.swapped
            (0 until 6).mapNotNull { index ->
                video.cropPng(preview.times.first(), previewBox(left, index).copy(w = CELL_WIDTH))
            }
        }
        val unsure = told.indices.filter { index ->
            val match = told[index].match
            match != null && !match.sure && species[index] == match.speciesId && match.speciesId !in seen
        }.mapNotNull { species[it] }.toSet()
        val unknownNicknames = messages.unknownNicknames(unknown, events, species, named + allNicknames.values, leads, side)
        return PlayerReading(name, species, unsure, images, leads, revealed, warnings.distinct(), unknownNicknames) to events
    }

    /** The Pokémon on the HP bars of the first turn of a battle, before anything happens: none when it was joined later */
    private fun firstTurn(
        segment: Segment,
        side: Side,
        events: List<BattleEvent>,
        hpBarNames: Map<String, BattleAnalyzer.Named>,
    ): List<BattleAnalyzer.Named> {
        val firstEvent = events.firstOrNull { it.side != null }?.seconds ?: segment.end
        return segment.frames.takeWhile { it.t < firstEvent }
            .filter { frame -> frame.lines.any { it.x > 0.85 && it.y < 0.1 && FIRST_TURN.containsMatchIn(fold(it.text)) } }
            .map { frame ->
                hpBarLines(frame, side).mapNotNull { line ->
                    hpBarNames.keys.maxByOrNull { similarity(it, line) }?.takeIf { similarity(it, line) >= 0.7 }
                }.distinct()
            }
            .filter { it.size == 2 }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            .map(hpBarNames::getValue)
    }

    /** Whether the species can do all that was seen of a Pokémon, something of it having been seen */
    private fun fits(id: String, events: List<BattleEvent>): Boolean {
        val moves = events.filter { it.kind == Kind.MOVE }.mapNotNull { it.detail }
        val abilities = events.filter { it.kind == Kind.ABILITY }.mapNotNull { it.detail }
        return (moves.isNotEmpty() || abilities.isNotEmpty()) &&
            dex.learnsets[id]?.containsAll(moves) ?: true && dex.speciesAbilities[id]?.containsAll(abilities) ?: true
    }

    // result

    /**
     * "Hera a gagné !" or "Hera a perdu !", else VICTOIRE and DÉFAITE on the sides of the players, else the message of the
     * lobby: "Hera a vaincu Noslen."
     */
    private fun winner(segment: Segment, leftName: String?, rightName: String?): Pair<Side, String>? {
        fun side(name: String): Side? {
            val bare = BattleAnalyzer.withoutArticle(name)
            fun matches(player: String?) = player != null && similarity(fold(player), bare) > 0.7
            return when {
                matches(leftName) == matches(rightName) -> null
                matches(leftName) -> Side.PLAYER
                else -> Side.OPPONENT
            }
        }
        for (frame in segment.frames.asReversed()) for (line in frame.lines) {
            WON.matchEntire(fold(line.text))?.let { side(it.groupValues[1]) }?.let { return it to "message: ${line.text}" }
        }
        val events = segment.frames.takeLast(LAST_FRAMES).flatMap { frame ->
            frame.lines.mapNotNull { line ->
                LOST.matchEntire(fold(line.text))?.let { BattleEvent(frame.t, Kind.LOST, null, null, it.groupValues[1], line.text) }
            }
        }
        val (winner, source) = messages.winner(events, segment.frames.takeLast(LAST_FRAMES), leftName, rightName)
        if (winner != null) return winner to source.orEmpty()
        for (frame in segment.after) for (line in frame.lines) {
            BEAT.matchEntire(fold(line.text))?.let { m -> side(m.groupValues[1]) ?: side(m.groupValues[2])?.other }
                ?.let { return it to "message: ${line.text}" }
        }
        return null
    }

    internal companion object {
        /** the display of a battle never goes for longer than a few seconds: past it, it was left */
        private const val MAX_SECONDS_WITHOUT_DISPLAY = 30.0

        /** how long after a battle the lobby's message is looked for */
        private const val SECONDS_AFTER = 45.0

        /** the frames at the end of a battle its result is on */
        private const val LAST_FRAMES = 90

        /** the frames, one every 0.5 s, a battle joined after its team preview is watched for at least */
        private const val MIN_JOINED_FRAMES = 20

        /** how often the icons are looked at */
        private const val SAMPLE_SECONDS = 6.0

        /** on real videos, a Pokémon not brought looked on the field on 2 samples at most, over a whole battle */
        private const val MIN_ON_FIELD = 3

        /** a name read less often on the HP bars is a misreading */
        private const val MIN_NAME_READS = 3

        /** the team preview: the sprites as SpriteMatcher expects them, and with the types right of them */
        private const val PREVIEW_LEFT = 0.0933
        private const val PREVIEW_RIGHT = 0.7494
        private const val PREVIEW_TOP = 0.158
        private const val PREVIEW_STEP = 0.1167
        private const val SPRITE_WIDTH = 0.095
        private const val SPRITE_HEIGHT = 0.115
        private const val CELL_WIDTH = 0.155

        /** the middle of a sprite in its cell, and how much smaller the icons are */
        private const val SPRITE_CENTER_X = 0.644
        private const val SPRITE_CENTER_Y = 0.5125
        private const val ICON_SCALE = 0.62

        private val TIME = Regex("""(\d{1,2}) ?: ?(\d ?\d)""")

        /** "Tour 1", sometimes read "Tour I" */
        private val FIRST_TURN = Regex("""^tour [1il](?![a-z0-9])""")
        private val WON = Regex("""^(.+?) a gagne ?!?$""")
        private val LOST = Regex("""^(.+?) a perdu ?!?$""")
        private val BEAT = Regex("""^(.+?) a vaincu (.+?) ?\.?$""")

        /** "Le combat va bientôt commencer. Veuillez patienter.": shown to the spectators during the team preview */
        private fun isPreview(frame: FrameText) = frame.lines.any {
            it.y in 0.4..0.55 && fold(it.text).contains("bientot commencer")
        }

        /** "TEMPS TOTAL" at the bottom, all along the battle: the players have it elsewhere, now and then */
        private fun isBattle(frame: FrameText) = frame.lines.any {
            it.y > 0.88 && it.midX in 0.4..0.6 && similarity(fold(it.text).take(11), "temps total") >= 0.7
        }

        private fun isLobby(frame: FrameText) = frame.lines.any { similarity(fold(it.text), "membres du salon") >= 0.8 }

        /** Whether the frame is of a battle watched in spectator mode */
        fun isSpectating(frame: FrameText) = isPreview(frame) || isBattle(frame)
    }
}
