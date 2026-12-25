package com.tambapps.pokemon.alakastats.recorder

/**
 * What the icons of a side tell on a frame of a spectated battle, by their place in the column, which is the one of
 * the Pokémon in the team preview
 *
 * @property onField those on the field: their icon is on a yellow tile
 * @property fainted those with the K.O. badge
 */
internal class SideIcons(val onField: Set<Int>, val fainted: Set<Int>) {

    companion object {
        /** the middle of the first icon, and from an icon to the next */
        private const val FIRST_Y = 0.2315
        private const val STEP_Y = 0.0925
        private const val LEFT_X = 0.05
        private const val RIGHT_X = 0.95

        /** half the size of an icon, and how far from its middle its badge goes on the right */
        private const val HALF_W = 0.01875
        private const val HALF_H = 0.0333
        private const val BADGE_RIGHT = 0.03125

        /** the shares of the yellow pixels of a tile and of the red ones of a badge, from which they're there */
        private const val MIN_YELLOW = 0.3
        private const val MIN_RED = 0.12

        fun x(left: Boolean) = if (left) LEFT_X else RIGHT_X
        fun y(index: Int) = FIRST_Y + index * STEP_Y

        /** the 6 icons of a side, with their badges */
        fun column(left: Boolean) =
            Box(x(left) - HALF_W, FIRST_Y - HALF_H, HALF_W + BADGE_RIGHT, 5 * STEP_Y + 2 * HALF_H)

        /** @param column the pixels of [column] */
        fun read(column: Pixels): SideIcons {
            val width = HALF_W + BADGE_RIGHT
            val height = 5 * STEP_Y + 2 * HALF_H
            fun share(x: Double, y: Double, w: Double, h: Double, matches: (Int, Int, Int) -> Boolean): Double {
                val xs = (x / width * column.width).toInt() until ((x + w) / width * column.width).toInt().coerceAtMost(column.width)
                val ys = (y / height * column.height).toInt() until ((y + h) / height * column.height).toInt().coerceAtMost(column.height)
                var count = 0
                for (py in ys) for (px in xs) {
                    val i = (py * column.width + px) * 4
                    fun color(k: Int) = column.rgba[i + k].toInt() and 0xFF
                    if (matches(color(0), color(1), color(2))) count++
                }
                return count.toDouble() / (xs.count() * ys.count()).coerceAtLeast(1)
            }
            val onField = (0 until 6).filter { index ->
                share(0.0, index * STEP_Y, 2 * HALF_W, 2 * HALF_H) { r, g, b ->
                    r > 165 && g > 150 && minOf(r, g) - b > 35
                } > MIN_YELLOW
            }
            val fainted = (0 until 6).filter { index ->
                // the badge is over the bottom right corner of the icon
                share(HALF_W + 0.0167, index * STEP_Y + HALF_H + 0.0056, 0.0135, 0.0278) { r, g, b ->
                    r > 140 && g < 90 && b < 130
                } > MIN_RED
            }
            return SideIcons(onField.toSet(), fainted.toSet())
        }
    }
}
