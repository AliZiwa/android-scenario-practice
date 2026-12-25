package dev.aliziwa.stockroom

import kotlin.random.Random

/**
 * Builds the 3,000 items the app shows. The random generator has a fixed seed, so every run of the
 * app and every test sees the same list. That matters when you compare recomposition counts before
 * and after a change: the data must not move. Not part of the exercise.
 */
object SampleStock {

    const val COUNT = 3_000

    fun items(count: Int = COUNT): List<StockItem> {
        val random = Random(20261224)
        return List(count) { index ->
            val kind = KINDS[random.nextInt(KINDS.size)]
            val size = SIZES[random.nextInt(SIZES.size)]
            val material = MATERIALS[random.nextInt(MATERIALS.size)]
            StockItem(
                id = "SKU-" + (index + 1).toString().padStart(4, '0'),
                name = "$kind $size $material",
                bin = "${'A' + random.nextInt(6)}-${(random.nextInt(40) + 1).toString().padStart(2, '0')}",
                quantity = random.nextInt(501),
                unitPriceCents = (random.nextInt(9995) + 5).toLong(),
            )
        }
    }

    private val KINDS = listOf(
        "Hex bolt", "Carriage bolt", "Nut", "Lock nut", "Washer", "Spring washer", "Wood screw",
        "Machine screw", "Bracket", "Hinge", "Rivet", "Clamp", "Spring", "Gasket", "Bearing",
        "Bushing", "Dowel pin", "Anchor", "Cable tie", "Hose clip",
    )
    private val SIZES = listOf("M3", "M4", "M5", "M6", "M8", "M10", "M12", "M16", "1/4 in", "3/8 in", "1/2 in")
    private val MATERIALS = listOf("zinc", "steel", "stainless", "brass", "nylon", "black oxide")
}
