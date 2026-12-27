package com.tambapps.pokemon.alakastats.recorder

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Reads the icons of the types of a Pokémon of the team preview, on the right of its sprite: a white drawing on a square
 * of the color of the type. A Pokémon with a single type only has the icon on the right.
 *
 * Unlike the sprite they're the same for a shiny Pokémon, and leave a few Pokémon it can be
 */
internal object TypeIcons {

    /** where the icons are, from the top left of the cut of the sprite, in fractions of the frame */
    private const val LEFT = 0.0965
    private const val TOP = 0.012
    private const val WIDTH = 0.0585
    private const val HEIGHT = 0.05

    /** the middles of the icons in this box, in pixels of a 1280 x 720 frame, as all the sizes below */
    private val ICONS_X = listOf(20.1, 54.1)
    private const val ICON_Y = 17.8

    /** half the size of the part of an icon its drawing is in, and of the whole icon but its edges */
    private const val DRAWING = 10.0
    private const val ICON = 13.0

    /** the share of white pixels from which there's a drawing: 0.11 at least on real icons, none without one */
    private const val MIN_WHITE = 0.07

    /** how far the color may be from the type's, and farther than the closest type's for the type to be possible too */
    private const val MAX_DISTANCE = 0.5
    private const val CLOSE = 0.15

    /** the colors of the game, which each video changes a bit */
    private val COLORS = mapOf(
        "NORMAL" to 0x9FA19F, "FIRE" to 0xE62829, "WATER" to 0x2980EF, "ELECTRIC" to 0xFAC000, "GRASS" to 0x3FA129,
        "ICE" to 0x3DCEF3, "FIGHTING" to 0xFF8000, "POISON" to 0x9141CB, "GROUND" to 0x915121, "FLYING" to 0x81B9EF,
        "PSYCHIC" to 0xEF4179, "BUG" to 0x91A119, "ROCK" to 0xAFA981, "GHOST" to 0x704170, "DRAGON" to 0x5060E1,
        "DARK" to 0x624D4E, "STEEL" to 0x60A1B8, "FAIRY" to 0xEF70EF,
    ).mapValues { (_, rgb) -> Color((rgb shr 16 and 0xFF) / 255.0, (rgb shr 8 and 0xFF) / 255.0, (rgb and 0xFF) / 255.0) }

    /** A color by its hue, as a direction, its saturation and its brightness */
    private class Color(r: Double, g: Double, b: Double) {
        val brightness = maxOf(r, g, b)
        val saturation = (brightness - minOf(r, g, b)) / (brightness + 1e-6)
        private val a = r - (g + b) / 2
        private val c = (g - b) * 0.866
        private val length = hypot(a, c) + 1e-6
        val hueX = a / length
        val hueY = c / length

        /** the hue counts the most, but not for the greys, which have about none */
        fun distance(other: Color) =
            hypot(hueX - other.hueX, hueY - other.hueY) * min(1.0, 2.5 * min(saturation, other.saturation)) +
                0.45 * abs(saturation - other.saturation) + 0.5 * abs(brightness - other.brightness)
    }

    /** The icons of the Pokémon whose sprite is cut in the [sprite] box */
    fun box(sprite: Box) = Box(sprite.x + LEFT, sprite.y + TOP, WIDTH, HEIGHT)

    /**
     * The types each icon may be, 1 or 2 icons: some colors are close, e.g. those of Rock and Normal. Null when they
     * can't be read
     *
     * @param icons the pixels of [box]
     */
    fun read(icons: Pixels): List<Set<String>>? {
        val (first, second) = ICONS_X.map { color(icons, it) }
        // the one on the right is always there
        if (second == null) return null
        return listOfNotNull(first, second).map { color ->
            val distances = COLORS.mapValues { (_, type) -> type.distance(color) }
            val limit = min(MAX_DISTANCE, distances.values.min() + CLOSE)
            distances.filterValues { it <= limit }.keys.ifEmpty { return null }
        }
    }

    /** The color of the square of the icon, null when there's no icon */
    private fun color(icons: Pixels, middleX: Double): Color? {
        var white = 0
        var drawing = 0
        val square = mutableListOf<IntArray>()
        for (y in 0 until icons.height) for (x in 0 until icons.width) {
            val distance = max(
                abs((x + 0.5) / icons.width * WIDTH * 1280 - middleX),
                abs((y + 0.5) / icons.height * HEIGHT * 720 - ICON_Y),
            )
            if (distance > ICON) continue
            val i = (y * icons.width + x) * 4
            val rgb = IntArray(3) { icons.rgba[i + it].toInt() and 0xFF }
            if (distance < DRAWING) {
                drawing++
                if (rgb.min() > 184) white++
            }
            if (distance >= DRAWING - 0.5) square.add(rgb)
        }
        if (drawing == 0 || white < MIN_WHITE * drawing) return null
        // around the drawing, but for the pixels it goes over, the whitest ones
        val own = square.sortedBy { it.min() }.take(square.size / 2)
        fun median(k: Int) = own.map { it[k] }.sorted()[own.size / 2] / 255.0
        return Color(median(0), median(1), median(2))
    }
}
