package com.tambapps.pokemon.alakastats.recorder

import com.tambapps.pokemon.alakastats.recorder.BattleEvent.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds the battles in the text of a video, the game being in French, and makes their sheets
 *
 * A battle goes from its team preview to the menu shown after it ("Continuer de combattre")
 *
 * @param sprites to recognize the opponent's team preview: without them, only its images are kept
 */
class BattleAnalyzer(private val dex: RecorderDex, private val sprites: SpriteMatcher? = null) {

    /**
     * @property index its place in the column, from the top
     * @property y the top of its name
     * @property hidden whether its name wasn't read, e.g. hidden by a stream's webcam: told by its item or its sprite
     */
    private class PreviewRow(
        val species: RecorderDex.Entry,
        val item: RecorderDex.Entry?,
        val index: Int,
        val y: Double,
        val hidden: Boolean = false,
    )

    private class Preview(
        val frame: FrameText,
        val rows: List<PreviewRow>,
        val playerName: String?,
        val opponentName: String?,
        val format: String?,
    )

    private class Segment(val start: Double) {
        val previews = mutableListOf<Preview>()
        val frames = mutableListOf<FrameText>()
        var end = start
    }

    /** The battles played by the author of the video, and those watched in spectator mode, in the order of the video */
    suspend fun analyze(frames: List<FrameText>, video: BattleVideo): List<RecordedBattle> {
        val played = segments(frames).map { battle(it, video) }
        val spectated = SpectatedBattleAnalyzer(dex, sprites, this).analyze(frames, video)
        return (played + spectated).sortedBy { it.startSeconds }
    }

    // segmentation

    private fun segments(frames: List<FrameText>): List<Segment> {
        val segments = mutableListOf<Segment>()
        var current: Segment? = null
        for (frame in frames) {
            val preview = preview(frame)
            if (preview != null) {
                if (current != null && current.frames.isNotEmpty()) {
                    if (frame.t - current.previews.last().frame.t <= MAX_SECONDS_PREVIEW_UNREAD) {
                        current.frames.clear() // the same preview, not read on a few frames
                    } else {
                        segments.add(current) // a new preview without the menu of the previous battle
                        current = null
                    }
                }
                val segment = current ?: Segment(frame.t).also { current = it }
                segment.previews.add(preview)
                segment.end = frame.t
            } else if (isEndMenu(frame) || SpectatedBattleAnalyzer.isSpectating(frame)) {
                if (current != null && current.frames.isNotEmpty()) {
                    current.end = frame.t
                    segments.add(current)
                    current = null
                }
            } else if (current != null) {
                current.frames.add(frame)
                current.end = frame.t
            }
        }
        current?.takeIf { it.frames.isNotEmpty() }?.let(segments::add)
        return segments
    }

    /** the team preview has the 6 Pokémon of the player and their items in a column on the left */
    private fun preview(frame: FrameText): Preview? {
        val left = frame.lines.filter { it.midX < 0.34 && it.y > 0.12 && it.y < 0.85 }
        val speciesLines = mutableListOf<Pair<TextLine, RecorderDex.Entry>>()
        val itemLines = mutableListOf<Pair<TextLine, RecorderDex.Entry>>()
        for (line in left) {
            val item = dex.item(line.text, minScore = 0.85)
            if (item != null) {
                itemLines.add(line to item)
            } else {
                dex.species(line.text)?.let { speciesLines.add(line to it) }
            }
        }
        if (speciesLines.size < 4 || itemLines.size < 3) return null
        val rows = speciesLines.sortedBy { it.first.y }.map { (line, species) ->
            val item = itemLines.firstOrNull { it.first.y > line.y && it.first.y - line.y < 0.08 }?.second
            PreviewRow(species, item, index = ((line.y - ROW_NAME_TOP) / ROW_HEIGHT).roundToInt(), y = line.y)
        }
        // each on its row: otherwise it's something else shown by a stream, e.g. the team sheet of a player
        val onRows = rows.filter { it.index in 0..5 && abs(it.y - ROW_NAME_TOP - it.index * ROW_HEIGHT) < ROW_TOLERANCE }
        if (onRows.distinctBy { it.index }.size < 4) return null
        val header = frame.lines.filter { it.y > 0.06 && it.y < 0.14 }
        return Preview(
            frame = frame,
            rows = rows,
            playerName = header.firstOrNull { it.midX < 0.3 }?.text,
            opponentName = header.firstOrNull { it.midX > 0.75 }?.text,
            format = frame.lines.firstOrNull { it.y < 0.07 && fold(it.text).contains("combat") }?.text,
        )
    }

    private fun isEndMenu(frame: FrameText) = frame.lines.any {
        val text = fold(it.text)
        text.contains("continuer de combattre") || text.contains("arreter de combattre")
    }

    // battle

    private suspend fun battle(segment: Segment, video: BattleVideo): RecordedBattle {
        val warnings = mutableListOf<String>()
        // the last of the most complete previews: the selection is final at the end of the preview
        val best = segment.previews.maxWith(compareBy<Preview> { it.rows.size }.thenBy { it.frame.t })
        val t = best.frame.t
        // the rows whose name wasn't read, e.g. hidden by a stream's webcam
        val rows = (best.rows + (0 until 6).filter { index -> best.rows.none { it.index == index } }
            .mapNotNull { hiddenRow(it, segment.previews, video) }).sortedBy { it.index }
        if (rows.size < 6) warnings.add("only ${rows.size} of the 6 Pokémon of the player were read")

        // ranked battles: the "VS" screen tells the names too, e.g. when a stream's webcam hides the preview's
        val vs = vsScreen(segment.frames)
        val playerName = best.playerName ?: vs?.playerName
        val opponentName = opponentName(best, segment.previews, vs, video)
        val read = events(withJapaneseNicknames(segment.frames, playerName, video), playerName)

        // the selection: the Pokémon with a white band in the preview, and those seen in battle. The band of a row
        // hidden, e.g. by a webcam, can't be seen
        val picked = rows.map { !it.hidden && video.whiteShare(t, selectionBand(it)) > 0.12 }.toMutableList()
        for (id in seen(read, segment.frames)) {
            val row = rows.indexOfFirst { it.species.id == id }
            if (row < 0 || picked[row]) continue
            picked[row] = true
            if (!rows[row].hidden) warnings.add("${rows[row].species.name} seen in battle but not found selected in the preview")
        }
        // the leads: the first Pokémon sent out
        val leads = sentOutFirst(read, Side.PLAYER)
        if (leads.size < 2) warnings.add("${leads.size} leads of the player found instead of 2")
        val team = rows.mapIndexed { index, row ->
            TeamMember(
                speciesId = row.species.id, species = row.species.name,
                itemId = row.item?.id, item = row.item?.name,
                picked = picked[index], lead = row.species.id in leads,
            )
        }
        val picks = leads + team.filter { it.picked && it.speciesId !in leads }.map { it.speciesId }
        if (picks.size != 4) warnings.add("${picks.size} Pokémon of the player found selected instead of 4")

        // the opponent's team preview, and the Pokémon it gave a nickname to, told by it
        val sprites = opponentSprites(t, video)
        val named = read.filter { it.side == Side.OPPONENT }.mapNotNull { it.speciesId }.distinct()
        val sure = nicknamesForSure(read)
        val firstPreview = sprites?.let { opponentPreview(it, named + sure.values, mutableListOf()) }.orEmpty()
        val shown = sure + nicknamesByIcon(read.filter { it.nickname !in sure }, segment.frames, firstPreview, named, video)
        val nicknames = shown +
            nicknamesByElimination(read.filter { it.nickname !in shown }, firstPreview, named + shown.values)
        // with the Pokémon found by their nicknames, e.g. one the sprites didn't recognize
        val opponentPreview = sprites?.let { opponentPreview(it, named + nicknames.values, warnings) }.orEmpty()
        val events = read.map { e ->
            val id = e.speciesId ?: e.nickname?.let { nicknames[it] }
            if (id == null || e.side != Side.OPPONENT) e else e.copy(speciesId = form(id, opponentPreview))
        }
        val unknown = read.mapNotNull { it.nickname }.distinct().filter { it !in nicknames }
            .associateWith { "the species of the opponent's Pokémon named \"$it\" wasn't found" }
        warnings.addAll(unknown.values)

        val sentOut = sentOutFirst(events, Side.OPPONENT)
        val opponentLeads = sentOut.takeIf { it.size == 2 }
            ?: firstActive(segment.frames, opponent = true).map { form(it, opponentPreview) }.takeIf { it.size > sentOut.size }
            ?: sentOut
        opponentLeadsWarning(opponentLeads)?.let(warnings::add)
        val revealed = revealed(events, opponentLeads, segment.frames, opponentPreview)
        if (revealed.size > 4) warnings.add("${revealed.size} Pokémon of the opponent seen, more than 4: some are misread")
        if (sprites != null) {
            val confirmed = revealed.map { it.speciesId }
            for (index in sprites.indices) {
                val match = sprites[index].match ?: continue
                if (!match.sure && opponentPreview[index] == match.speciesId && confirmed.none { sameSpecies(it, match.speciesId) }) {
                    warnings.add("${match.speciesId} only probably in the opponent's team preview: check it")
                }
            }
        }

        val (winner, winnerSource) = winner(events, segment.frames, playerName, opponentName)
        if (winner == null) warnings.add("winner not found")

        return RecordedBattle(
            startSeconds = segment.start,
            endSeconds = segment.end,
            format = best.format,
            player = PlayerSide(
                name = playerName,
                team = team,
                picks = picks,
                leads = leads,
                standingBefore = vs?.player,
                standingAfter = standingAfter(segment.frames),
            ),
            opponent = OpponentSide(
                name = opponentName,
                revealed = revealed,
                leads = opponentLeads,
                previewImages = (0 until 6).mapNotNull { video.cropPng(t, opponentCell(it)) },
                preview = opponentPreview,
                standingBefore = vs?.opponent,
                unknownNicknames = unknownNicknames(unknown, events, opponentPreview, named + nicknames.values, opponentLeads),
            ),
            winner = winner,
            winnerSource = winnerSource,
            events = events,
            warnings = warnings,
            endReason = endReason(segment.frames),
        )
    }

    // ranked battles

    /**
     * @property times of frames of the screen, spread over it
     * @property opponentName null when not written in latin letters, e.g. in Japanese
     */
    private class VsScreen(
        val times: List<Double>,
        val playerName: String?,
        val opponentName: String?,
        val player: Standing?,
        val opponent: Standing?,
    )

    /**
     * The screen before a ranked battle: at the bottom, each player's rank, level and rating ("Rang Master Ball",
     * "Niveau 2", "Cote : 1 875,016"), the player's on the left, and the players' names, on either side of the middle
     */
    private fun vsScreen(frames: List<FrameText>): VsScreen? {
        val screen = frames.map { frame -> frame.t to frame.lines.filter { it.y > 0.8 } }
            .filter { (_, lines) -> lines.count { RATING.containsMatchIn(fold(it.text)) } >= 2 }
        if (screen.isEmpty()) return null
        val bottom = screen.map { it.second }
        fun name(midX: ClosedFloatingPointRange<Double>) = bottom.mapNotNull { lines ->
            lines.firstOrNull {
                it.midX in midX && it.y > 0.88 && !fold(it.text).startsWith("dresseur de rang")
            }?.text
        }.mode()
        return VsScreen(
            times = listOf(0, screen.size / 2, screen.size - 1).distinct().map { screen[it].first },
            playerName = name(0.25..0.45),
            opponentName = name(0.55..0.75),
            player = standing(bottom.map { lines -> lines.filter { it.midX < 0.25 } }),
            opponent = standing(bottom.map { lines -> lines.filter { it.midX > 0.75 } }),
        )
    }

    /**
     * The opponent's name: the one of the team preview, else the one of the "VS" screen of ranked battles, e.g. when
     * the preview only tells "Dresseur". A name the "VS" screen has nothing for in latin letters is read in Japanese
     * there, the preview's being then a misreading of it. So is one read differently from a frame to the next, e.g. "UOTD"
     * then "UHTY" for ひめてゃ: a name really in latin letters is about always read the same, and is never replaced
     */
    private suspend fun opponentName(preview: Preview, previews: List<Preview>, vs: VsScreen?, video: BattleVideo): String? {
        val previewName = preview.opponentName?.takeUnless { vs != null && fold(it) == "dresseur" }
        val latinName = previewName ?: vs?.opponentName
        val reads = previews.mapNotNull { it.opponentName }
        val unstable = reads.size >= MIN_NAME_READS && reads.count { it == reads.mode() } * 2 < reads.size
        if (!unstable && (vs == null || vs.opponentName != null)) return latinName
        val (times, box) =
            if (vs != null) vs.times to VS_OPPONENT_NAME
            else listOf(1, 2, 3).map { previews[previews.size * it / 4].frame.t } to PREVIEW_OPPONENT_NAME
        // on a few frames, a dakuten being sometimes missed: e.g. ショルノ for ジョルノ
        return times.map { t ->
            video.readJapanese(t, box).firstOrNull { line -> if (unstable) hasJapaneseName(line) else line.any(::isJapanese) }?.trim()
        }.mode() ?: latinName ?: preview.opponentName
    }

    /**
     * The card shown to the player after a ranked battle: rank, level, position and rating. It first shows the ones
     * before the battle and then changes them: the last frames have the new ones
     */
    private fun standingAfter(frames: List<FrameText>): Standing? {
        val card = frames.filter { frame -> frame.lines.any { POSITION.containsMatchIn(fold(it.text)) } }
            .takeLast(4)
            .map { frame -> frame.lines.filter { it.y > 0.2 && it.y < 0.55 } }
        return if (card.isEmpty()) null else standing(card)
    }

    /** the values read the most on the frames: one may be misread on a frame */
    private fun standing(frames: List<List<TextLine>>): Standing? {
        val read = frames.map { lines ->
            val texts = lines.map { fold(it.text) }
            Standing(
                rank = texts.firstNotNullOfOrNull(::rank),
                level = texts.firstNotNullOfOrNull { LEVEL.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() },
                rating = texts.firstNotNullOfOrNull { RATING.find(it)?.groupValues?.get(1)?.let(::rating) },
                position = texts.firstNotNullOfOrNull { POSITION.find(it)?.groupValues?.get(1)?.let(::integer) },
            )
        }
        val rank = read.map { it.rank }.mode()
        val standing = Standing(
            rank = rank,
            // the Champion rank is a single one, without levels: a level read is the one of the rank before
            level = read.map { it.level }.mode().takeIf { rank != CHAMPION },
            rating = read.map { it.rating }.mode(),
            position = read.map { it.position }.mode(),
        )
        return standing.takeIf { it.rank != null || it.level != null || it.rating != null || it.position != null }
    }

    /** "rang master ball", sometimes read "rang master balf/" in the card's stylized letters */
    private fun rank(text: String): String? {
        if (!text.startsWith("rang ")) return null
        val name = text.removePrefix("rang ").trimEnd { !it.isLetter() }
        return RANKS.maxBy { similarity(fold(it), name) }.takeIf { similarity(fold(it), name) >= 0.75 }
    }

    /** "1 875,016": spaces between the thousands, a comma before the decimals */
    private fun rating(text: String) = text.filter { !it.isWhitespace() }.replace(',', '.').toDoubleOrNull()

    private fun integer(text: String) = text.filter { !it.isWhitespace() }.toIntOrNull()

    internal fun <T> List<T?>.mode(): T? = filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    /** "Le combat se termine par un forfait." */
    internal fun endReason(frames: List<FrameText>): String? = frames.asReversed().firstNotNullOfOrNull { frame ->
        frame.lines.firstNotNullOfOrNull { END.matchEntire(fold(it.text))?.groupValues?.get(1) }
    }?.let { if (similarity(it, FORFEIT) >= 0.8) FORFEIT else it }

    /** left of the name of a Pokémon brought: a white band with its number, none for the others */
    private fun selectionBand(row: PreviewRow) = Box(x = 0.035, y = row.y - 0.005, w = 0.045, h = 0.08)

    /**
     * A row of the player whose name wasn't read, e.g. hidden by a stream's webcam: its Pokémon is the one of its Mega
     * Stone when its item is read, even poorly ("Dracaunte Y"), else its sprite when recognized for sure. Its sprite is
     * right of the name, as far from the top as the opponent's
     */
    private suspend fun hiddenRow(index: Int, previews: List<Preview>, video: BattleVideo): PreviewRow? {
        val itemTop = ROW_NAME_TOP + index * ROW_HEIGHT + ROW_ITEM_OFFSET
        val item = previews.mapNotNull { preview ->
            preview.frame.lines.filter { it.midX < 0.34 && abs(it.y - itemTop) < 0.025 }.firstNotNullOfOrNull { line ->
                // e.g. a corner of the webcam read before it: "→ UracauTite Y"
                dex.item(line.text.dropWhile { !it.isLetter() }, minScore = 0.75)
            }
        }.groupingBy { it.id }.eachCount().maxByOrNull { it.value }?.key?.let { id -> dex.items.first { it.id == id } }
        val t = previews.last().frame.t
        val speciesId = item?.let { dex.megaStones[it.id] }
            ?: sprites?.let { matcher -> video.pixels(t, playerSprite(index))?.let(matcher::match)?.takeIf { it.sure }?.speciesId }
            ?: return null
        val species = dex.species.firstOrNull { it.id == speciesId } ?: return null
        return PreviewRow(species, item, index, y = ROW_NAME_TOP + index * ROW_HEIGHT, hidden = true)
    }

    /** the sprite of the player's [index]th Pokémon, placed in its cut as the opponent's in [opponentSprite] */
    private fun playerSprite(index: Int) = Box(x = 0.224, y = opponentRowTop(index), w = 0.095, h = 0.115)

    /**
     * the [index]th Pokémon of the opponent, in the column on the right, with its types and gender. The rows are always
     * at the same place: the cells can be cut even when the player's rows are hidden, e.g. by a stream's webcam
     */
    private fun opponentCell(index: Int) = Box(x = 0.808, y = opponentRowTop(index), w = 0.16, h = 0.115)

    /** the sprite of the [index]th Pokémon of the opponent only, without the type icons on its right */
    private fun opponentSprite(index: Int) = Box(x = 0.81, y = opponentRowTop(index), w = 0.095, h = 0.115)

    private fun opponentRowTop(index: Int) = 0.139 + index * ROW_HEIGHT

    /** a cell of the opponent's team preview, and the Pokémon recognized in it */
    internal class OpponentCell(val pixels: Pixels?, val match: SpriteMatch?)

    /** the opponent's 6 Pokémon recognized from their sprites, null without the sprites */
    private suspend fun opponentSprites(t: Double, video: BattleVideo): List<OpponentCell>? {
        val sprites = sprites ?: return null
        // the video one cell after the other, its frame being kept for the next one; the sprites, the long part, at once
        val cells = (0 until 6).map { index ->
            opponentSprite(index).let { box -> video.pixels(t, box) to video.pixels(t, TypeIcons.box(box)) }
        }
        return coroutineScope {
            cells.map { (cell, icons) ->
                async(Dispatchers.Default) { OpponentCell(cell, cell?.let { recognized(it, icons, sprites) }) }
            }.awaitAll()
        }
    }

    /**
     * The Pokémon of a sprite of a team preview: by its shape among those having the types its [icons] show, so that a
     * shiny one is recognized. When they can't be read, by its colors among them all
     */
    internal fun recognized(cell: Pixels, icons: Pixels?, sprites: SpriteMatcher): SpriteMatch? =
        icons?.let(TypeIcons::read)?.let(dex::speciesOfTypes)?.let { sprites.matchShape(cell, it) } ?: sprites.match(cell)

    /**
     * The opponent's 6 Pokémon, recognized from their sprites. Some may not be, or only probably, e.g. shiny ones
     * whose types can't be read: the Pokémon [seen] in battle and not recognized go there, each in the cell whose
     * pixels are the closest to its sprite
     */
    internal fun opponentPreview(
        cells: List<OpponentCell>,
        seen: List<String>,
        warnings: MutableList<String>,
        /** whose team preview, for the warnings */
        owner: String = "the opponent",
    ): List<String?> {
        val preview = cells.map { it.match?.speciesId }.toMutableList()
        val missing = seen.distinct().filter { id -> preview.none { it != null && sameSpecies(it, id) } }
        // not recognized, or only probably and not seen in battle
        val free = preview.indices.filter { index ->
            val match = cells[index].match
            match == null || !match.sure && seen.none { sameSpecies(it, match.speciesId) }
        }
        if (missing.isNotEmpty() && missing.size <= free.size) {
            val unknown = free.filter { preview[it] == null }
            if (missing.size == 1 && unknown.size == 1) {
                preview[unknown.single()] = missing.single()
            } else {
                place(missing, free, cells).forEach { (id, index) -> preview[index] = id }
            }
        }
        val stillMissing = seen.distinct().filter { id -> preview.none { it != null && sameSpecies(it, id) } }
        if (stillMissing.isNotEmpty()) {
            // a Pokémon misrecognized, or misread in battle: more of them than cells not recognized
            warnings.add("${stillMissing.joinToString()} seen in battle but not found in $owner's team preview")
        }
        return preview
    }

    /** the cells the [species] are in: those, among the [free] ones, whose pixels are the closest to their sprites */
    private fun place(species: List<String>, free: List<Int>, cells: List<OpponentCell>): Map<String, Int> {
        val matcher = sprites ?: return emptyMap()
        val scores = free.associateWith { index -> cells[index].pixels?.let { matcher.scores(it, species) }.orEmpty() }
        fun score(id: String, index: Int) = scores.getValue(index)[id] ?: SpriteMatcher.MAX_SCORE * 10
        var best: Map<String, Int> = emptyMap()
        var bestScore = Double.MAX_VALUE
        // 6 cells at most: every way of putting them
        fun tryFrom(i: Int, placed: Map<String, Int>, total: Double) {
            if (total >= bestScore) return
            if (i == species.size) {
                best = placed
                bestScore = total
                return
            }
            for (index in free) {
                if (index in placed.values) continue
                tryFrom(i + 1, placed + (species[i] to index), total + score(species[i], index))
            }
        }
        tryFrom(0, emptyMap(), 0.0)
        return best
    }

    // nicknames

    /**
     * The species of the opponent's Pokémon given a nickname that the battle tells: the Mega it mega evolves into
     * ("Le Mence Sana ennemi méga-évolue en Méga-Drattak !"), or its Mega Stone ("La Drattakite du Mence Sana ennemi
     * réagit…")
     */
    internal fun nicknamesForSure(events: List<BattleEvent>, side: Side = Side.OPPONENT): Map<String, String> = events
        .filter { it.side == side && it.speciesId == null && it.nickname != null }
        .mapNotNull { e ->
            val species = when (e.kind) {
                Kind.MEGA -> e.detail
                Kind.ITEM -> e.detail?.let { dex.megaStones[it] }
                else -> null
            }
            species?.let { e.nickname!! to it }
        }.toMap()

    /**
     * The frames, with the messages about the opponent's Pokémon given a Japanese nickname read again, in Japanese: French
     * reads something else on each frame for it, e.g. "=31" then "=5-1" for ミダーシュ. Only done when a Pokémon sent out
     * has such a nickname: what's in latin letters is never replaced
     */
    private suspend fun withJapaneseNicknames(frames: List<FrameText>, playerName: String?, video: BattleVideo): List<FrameText> {
        val player = playerName?.let(::fold)
        suspend fun japanese(frame: FrameText, line: TextLine) =
            readJapanese(frame, line, video)?.replace('！', '!')
        val sentOut = frames.flatMap { frame ->
            frame.lines.filter { SEND_OUT.matches(fold(it.text)) && namesNickname(it, frame, player) }.map { frame to it }
        }.distinctBy { (_, line) -> fold(line.text) }
        // a few of them are enough, spread over the battle: the opponent's Pokémon may not all have such a nickname
        val step = (sentOut.size / MAX_JAPANESE_TRIES).coerceAtLeast(1)
        if (sentOut.filterIndexed { i, _ -> i % step == 0 }.none { (frame, line) -> japanese(frame, line) != null }) return frames
        val read = mutableMapOf<TextLine, String>()
        val reread = frames.map { frame ->
            if (frame.lines.none { namesNickname(it, frame, player) }) frame
            else frame.copy(lines = frame.lines.map { line ->
                if (!namesNickname(line, frame, player)) line
                else japanese(frame, line)?.let { text -> line.copy(text = text).also { read[it] = text } } ?: line
            })
        }
        val spellings = japaneseSpellings(read.values)
        return reread.map { frame ->
            if (frame.lines.none { it in read }) frame
            else frame.copy(lines = frame.lines.map { if (it in read) it.copy(text = spellings(it.text)) else it })
        }
    }

    /** the text of the line in Japanese, null when there's no Japanese name in it */
    private suspend fun readJapanese(frame: FrameText, line: TextLine, video: BattleVideo): String? {
        val x = (line.x - 0.01).coerceAtLeast(0.0)
        // what's Japanese at the end of the line may have been left out
        val w = (line.w + 0.05).coerceAtMost(1 - x)
        return video.readJapanese(frame.t, Box(x, line.y - 0.015, w, line.h + 0.03)).firstOrNull(::hasJapaneseName)
    }

    /** Whether the line is a message, or the end of a banner, on a Pokémon of the opponent whose name isn't a species */
    private fun namesNickname(line: TextLine, frame: FrameText, player: String?): Boolean {
        val text = fold(line.text)
        val names = (OPPONENT_MOVE.matchEntire(text) ?: OPPONENT_FAINT.matchEntire(text) ?: OPPONENT_MEGA.find(text))
            ?.let { listOf(it.groupValues[1]) }
            ?: OPPONENT_MEGA_STONE.find(text)?.let { listOf(it.groupValues[2]) }
            ?: SEND_OUT.matchEntire(text)?.let { m ->
                if (m.groupValues[1] == player) emptyList() else m.groupValues.drop(2).filter { it.isNotBlank() }
            }
            // "Orbe Vie", and "de ミダーシュ" just below
            ?: text.takeIf { line.midX > 0.5 && it.startsWith("de ") }?.removePrefix("de ")?.takeIf {
                frame.lines.any { above ->
                    abs(above.midX - line.midX) < 0.06 && line.y > above.y && line.y - above.y < 0.07 &&
                        (dex.ability(above.text, minScore = 0.85) ?: dex.item(above.text, minScore = 0.85)) != null
                }
            }?.let(::listOf)
        return names.orEmpty().any { named(it).species == null }
    }

    /**
     * The species of the opponent's Pokémon given a nickname, shown by the HP bars: left of its name is the very drawing
     * of the team preview, as big. It's compared by its shape, a shiny one being drawn as such, to the Pokémon of the
     * [preview] only, on a few frames. Once it mega evolved, its icon is its Mega's
     */
    private suspend fun nicknamesByIcon(
        events: List<BattleEvent>,
        frames: List<FrameText>,
        preview: List<String?>,
        named: List<String>,
        video: BattleVideo,
    ): Map<String, String> {
        val sprites = sprites ?: return emptyMap()
        val species = preview.filterNotNull().filter { id -> named.none { sameSpecies(it, id) } }
        if (species.isEmpty()) return emptyMap()
        val found = mutableMapOf<String, String>()
        for ((nickname, its) in events.filter { it.side == Side.OPPONENT && it.nickname != null }.groupBy { it.nickname!! }) {
            val votes = mutableListOf<String?>()
            for ((t, line) in hpBars(nickname, its, frames, video)) {
                val x = if (line.x > HP_BAR_NAMES_X.average()) HP_BAR_ICONS_X[1] else HP_BAR_ICONS_X[0]
                val icon = video.pixels(t, Box(x, HP_BAR_ICON_Y, 0.095, 0.115)) ?: continue
                votes.add(sprites.matchShape(icon, species)?.speciesId)
            }
            val id = votes.mode() ?: continue
            if (votes.count { it == id } >= MIN_ICONS && votes.count { it == id } * 2 > votes.size && fits(id, its)) found[nickname] = id
        }
        return found
    }

    /** The lines of the HP bars with the nickname, and their times: a few, from when its Pokémon is sent out */
    private suspend fun hpBars(
        nickname: String,
        events: List<BattleEvent>,
        frames: List<FrameText>,
        video: BattleVideo,
    ): List<Pair<Double, TextLine>> {
        val sentOut = events.filter { it.kind == Kind.SWITCH_IN }.map { it.seconds }
        val mega = events.firstOrNull { it.kind == Kind.MEGA }?.seconds ?: Double.MAX_VALUE
        val japanese = hasJapaneseName(nickname)
        val found = mutableListOf<Pair<Double, TextLine>>()
        var tries = 0
        var lastTry = -ICON_SECONDS
        for (frame in frames) {
            if (sentOut.none { it <= frame.t } || frame.t >= mega || frame.t - lastTry < ICON_SECONDS) continue
            // where the names are once the bars are in place: they come from the side
            val names = frame.lines.filter { line ->
                line.y in 0.03..0.08 && HP_BAR_NAMES_X.any { abs(it - line.x) < 0.015 }
            }
            if (names.isEmpty()) continue
            if (japanese) lastTry = frame.t
            val line = names.firstOrNull { line ->
                val name = if (!japanese) fold(line.text) else if (dex.species(line.text) != null) null else {
                    tries++
                    readJapanese(frame, line, video)?.trim()
                }
                name != null && nameSimilarity(name, nickname) >= 0.8
            }
            if (line != null) {
                found.add(frame.t to line)
                lastTry = frame.t
            }
            if (found.size == MAX_ICONS || tries >= MAX_JAPANESE_BARS) break
        }
        return found
    }

    /** Whether a species can do all that was seen of a Pokémon */
    private fun fits(id: String, events: List<BattleEvent>) =
        dex.learnsets[id]?.containsAll(events.filter { it.kind == Kind.MOVE }.mapNotNull { it.detail }) ?: true &&
            dex.speciesAbilities[id]?.containsAll(events.filter { it.kind == Kind.ABILITY }.mapNotNull { it.detail }) ?: true

    /**
     * The species of the opponent's other Pokémon given a nickname: the only one left to it. It must be able to learn
     * the moves it used and to have the abilities it showed, and isn't one of those [named] in battle. It's one of the
     * team preview recognized from the sprites or, when some of it isn't recognized, any other species: e.g. the only one
     * learning a move, as Kingambit for Génusection
     */
    internal fun nicknamesByElimination(
        events: List<BattleEvent>,
        preview: List<String?>,
        named: List<String>,
        side: Side = Side.OPPONENT,
    ): Map<String, String> {
        if (preview.isEmpty()) return emptyMap()
        val own = events.filter { it.side == side && it.speciesId == null && it.nickname != null }
            .groupBy { it.nickname!! }
        val found = mutableMapOf<String, String>()
        do {
            val taken = named + found.values
            val before = found.size
            for ((nickname, its) in own) {
                if (nickname in found || its.none { it.kind == Kind.SWITCH_IN }) continue
                val candidates = candidates(its, preview, taken)
                // without anything telling it, any species would do
                val others = candidates.others ?: continue
                (candidates.recognized + others).singleOrNull()?.let { found[nickname] = it }
            }
        } while (found.size > before)
        return found
    }

    /**
     * The species a nickname may be
     *
     * @property recognized those of the team preview
     * @property others those that a Pokémon of the team preview not recognized may be: null when it may be any
     */
    private class Candidates(val recognized: List<String>, val others: List<String>?)

    /**
     * The species that the [events] of a nickname don't rule out: able to learn its moves, having its abilities, and
     * not one of those [taken] by the other Pokémon
     */
    private fun candidates(events: List<BattleEvent>, preview: List<String?>, taken: List<String>): Candidates {
        val moves = events.filter { it.kind == Kind.MOVE }.mapNotNull { it.detail }.distinct()
        val abilities = events.filter { it.kind == Kind.ABILITY }.mapNotNull { it.detail }.distinct()
        fun fits(id: String) = taken.none { sameSpecies(it, id) } && fits(id, events)
        val recognized = preview.filterNotNull().distinct()
        val others = when {
            preview.none { it == null } -> emptyList()
            moves.isEmpty() && abilities.isEmpty() -> null
            else -> dex.species.map { it.id }.filter { id -> recognized.none { sameSpecies(it, id) } && fits(id) }
        }
        return Candidates(recognized.filter(::fits), others)
    }

    /**
     * The nicknames whose species wasn't found, for the user to tell it among the few it may be
     *
     * @param nicknames with the warning of each
     * @param taken the species of the other Pokémon seen
     */
    internal fun unknownNicknames(
        nicknames: Map<String, String>,
        events: List<BattleEvent>,
        preview: List<String?>,
        taken: List<String>,
        leads: List<String>,
        side: Side = Side.OPPONENT,
    ): List<UnknownNickname> {
        val unknownLeads = firstSendOut(events, side).filter { it.speciesId == null }
            .mapNotNull { it.nickname }.filter { it in nicknames }.distinct()
        // when a lead wasn't even read, telling the others isn't enough
        val leadsWarning = opponentLeadsWarning(leads)?.takeIf { leads.size + unknownLeads.size >= 2 }
        return nicknames.map { (nickname, warning) ->
            val candidates = candidates(events.filter { it.side == side && it.nickname == nickname }, preview, taken)
            // the many others learning a common move aren't a choice
            val all = (candidates.recognized + candidates.others.orEmpty()).takeIf { it.size <= MAX_CANDIDATES }
            val lead = nickname in unknownLeads
            UnknownNickname(
                nickname = nickname,
                candidates = all ?: candidates.recognized,
                lead = lead,
                warnings = listOfNotNull(warning, leadsWarning?.takeIf { lead }),
            )
        }
    }

    internal fun opponentLeadsWarning(leads: List<String>) =
        if (leads.size < 2) "${leads.size} leads of the opponent found instead of 2" else null

    /** e.g. a form told by the battle that the sprite doesn't tell, as Basculegion's */
    internal fun sameSpecies(a: String, b: String) = a == b || a.startsWith("$b-") || b.startsWith("$a-")

    /**
     * The form a species named by the battle has: the game names them all the same, e.g. Paragruel for a female
     * Basculegion too, but draws the right one in the team preview
     */
    internal fun form(id: String, preview: List<String?>) =
        if (id in preview) id else preview.firstOrNull { it != null && it.startsWith("$id-") } ?: id

    /** the Pokémon of the first message sending out Pokémon of the side: "Pohmarmotte et Farfaduvet ! Go !" */
    internal fun sentOutFirst(events: List<BattleEvent>, side: Side): List<String> =
        firstSendOut(events, side).mapNotNull { it.speciesId }.distinct()

    /** the events of that message, which may be read a bit differently on each of its frames */
    private fun firstSendOut(events: List<BattleEvent>, side: Side): List<BattleEvent> {
        val sendOuts = events.filter { it.kind == Kind.SWITCH_IN && it.side == side }
        return sendOuts.filter { it.seconds - sendOuts.first().seconds < SECONDS_OF_A_MESSAGE }
    }

    /** the ids of the Pokémon of the player seen in battle, in the order they were first seen */
    private fun seen(events: List<BattleEvent>, frames: List<FrameText>): List<String> {
        val seen = events.filter { it.side == Side.PLAYER }.mapNotNull { e -> e.speciesId?.let { e.seconds to it } } +
            frames.flatMap { frame -> activeNames(frame, opponent = false).map { frame.t to it.id } }
        return seen.sortedBy { it.first }.map { it.second }.distinct()
    }

    // field

    /** the names on the HP bars: the opponent's at the top right, the player's at the bottom left */
    private fun activeNames(frame: FrameText, opponent: Boolean) = frame.lines
        .filter { if (opponent) it.y < 0.13 && it.x > 0.7 else it.y > 0.84 && it.midX < 0.55 }
        .mapNotNull { dex.species(it.text, minScore = 0.85) }

    /** the Pokémon on the HP bars in the first seconds they are shown */
    private fun firstActive(frames: List<FrameText>, opponent: Boolean): List<String> {
        val first = frames.indexOfFirst { activeNames(it, opponent).isNotEmpty() }
        if (first < 0) return emptyList()
        return frames.drop(first).takeWhile { it.t - frames[first].t < 5 }
            .flatMap { activeNames(it, opponent) }.map { it.id }.distinct().take(2)
    }

    // messages

    internal companion object {
        /** "le dresseur" without its article */
        fun withoutArticle(name: String) = ARTICLES.fold(name) { bare, article -> bare.removePrefix(article) }

        /** between two frames of the same team preview: too short for a battle, even one forfeited at once */
        const val MAX_SECONDS_PREVIEW_UNREAD = 5.0

        /** the species offered for a nickname: as many as in a team */
        const val MAX_CANDIDATES = 6

        /** a message stays for 2 s at most, and the first Pokémon don't leave the field so soon */
        const val SECONDS_OF_A_MESSAGE = 3.0

        /** the frames a name must be read on to tell whether it's always read the same */
        const val MIN_NAME_READS = 4

        /** the messages sending out Pokémon read again to tell whether their nicknames are Japanese */
        const val MAX_JAPANESE_TRIES = 8

        /**
         * the opponent's two HP bars, at the top: the left of their names, and of the cell their icons would be in in the
         * team preview, whose size is the same
         */
        val HP_BAR_NAMES_X = listOf(0.628, 0.833)
        val HP_BAR_ICONS_X = listOf(0.5376, 0.7434)
        const val HP_BAR_ICON_Y = 0.0336

        /** the icons looked at for a nickname, how far from each other, and how many must be of the same Pokémon */
        const val MAX_ICONS = 5
        const val ICON_SECONDS = 2.0
        const val MIN_ICONS = 2

        /** the names of HP bars read in Japanese to find those of a nickname */
        const val MAX_JAPANESE_BARS = 24

        /** the player's column of the team preview: the top of the first name, and from a row to the next */
        const val ROW_NAME_TOP = 0.161
        const val ROW_HEIGHT = 0.1165
        const val ROW_TOLERANCE = 0.025

        /** from the top of a row's name to the top of its item */
        const val ROW_ITEM_OFFSET = 0.047

        // the article is sometimes not read: "Gromago ennemi utilise Abri !"
        val OPPONENT_MOVE = Regex("""^(?:le |la |l' ?)?(.+?) ennemie? utilise (.+?) ?!$""")
        // the end is sometimes not read: "Le Drattak ennemi est K.O", "Le Drattak ennemi est K."
        val OPPONENT_FAINT = Regex("""^(?:le |la |l' ?)?(.+?) ennemie? est k\b[^a-z]*o?[^a-z]*$""")
        // "Le Mence Sana ennemi méga-évolue en Méga-Drattak !": the Mega tells the species of a nickname
        val OPPONENT_MEGA = Regex("""^(?:le |la |l' ?)?(.+?) ennemie? mega-evolue(?: en mega-([^!.]+))?""")
        // "La Drattakite du Mence Sana ennemi réagit à l'Omni-Anneau de Il Mule !"
        val OPPONENT_MEGA_STONE = Regex("""^(?:le |la |l' ?)(.+?) (?:du |de la |de l' ?)(.+?) ennemie? reagit a """)
        val PLAYER_MEGA = Regex("""^(.+?) mega-evolue(?: en mega-([^!.]+))?""")
        // "La Métalossite de Métalosse réagit à l'Omni-Anneau de Noslen !"
        val PLAYER_MEGA_STONE = Regex("""^(?:le |la |l' ?)(.+?) (?:de |du |d' ?)(.+?) reagit a """)
        val PLAYER_FAINT = Regex("""^(.+?) est k\b[^a-z]*o?[^a-z]*$""")
        val PLAYER_MOVE = Regex("""^(.+?) utilise (.+?) ?!$""")
        // the last "!" sometimes not read, or as another mark: "Skraw! envoie Ectoplasma et Oyacata le Maître du Classement*"
        val SEND_OUT = Regex("""^(.+?) envoie (.+?)(?: et (.+?))?[^\p{L}\p{N}]*$""")
        val LOST = Regex("""^(.+?) a perdu ?!$""")
        // the last "!" sometimes not read, or read as other marks: "Farfaduvet et Paragruel ! Go"
        val GO = Regex("""^(.+?) ?! ?go\b[^a-z0-9]*$""")
        // "et", sometimes read "ef"
        val AND = Regex(""" e[tf] """)
        // a title after a name: "THOR de rang Champion", "Turro le Maître du Classement", "Paragruel l'Endormi"
        // sometimes read "Gorythmicde rang Champion" or "Gensha Je Maitre du Classement"
        val TITLE = Regex("""(?: ?de rang | (?:le |la |l'|.e maitre )).*$""")
        val POPUP = Regex("""^(.+?) de (.+)$""")
        val ARTICLES = listOf("le ", "la ", "l'")
        // ranked battles, on the folded text
        val RATING = Regex("""cote ?: ?(\d[\d\s]*,\d+)""")
        // "Niveau 2", sometimes read "Wiveau 2"
        val LEVEL = Regex("""^.?iveau ?(\d+)$""")
        val POSITION = Regex("""classement ?: ?n ?° ?(\d[\d\s]*)""")
        const val CHAMPION = "Champion"
        val RANKS = listOf("Poké Ball", "Super Ball", "Hyper Ball", "Master Ball", CHAMPION)

        /** where the opponent's name is on the "VS" screen: right of the middle, left of its rating */
        val VS_OPPONENT_NAME = Box(x = 0.5, y = 0.88, w = 0.3, h = 0.1)
        val PREVIEW_OPPONENT_NAME = Box(x = 0.8, y = 0.08, w = 0.18, h = 0.065)

        /** "Tour 14": the title of the panel telling again the messages of each turn, opened by the player */
        val HISTORY = Regex("""^tour \S+$""")
        const val FORFEIT = "forfait"
        val END = Regex("""^le combat se termine par (?:un |une |l' ?)?(.+?) ?\.?$""")
    }

    /** a Pokémon named in a message: its species, else the nickname it was given */
    internal class Named(val species: RecorderDex.Entry?, val nickname: String?)

    /**
     * The events of the battle. The opponent's Pokémon given a nickname have it, their species being found after, from
     * the team preview: their name being read differently on some frames, each one is the closest of those read when
     * they're sent out
     *
     * @param hpBarNames for a spectated battle, the names on the HP bars of each side by what is read (folded), as both
     * players may give nicknames then. Null for a battle played, whose player's Pokémon are told by the team preview
     */
    internal fun events(
        frames: List<FrameText>,
        playerName: String?,
        hpBarNames: Map<Side, Map<String, Named>>? = null,
    ): List<BattleEvent> {
        val events = mutableListOf<BattleEvent>()
        fun add(frame: FrameText, kind: Kind, side: Side?, named: Named?, detail: String?, text: String) {
            // but the one telling who lost, a message names a Pokémon
            if (side != null && named?.species == null && named?.nickname == null) return
            // a message stays on screen for several frames
            if (events.any {
                    it.kind == kind && it.side == side && it.speciesId == named?.species?.id &&
                        it.nickname == named?.nickname && it.detail == detail && frame.t - it.seconds < 8
                }) return
            events.add(BattleEvent(frame.t, kind, side, named?.species?.id, detail, text, named?.nickname))
        }
        val spectated = hpBarNames != null
        fun onHpBars(side: Side, name: String): Named? {
            val names = hpBarNames?.get(side).orEmpty()
            val bare = name.replace(TITLE, "")
            return names.keys.maxByOrNull { similarity(it, bare) }?.takeIf { similarity(it, bare) >= 0.7 }?.let(names::getValue)
        }
        fun player(name: String) =
            if (spectated) onHpBars(Side.PLAYER, name) ?: named(name) else species(name)?.let { Named(it, null) }
        fun opponent(name: String) = onHpBars(Side.OPPONENT, name) ?: named(name)
        val player = playerName?.let(::fold)

        for (frame in frames) {
            // already read when they happened
            if (frame.lines.any { it.y < 0.1 && it.midX in 0.4..0.6 && HISTORY.matches(fold(it.text)) }) continue
            for (line in frame.lines) {
                val text = message(line, frame) ?: continue
                OPPONENT_MOVE.matchEntire(text)?.let { m ->
                    add(frame, Kind.MOVE, Side.OPPONENT, opponent(m.groupValues[1]), dex.move(m.groupValues[2])?.id, line.text)
                } ?: OPPONENT_FAINT.matchEntire(text)?.let { m ->
                    add(frame, Kind.FAINT, Side.OPPONENT, opponent(m.groupValues[1]), null, line.text)
                } ?: OPPONENT_MEGA.find(text)?.let { m ->
                    val mega = m.groupValues[2].trim().takeIf { it.isNotEmpty() }?.let(::species)?.id
                    add(frame, Kind.MEGA, Side.OPPONENT, opponent(m.groupValues[1]), mega, line.text)
                } ?: OPPONENT_MEGA_STONE.find(text)?.let { m ->
                    dex.item(m.groupValues[1], minScore = 0.85)?.takeIf { it.id in dex.megaStones }?.let { stone ->
                        add(frame, Kind.ITEM, Side.OPPONENT, opponent(m.groupValues[2]), stone.id, line.text)
                    }
                } ?: PLAYER_MEGA_STONE.find(text)?.takeIf { spectated }?.let { m ->
                    dex.item(m.groupValues[1], minScore = 0.85)?.takeIf { it.id in dex.megaStones }?.let { stone ->
                        add(frame, Kind.ITEM, Side.PLAYER, player(m.groupValues[2]), stone.id, line.text)
                    }
                } ?: PLAYER_MEGA.find(text)?.let { m ->
                    val mega = m.groupValues[2].trim().takeIf { spectated && it.isNotEmpty() }?.let(::species)?.id
                    add(frame, Kind.MEGA, Side.PLAYER, player(m.groupValues[1]), mega, line.text)
                } ?: PLAYER_FAINT.matchEntire(text)?.let { m ->
                    add(frame, Kind.FAINT, Side.PLAYER, player(m.groupValues[1]), null, line.text)
                } ?: SEND_OUT.matchEntire(text)?.let { m ->
                    val side = if (m.groupValues[1] == player) Side.PLAYER else Side.OPPONENT
                    listOf(m.groupValues[2], m.groupValues[3]).filter { it.isNotBlank() }
                        .map { if (side == Side.PLAYER) player(it) else opponent(it) }
                        .forEach { add(frame, Kind.SWITCH_IN, side, it, null, line.text) }
                } ?: GO.matchEntire(text)?.let { m ->
                    // "Pohmarmotte et Farfaduvet ! Go !"
                    m.groupValues[1].split(AND).forEach { add(frame, Kind.SWITCH_IN, Side.PLAYER, player(it), null, line.text) }
                } ?: PLAYER_MOVE.matchEntire(text)?.let { m ->
                    add(frame, Kind.MOVE, Side.PLAYER, player(m.groupValues[1]), dex.move(m.groupValues[2])?.id, line.text)
                } ?: LOST.matchEntire(text)?.let { m ->
                    add(frame, Kind.LOST, null, null, m.groupValues[1], line.text)
                } ?: popup(line, frame)?.let { (kind, detail, owner) ->
                    val side = if (line.midX > 0.5) Side.OPPONENT else Side.PLAYER
                    val named = owner.nickname?.let { onHpBars(side, it) } ?: owner
                    add(frame, kind, side, named.takeIf { side == Side.OPPONENT || spectated || it.species != null }, detail, line.text)
                }
            }
        }
        return withNicknamesAsSentOut(events, hpBarNames.orEmpty())
    }

    /**
     * The message of a line, folded: a message too long for a line goes on the next one ("AcidReign envoie GoliSlopPod
     * de rang Champion" then "et LifeOrbTrust de rang Champion !"), read as one. Null for such a next line
     */
    private fun message(line: TextLine, frame: FrameText): String? {
        fun next(of: TextLine) = frame.lines.firstOrNull {
            it !== of && abs(it.x - of.x) < 0.03 && it.y > of.y && it.y - of.y < 0.08 && fold(it.text).startsWith("et ")
        }
        if (frame.lines.any { next(it) === line }) return null
        val text = fold(line.text)
        return next(line)?.let { "$text ${fold(it.text)}" } ?: text
    }

    /**
     * a Pokémon that may have a nickname, named in a message: its species, even in another language, else its nickname,
     * without its title
     */
    internal fun named(name: String): Named {
        species(name)?.let { return Named(it, null) }
        val bare = name.replace(TITLE, "").trim()
        species(bare)?.let { return Named(it, null) }
        dex.foreignSpecies(bare)?.let { return Named(it, null) }
        return Named(null, bare.takeIf { it.length >= 2 })
    }

    /**
     * The nicknames read the most when the Pokémon are sent out, e.g. "the arsonist", each event having the closest
     * one: those of no Pokémon sent out, nor on the HP bars of a spectated battle, are misreadings, e.g. of a species
     */
    private fun withNicknamesAsSentOut(
        events: List<BattleEvent>,
        hpBarNames: Map<Side, Map<String, Named>>,
    ): List<BattleEvent> {
        val nicknamesBySide = Side.entries.associateWith { side ->
            val nicknames = hpBarNames[side].orEmpty().values.mapNotNull { it.nickname }.toMutableList()
            val sentOut = events.filter { it.kind == Kind.SWITCH_IN && it.side == side }.mapNotNull { it.nickname }
            for (nickname in sentOut.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }) {
                if (nicknames.none { nameSimilarity(it, nickname) >= 0.8 }) nicknames.add(nickname)
            }
            nicknames
        }
        val kept = mutableListOf<BattleEvent>()
        for (event in events) {
            val nickname = event.nickname
            val named = if (nickname == null) event else {
                val closest = nicknamesBySide[event.side].orEmpty().maxByOrNull { nameSimilarity(it, nickname) }
                    ?.takeIf { nameSimilarity(it, nickname) >= 0.8 } ?: continue
                event.copy(nickname = closest)
            }
            // the same message read differently on its frames
            if (named.nickname != null && kept.any {
                    it.kind == named.kind && it.side == named.side && it.nickname == named.nickname &&
                        it.detail == named.detail && named.seconds - it.seconds < 8
                }) continue
            kept.add(named)
        }
        return kept
    }

    /** a species named in a message, maybe with a title: "Métalosse le Compétiteur", "Paragruel l'Endormi" */
    private fun species(text: String): RecorderDex.Entry? {
        if (text.isBlank()) return null
        val name = text.removePrefix("mega-")
        dex.species(name)?.let { return it }
        val words = name.split(" ")
        for (count in words.size - 1 downTo 1) {
            dex.species(words.take(count).joinToString(" "), minScore = 0.85)?.let { return it }
        }
        return null
    }

    /**
     * the ability or item shown in a banner: "Intimidation de Drattak", on one line or two. Its owner may be named by
     * its nickname
     */
    private fun popup(line: TextLine, frame: FrameText): Triple<Kind, String, Named>? {
        fun read(what: String, owner: String): Triple<Kind, String, Named>? {
            val pokemon = dex.species(owner, minScore = 0.85)?.let { Named(it, null) } ?: named(owner)
            dex.ability(what, minScore = 0.85)?.let { return Triple(Kind.ABILITY, it.id, pokemon) }
            dex.item(what, minScore = 0.85)?.let { return Triple(Kind.ITEM, it.id, pokemon) }
            return null
        }
        val text = fold(line.text)
        POPUP.matchEntire(text)?.let { m -> read(m.groupValues[1], m.groupValues[2])?.let { return it } }
        // the name of the ability, and "de Drattak" just below
        val below = frame.lines.firstOrNull { abs(it.midX - line.midX) < 0.06 && it.y > line.y && it.y - line.y < 0.07 }
            ?: return null
        val owner = fold(below.text)
        if (!owner.startsWith("de ")) return null
        return read(text, owner.removePrefix("de "))
    }

    private fun revealed(
        events: List<BattleEvent>,
        leads: List<String>,
        frames: List<FrameText>,
        preview: List<String?>,
    ): List<RevealedPokemon> {
        val start = frames.firstOrNull()?.t ?: 0.0
        val seen = leads.map { start to it } +
            frames.flatMap { frame -> activeNames(frame, opponent = true).map { frame.t to form(it.id, preview) } } +
            events.filter { it.side == Side.OPPONENT }.mapNotNull { e -> e.speciesId?.let { e.seconds to it } }
        val firstSeen = linkedMapOf<String, Double>()
        for ((seconds, id) in seen.sortedBy { it.first }) firstSeen.getOrPut(id) { seconds }

        return firstSeen.mapNotNull { (id, seconds) ->
            val entry = dex.species.firstOrNull { it.id == id } ?: return@mapNotNull null
            val own = events.filter { it.side == Side.OPPONENT && it.speciesId == id }
            RevealedPokemon(
                speciesId = id,
                species = entry.name,
                firstSeenSeconds = seconds,
                abilityIds = own.filter { it.kind == Kind.ABILITY }.mapNotNull { it.detail }.distinct(),
                itemIds = own.filter { it.kind == Kind.ITEM }.mapNotNull { it.detail }.distinct(),
                megaEvolved = own.any { it.kind == Kind.MEGA },
                fainted = own.any { it.kind == Kind.FAINT },
            )
        }
    }

    internal fun winner(
        events: List<BattleEvent>,
        frames: List<FrameText>,
        playerName: String?,
        opponentName: String?,
    ): Pair<Side?, String?> {
        val lost = events.lastOrNull { it.kind == Kind.LOST }
        if (lost?.detail != null) {
            // "Le Dresseur a perdu !"
            val loser = withoutArticle(lost.detail)
            if (playerName != null && similarity(fold(playerName), loser) > 0.8) return Side.OPPONENT to "message: ${lost.text}"
            if (opponentName != null && similarity(fold(opponentName), loser) > 0.8) return Side.PLAYER to "message: ${lost.text}"
        }
        // the result screen: VICTOIRE on the side of the winner, the player being on the left
        for (frame in frames.asReversed()) {
            for (line in frame.lines) {
                val text = fold(line.text)
                val playerSide = line.midX < 0.5
                if (similarity(text, "victoire") >= 0.7) {
                    return (if (playerSide) Side.PLAYER else Side.OPPONENT) to "result screen"
                }
                if (similarity(text, "defaite") >= 0.7) {
                    return (if (playerSide) Side.OPPONENT else Side.PLAYER) to "result screen"
                }
            }
        }
        return null to null
    }
}
