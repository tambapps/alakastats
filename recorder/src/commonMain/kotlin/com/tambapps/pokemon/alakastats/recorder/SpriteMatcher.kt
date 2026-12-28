package com.tambapps.pokemon.alakastats.recorder

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** An image, as RGBA bytes row by row from the top left, the colors not multiplied by the alpha */
class Pixels(val width: Int, val height: Int, val rgba: ByteArray) {
    init {
        require(rgba.size == width * height * 4) { "${rgba.size} bytes for $width x $height" }
    }

    /**
     * The image shrunk (or grown) to [newWidth] x [newHeight]: each pixel the mean of those it covers, weighted by their
     * alpha
     */
    fun resized(newWidth: Int, newHeight: Int): Pixels {
        val out = ByteArray(newWidth * newHeight * 4)
        val sx = width.toDouble() / newWidth
        val sy = height.toDouble() / newHeight
        for (y in 0 until newHeight) {
            val y0 = floor(y * sy).toInt()
            val y1 = min(height, max(y0 + 1, ceil((y + 1) * sy).toInt()))
            for (x in 0 until newWidth) {
                val x0 = floor(x * sx).toInt()
                val x1 = min(width, max(x0 + 1, ceil((x + 1) * sx).toInt()))
                var r = 0.0; var g = 0.0; var b = 0.0; var a = 0.0; var count = 0
                for (yy in y0 until y1) for (xx in x0 until x1) {
                    val i = (yy * width + xx) * 4
                    val alpha = (rgba[i + 3].toInt() and 0xFF).toDouble()
                    r += (rgba[i].toInt() and 0xFF) * alpha
                    g += (rgba[i + 1].toInt() and 0xFF) * alpha
                    b += (rgba[i + 2].toInt() and 0xFF) * alpha
                    a += alpha
                    count++
                }
                val o = (y * newWidth + x) * 4
                if (a > 0) {
                    out[o] = (r / a).roundToInt().toByte()
                    out[o + 1] = (g / a).roundToInt().toByte()
                    out[o + 2] = (b / a).roundToInt().toByte()
                    out[o + 3] = (a / count).roundToInt().toByte()
                }
            }
        }
        return Pixels(newWidth, newHeight, out)
    }
}

/**
 * The sprite of a Pokémon, cut to its visible pixels
 *
 * @property left where it is in the image of the game, of [SpriteMatcher.IMAGE_SIZE] pixels, as [top]
 */
class SpriteTemplate(val speciesId: String, val left: Int, val top: Int, val pixels: Pixels)

/**
 * @property score the mean difference of the 3 colors of the sprite's pixels and those under them, from 0 to 3
 * @property margin how much farther the next Pokémon is: e.g. 1.5 for a score of 0.3 against 0.45
 * @property sure whether it's far enough from the others: when not, it's only probable
 */
data class SpriteMatch(
    val speciesId: String,
    val score: Double,
    val margin: Double,
    val sure: Boolean = margin >= SpriteMatcher.SURE_MARGIN,
)

/**
 * Recognizes the Pokémon of the opponent's team preview, which the game shows without their names.
 *
 * The sprites are the images Pokémon Champions draws there, of the same size and always at the same place in the cell,
 * their transparent margins included: each sprite is put where the game would draw it, give or take a pixel, and compared
 * with what is there. Not letting the sprites go elsewhere matters: a small one would otherwise fit some part of the cell.
 *
 * [matchShape] tells the Pokémon by its shape, among a few ones: its colors don't matter, for the shiny ones, whose images
 * the app doesn't have. [match] tells it by its colors, among them all: a shiny one is taken for another or isn't
 * recognized
 */
class SpriteMatcher(templates: List<SpriteTemplate>) {

    /**
     * A sprite with its opaque pixels only, whose [offsets] are their positions in the padded cell from the top left of
     * the sprite: the loop going through them is the costly part
     */
    private class Species(val template: SpriteTemplate, val offsets: IntArray, val colors: FloatArray) {
        val id get() = template.speciesId
    }

    private val species = templates.map { template ->
        val pixels = template.pixels
        val offsets = mutableListOf<Int>()
        val colors = mutableListOf<Float>()
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            // the edges, mixed with the background, would differ anyway
            if (pixels.channel(x, y, 3) < OPAQUE) continue
            offsets.add(y * ROW + x)
            for (k in 0..2) colors.add(pixels.channel(x, y, k))
        }
        Species(template, offsets.toIntArray(), colors.toFloatArray())
    }

    /**
     * The Pokémon in the [cell], the one of the team preview without its type icons: null when no sprite is close
     * enough, or when two are as close
     */
    fun match(cell: Pixels): SpriteMatch? {
        val scores = scores(cell.resizedCell(), species)
        val (id, score) = scores.minBy { it.value }
        if (score > MAX_SCORE) return null
        // the next one of another species: the forms of a species have about the same sprite, e.g. Tauros of Paldea's
        val next = scores.filterKeys { !sameBase(it, id) }.values.min()
        val margin = next / score
        return if (margin < PROBABLE_MARGIN) null else SpriteMatch(id, score, margin)
    }

    /**
     * How close the sprites of the given species are to the [cell]: the lower, the closer. To tell which of a few
     * Pokémon, e.g. seen in battle, is in which cell. A species without a sprite has none
     */
    fun scores(cell: Pixels, speciesIds: Collection<String>): Map<String, Double> =
        scores(cell.resizedCell(), species.filter { it.id in speciesIds })

    /**
     * The Pokémon in the [cell] among the given species, e.g. those having the types shown, by its shape: the outlines
     * and the lines inside are about the same whatever the colors, so that a shiny one is recognized. Too many species
     * have a shape close to another's for it to tell one out of them all. Null when none looks like it
     */
    fun matchShape(cell: Pixels, speciesIds: Collection<String>): SpriteMatch? {
        val candidates = species.filter { it.id in speciesIds }
        val resized = cell.resizedCell()
        val width = resized.width
        // the cell's background, left of the sprite
        val background = FloatArray(3) { k ->
            val values = (9 until CELL_HEIGHT - 9).flatMap { y -> (5 until min(18, width)).map { x -> resized.channel(x, y, k) } }
            values.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        }
        // the edges are extended around, for a sprite going past them
        val lines = Lines(ROW, CELL_HEIGHT + 2 * PADDING) { x, y ->
            val cx = (x - PADDING).coerceIn(0, width - 1)
            val cy = (y - PADDING).coerceIn(0, CELL_HEIGHT - 1)
            (0..2).maxOf { k -> resized.channel(cx, cy, k) }
        }
        val shapes = candidates.associate { it.id to shapeScore(it.template, background, lines, width) }
        val closest = shapes.maxByOrNull { it.value } ?: return null
        if (closest.value < MIN_SHAPE) return null
        // the forms of a species may have about the same shape: their colors tell them apart
        val forms = shapes.filter { sameBase(it.key, closest.key) && it.value >= closest.value * SAME_SHAPE }.keys
        val colors = scores(resized, candidates)
        val id = forms.minBy { colors.getValue(it) }
        val others = shapes.keys.filter { !sameBase(it, id) }
        val margin = closest.value / max(others.maxOfOrNull(shapes::getValue) ?: 0.0, OTHER_SHAPE)
        // or its colors tell the same Pokémon: it isn't shiny then
        val sameColors = colors.getValue(id) <= MAX_SCORE &&
            others.all { colors.getValue(it) >= colors.getValue(id) * SURE_MARGIN }
        return SpriteMatch(id, colors.getValue(id), margin, sure = margin >= SURE_SHAPE_MARGIN || sameColors)
    }

    /** Where the brightness changes on an image, and how much, to the right and to the bottom */
    private class Lines(val width: Int, val height: Int, brightness: (x: Int, y: Int) -> Float) {
        val dx = FloatArray(width * height)
        val dy = FloatArray(width * height)

        init {
            val values = FloatArray(width * height) { brightness(it % width, it / width) }
            for (y in 0 until height) for (x in 0 until width) {
                val i = y * width + x
                if (x in 1 until width - 1) dx[i] = values[i + 1] - values[i - 1]
                if (y in 1 until height - 1) dy[i] = values[i + width] - values[i - width]
            }
        }
    }

    /** How much the lines of the sprite are those of the cell, at its place: 1 when they're the same */
    private fun shapeScore(sprite: SpriteTemplate, background: FloatArray, cell: Lines, cellWidth: Int): Double {
        val pixels = sprite.pixels
        // on the cell's background, with some of it around for the outline
        val lines = Lines(pixels.width + 2 * AROUND, pixels.height + 2 * AROUND) { x, y ->
            val px = x - AROUND
            val py = y - AROUND
            if (px in 0 until pixels.width && py in 0 until pixels.height) {
                val alpha = pixels.channel(px, py, 3)
                (0..2).maxOf { k -> pixels.channel(px, py, k) * alpha + background[k] * (1 - alpha) }
            } else {
                background.max()
            }
        }
        var own = 0.0
        for (i in lines.dx.indices) own += lines.dx[i] * lines.dx[i] + lines.dy[i] * lines.dy[i]
        var best = 0.0
        forEachPlace(sprite, cellWidth) { left, top ->
            var common = 0.0
            var under = 0.0
            for (row in 0 until lines.height) {
                var i = row * lines.width
                var c = (top - AROUND + row) * cell.width + left - AROUND
                repeat(lines.width) {
                    val dx = cell.dx[c]
                    val dy = cell.dy[c]
                    // from dark to light or from light to dark: the colors may be the other way around
                    common += abs(dx * lines.dx[i] + dy * lines.dy[i])
                    under += dx * dx + dy * dy
                    i++
                    c++
                }
            }
            if (own > 0 && under > 0) best = max(best, common / sqrt(own * under))
        }
        return best
    }

    /** Where the top left of the sprite may be in the padded cell */
    private inline fun forEachPlace(sprite: SpriteTemplate, cellWidth: Int, action: (left: Int, top: Int) -> Unit) {
        val left = PADDING + (CENTER_X * cellWidth - IMAGE_SIZE / 2.0).roundToInt() + sprite.left
        val top = PADDING + (CENTER_Y * CELL_HEIGHT - IMAGE_SIZE / 2.0).roundToInt() + sprite.top
        for (y in top - SLACK..top + SLACK) for (x in left - SLACK..left + SLACK) {
            val inside = x >= AROUND && y >= AROUND && x + sprite.pixels.width + AROUND <= ROW &&
                y + sprite.pixels.height + AROUND <= CELL_HEIGHT + 2 * PADDING
            if (inside) action(x, y)
        }
    }

    /** its color or, for [k] = 3, its alpha, from 0 to 1 */
    private fun Pixels.channel(x: Int, y: Int, k: Int) = (rgba[(y * width + x) * 4 + k].toInt() and 0xFF) / 255f

    private fun Pixels.resizedCell() =
        resized(min(CELL_WIDTH_MAX, max(1, (CELL_HEIGHT.toDouble() * width / height).roundToInt())), CELL_HEIGHT)

    /** @param cell already resized */
    private fun scores(cell: Pixels, candidates: List<Species>): Map<String, Double> {
        // the cell's colors, with a margin around for a sprite going past its edges: a color far from any
        val colors = FloatArray(ROW * (CELL_HEIGHT + 2 * PADDING) * 3) { OUTSIDE }
        for (y in 0 until CELL_HEIGHT) for (x in 0 until cell.width) for (k in 0..2) {
            colors[((y + PADDING) * ROW + x + PADDING) * 3 + k] = cell.channel(x, y, k)
        }
        return candidates.associate { candidate ->
            // past it, a place is dropped: not this species' best one, or too far to matter anyway
            var limit = (MAX_SCORE * SURE_MARGIN).toFloat()
            val count = candidate.offsets.size
            if (count > 0) forEachPlace(candidate.template, cell.width) { left, top ->
                val origin = top * ROW + left
                val maxSum = limit * count
                var sum = 0f
                var p = 0
                while (p < count) {
                    val c = (origin + candidate.offsets[p]) * 3
                    val s = p * 3
                    sum += abs(candidate.colors[s] - colors[c]) + abs(candidate.colors[s + 1] - colors[c + 1]) +
                        abs(candidate.colors[s + 2] - colors[c + 2])
                    if (sum > maxSum) break
                    p++
                }
                if (p == count && sum / count < limit) limit = sum / count
            }
            candidate.id to limit.toDouble()
        }
    }

    private fun sameBase(a: String, b: String) = a.substringBefore('-') == b.substringBefore('-')

    companion object {
        /** the height the cells are compared at, in pixels */
        private const val CELL_HEIGHT = 60

        /** the widest a cell can be, at [CELL_HEIGHT] */
        private const val CELL_WIDTH_MAX = 120

        /**
         * the size of the images of the game at [CELL_HEIGHT], and where it puts their middle, as a share of the cell's
         * width and height (the cell cut as BattleAnalyzer does): measured on real videos, the same within a pixel
         */
        const val IMAGE_SIZE = 52
        private const val CENTER_X = 0.645
        private const val CENTER_Y = 0.497

        /** how many pixels around its place the sprite may be */
        private const val SLACK = 1

        private const val PADDING = 8
        private const val ROW = CELL_WIDTH_MAX + 2 * PADDING

        /** the color of the margin around the cell: a sprite's pixel there differs by 1.5 to 4.5 */
        private const val OUTSIDE = -0.5f

        private const val OPAQUE = 0.9f

        /** the mean difference of the 3 colors, from 0 to 3, past which a sprite isn't the Pokémon */
        const val MAX_SCORE = 0.6

        /** how much farther the next Pokémon must be for the one found to be sure */
        const val SURE_MARGIN = 1.2

        /** of the shapes, for which 1 is the same */
        private const val MIN_SHAPE = 0.33
        private const val SURE_SHAPE_MARGIN = 1.12

        /** what a Pokémon that isn't the one shown may score, when it's the only one having the types */
        private const val OTHER_SHAPE = 0.3

        /** two forms this close have the same shape */
        private const val SAME_SHAPE = 0.9

        /** how many pixels around a sprite its outline is looked for */
        private const val AROUND = 3

        /** below it, two Pokémon are as close: none is told */
        const val PROBABLE_MARGIN = 1.03

        /** The sprites as the app ships them, written by recorder_sprite_templates.py, which tells their format */
        fun templates(bytes: ByteArray): List<SpriteTemplate> {
            val templates = mutableListOf<SpriteTemplate>()
            var i = 0
            fun next() = bytes[i++].toInt() and 0xFF
            while (i < bytes.size) {
                val idLength = next()
                val id = bytes.decodeToString(i, i + idLength)
                i += idLength
                val left = next()
                val top = next()
                val width = next()
                val height = next()
                val size = width * height * 4
                templates.add(SpriteTemplate(id, left, top, Pixels(width, height, bytes.copyOfRange(i, i + size))))
                i += size
            }
            return templates
        }
    }
}
