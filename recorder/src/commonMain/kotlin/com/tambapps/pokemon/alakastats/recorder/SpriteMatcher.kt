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
                }
                out[o + 3] = (a / count).roundToInt().toByte()
            }
        }
        return Pixels(newWidth, newHeight, out)
    }
}

/** The sprite of a Pokémon, cut to its opaque pixels */
class SpriteTemplate(val speciesId: String, val pixels: Pixels)

/**
 * @property score the mean difference of the 3 colors of the sprite's pixels and those under them, from 0 to 3
 * @property margin how much farther the next Pokémon is: e.g. 1.5 for a score of 0.3 against 0.45
 * @property sure whether it's far enough from the others: when not, it's only probable, e.g. a Pokémon the game draws
 * with other colors than the app's sprite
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
 * Pokémon Champions draws them with the sprites the app has, always at the same place in the cell and about the same
 * size: each sprite is put there, at a few sizes and a few pixels around, and the one whose pixels differ the least from
 * those under it wins. Only the sprite's own pixels are compared, the cell's background (and the lights crossing it) not
 * counting. Not letting the sprites go elsewhere matters: a small red one would otherwise fit some part of the red cells.
 * Pokémon the game draws otherwise, e.g. shiny ones, are only probable, or not recognized: [matchShape] recognizes them
 * among a few Pokémon
 */
class SpriteMatcher(private val templates: List<SpriteTemplate>) {

    /** a sprite at one size: its opaque pixels only, the loop going through them being the costly part */
    private class Sized(val width: Int, val height: Int, val offsets: IntArray, val colors: FloatArray)

    private class Species(val id: String, val sizes: List<Sized>)

    private val species = templates.map { template ->
        Species(template.speciesId, SIZES.map { size -> sized(template.pixels.fitted(size)) })
    }

    /** the game fits the sprite's longest side to the size */
    private fun Pixels.fitted(size: Int): Pixels {
        val (newWidth, newHeight) = if (width >= height) {
            size to max(1, (size.toDouble() * height / width).roundToInt())
        } else {
            max(1, (size.toDouble() * width / height).roundToInt()) to size
        }
        return resized(newWidth, newHeight)
    }

    private fun sized(pixels: Pixels): Sized {
        val offsets = mutableListOf<Int>()
        val colors = mutableListOf<Float>()
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            val i = (y * pixels.width + x) * 4
            // the edges, mixed with the background, would differ anyway
            if ((pixels.rgba[i + 3].toInt() and 0xFF) < OPAQUE) continue
            // its position in the padded cell, whose rows are ROW pixels
            offsets.add(y * ROW + x)
            for (k in 0..2) colors.add((pixels.rgba[i + k].toInt() and 0xFF) / 255f)
        }
        return Sized(pixels.width, pixels.height, offsets.toIntArray(), colors.toFloatArray())
    }

    /**
     * The Pokémon in the [cell], the one of the team preview without its type icons: null when no sprite is close
     * enough, or when two are as close
     */
    fun match(cell: Pixels): SpriteMatch? {
        val scores = scores(cell, species)
        val (id, score) = scores.minBy { it.second }
        if (score > MAX_SCORE) return null
        // the next one of another species: the forms of a species have about the same sprite, e.g. Tauros of Paldea's
        val next = scores.filter { !sameBase(it.first, id) }.minOf { it.second }
        val margin = next / score
        return if (margin < PROBABLE_MARGIN) null else SpriteMatch(id, score, margin)
    }

    /**
     * How close the sprites of the given species are to the [cell]: the lower, the closer. To tell which of a few
     * Pokémon, e.g. seen in battle, is in which cell. A species without a sprite has none
     */
    fun scores(cell: Pixels, speciesIds: Collection<String>): Map<String, Double> =
        scores(cell, species.filter { it.id in speciesIds }).toMap()

    /**
     * The Pokémon in the [cell] among the given species, e.g. those having the types shown, by its shape: the outlines
     * and the lines inside are about the same whatever the colors, so that a shiny one is recognized. Too many species
     * have a shape close to another's for it to tell one out of them all. Null when none looks like it
     */
    fun matchShape(cell: Pixels, speciesIds: Collection<String>): SpriteMatch? {
        val resized = cell.resizedCell()
        val width = resized.width
        fun channel(x: Int, y: Int, k: Int) = (resized.rgba[(y * width + x) * 4 + k].toInt() and 0xFF) / 255f
        // the cell's background, left of the sprite
        val background = FloatArray(3) { k ->
            val values = (6 until CELL_HEIGHT - 6).flatMap { y -> (3 until min(12, width)).map { x -> channel(x, y, k) } }
            values.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        }
        // the edges are extended around, for a sprite going past them
        val lines = Lines(ROW, CELL_HEIGHT + 2 * PADDING) { x, y ->
            val cx = (x - PADDING).coerceIn(0, width - 1)
            val cy = (y - PADDING).coerceIn(0, CELL_HEIGHT - 1)
            maxOf(channel(cx, cy, 0), channel(cx, cy, 1), channel(cx, cy, 2))
        }
        val shapes = templates.filter { it.speciesId in speciesIds }
            .associate { it.speciesId to shapeScore(it.pixels, background, lines, width) }
        val closest = shapes.maxByOrNull { it.value } ?: return null
        if (closest.value < MIN_SHAPE) return null
        // the forms of a species may have about the same shape: their colors tell them apart
        val forms = shapes.filter { sameBase(it.key, closest.key) && it.value >= closest.value * SAME_SHAPE }.keys
        val colors = scores(cell, shapes.keys)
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

    /** How much the lines of the sprite are those of the cell, at the best size and place: 1 when they're the same */
    private fun shapeScore(sprite: Pixels, background: FloatArray, cell: Lines, cellWidth: Int): Double {
        val centerX = CENTER_X * cellWidth + PADDING
        val centerY = CENTER_Y * CELL_HEIGHT + PADDING
        var best = 0.0
        for (size in SIZES) {
            val pixels = sprite.fitted(size)
            // on the cell's background, with some of it around for the outline
            val lines = Lines(pixels.width + 2 * AROUND, pixels.height + 2 * AROUND) { x, y ->
                val px = x - AROUND
                val py = y - AROUND
                val i = (py * pixels.width + px) * 4
                val inside = px in 0 until pixels.width && py in 0 until pixels.height
                val alpha = if (inside) (pixels.rgba[i + 3].toInt() and 0xFF) / 255f else 0f
                (0..2).maxOf { k ->
                    val color = if (inside) (pixels.rgba[i + k].toInt() and 0xFF) / 255f else 0f
                    color * alpha + background[k] * (1 - alpha)
                }
            }
            var own = 0.0
            for (i in lines.dx.indices) own += lines.dx[i] * lines.dx[i] + lines.dy[i] * lines.dy[i]
            val left = (centerX - pixels.width / 2.0).roundToInt() - AROUND
            val top = (centerY - pixels.height / 2.0).roundToInt() - AROUND
            for (y in top - SLACK..top + SLACK) for (x in left - SLACK..left + SLACK) {
                if (x < 0 || y < 0 || x + lines.width > cell.width || y + lines.height > cell.height) continue
                var common = 0.0
                var under = 0.0
                for (row in 0 until lines.height) {
                    var i = row * lines.width
                    var c = (y + row) * cell.width + x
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
        }
        return best
    }

    private fun Pixels.resizedCell() =
        resized(min(CELL_WIDTH_MAX, max(1, (CELL_HEIGHT.toDouble() * width / height).roundToInt())), CELL_HEIGHT)

    private fun scores(cell: Pixels, candidates: List<Species>): List<Pair<String, Double>> {
        val resized = cell.resizedCell()
        val width = resized.width
        // the cell's colors, with a margin around for a sprite going past its edges: a color far from any
        val colors = FloatArray(ROW * ROW * 3) { OUTSIDE }
        for (y in 0 until CELL_HEIGHT) for (x in 0 until width) {
            val i = (y * width + x) * 4
            for (k in 0..2) colors[((y + PADDING) * ROW + x + PADDING) * 3 + k] = (resized.rgba[i + k].toInt() and 0xFF) / 255f
        }
        val centerX = CENTER_X * width + PADDING
        val centerY = CENTER_Y * CELL_HEIGHT + PADDING
        // the best score of each species
        return candidates.map { candidate ->
            // past it, a placement is dropped: not this species' best one, or too far to matter anyway
            var limit = (MAX_SCORE * SURE_MARGIN).toFloat()
            for (sized in candidate.sizes) {
                val count = sized.offsets.size
                if (count == 0) continue
                val left = (centerX - sized.width / 2.0).roundToInt()
                val top = (centerY - sized.height / 2.0).roundToInt()
                for (y in top - SLACK..top + SLACK) for (x in left - SLACK..left + SLACK) {
                    val origin = y * ROW + x
                    val maxSum = limit * count
                    var sum = 0f
                    var p = 0
                    while (p < count) {
                        val c = (origin + sized.offsets[p]) * 3
                        val s = p * 3
                        sum += abs(sized.colors[s] - colors[c]) + abs(sized.colors[s + 1] - colors[c + 1]) +
                            abs(sized.colors[s + 2] - colors[c + 2])
                        if (sum > maxSum) break
                        p++
                    }
                    if (p == count && sum / count < limit) limit = sum / count
                }
            }
            candidate.id to limit.toDouble()
        }
    }

    private fun sameBase(a: String, b: String) = a.substringBefore('-') == b.substringBefore('-')

    companion object {
        /** the height the cells are compared at, in pixels */
        const val CELL_HEIGHT = 40

        /** the widest a cell can be, at [CELL_HEIGHT] */
        private const val CELL_WIDTH_MAX = 80

        /**
         * where the game puts the middle of the sprites, as a share of the cell's width and height (the cell cut as
         * BattleAnalyzer does), and their longest side, at [CELL_HEIGHT]: measured on real videos
         */
        private const val CENTER_X = 0.644
        private const val CENTER_Y = 0.5125
        private val SIZES = 27..37

        /** how many pixels around the place of the sprite it may be */
        private const val SLACK = 3

        private const val PADDING = 8
        private const val ROW = CELL_WIDTH_MAX + 2 * PADDING

        /** the color of the margin around the cell: a sprite's pixel there differs by 1.5 to 4.5 */
        private const val OUTSIDE = -0.5f

        private const val OPAQUE = 230

        /**
         * the mean difference of the 3 colors, from 0 to 3, past which a sprite isn't the Pokémon: on real videos, the
         * Pokémon scored 0.16 to 0.49, the highest being drawn with other colors by the game
         */
        const val MAX_SCORE = 0.6

        /**
         * how much farther the next Pokémon must be for the one found to be sure: on real videos, 1.3 to 3.2 times
         * for those drawn as the app's sprites, 1.05 and 1.1 for those drawn with other colors
         */
        const val SURE_MARGIN = 1.2

        /**
         * of the shapes: on real previews, the Pokémon scored 0.41 to 0.89, and the closest other one of the same types
         * mostly 1.16 to 2.2 times less, but as little as 1.03 for a shiny Metagross: it's only probable then
         */
        private const val MIN_SHAPE = 0.33
        private const val SURE_SHAPE_MARGIN = 1.12

        /** what a Pokémon that isn't the one shown may score, when it's the only one having the types */
        private const val OTHER_SHAPE = 0.3

        /** two forms this close have the same shape */
        private const val SAME_SHAPE = 0.9

        /** how many pixels around a sprite its outline is looked for */
        private const val AROUND = 2

        /** below it, two Pokémon are as close: none is told */
        const val PROBABLE_MARGIN = 1.03

        /**
         * The sprites as the app ships them: for each one, the length of its species id, the id in UTF-8, its width
         * and height, then its RGBA bytes
         */
        fun templates(bytes: ByteArray): List<SpriteTemplate> {
            val templates = mutableListOf<SpriteTemplate>()
            var i = 0
            while (i < bytes.size) {
                val idLength = bytes[i++].toInt() and 0xFF
                val id = bytes.decodeToString(i, i + idLength)
                i += idLength
                val width = bytes[i++].toInt() and 0xFF
                val height = bytes[i++].toInt() and 0xFF
                val size = width * height * 4
                templates.add(SpriteTemplate(id, Pixels(width, height, bytes.copyOfRange(i, i + size))))
                i += size
            }
            return templates
        }
    }
}
