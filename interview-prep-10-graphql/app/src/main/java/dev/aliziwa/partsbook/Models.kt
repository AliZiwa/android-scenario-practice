package dev.aliziwa.partsbook

/** The supplier of a part, as the catalog returns it. */
data class Supplier(val name: String, val leadDays: Int)

/** One row of the catalog. */
data class Part(val number: String, val name: String, val price: Double, val stock: Int, val supplier: Supplier)

/** The result of one call to the catalog. The ViewModel sees one of these and never sees HTTP or JSON. */
sealed interface PartsResult {
    data class Loaded(val parts: List<Part>) : PartsResult
    data class Failed(val message: String) : PartsResult
}
