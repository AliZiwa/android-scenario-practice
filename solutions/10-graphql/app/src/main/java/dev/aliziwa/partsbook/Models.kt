package dev.aliziwa.partsbook

/** One row of the catalog. [supplierName] is null when the catalog could not resolve the supplier. */
data class Part(val number: String, val name: String, val price: Double, val stock: Int, val supplierName: String?) {
    /** What the row shows for the supplier. */
    val supplierLabel: String get() = supplierName ?: "supplier unknown"
}

/** One page of parts and where the next page starts. [endCursor] is null when the page is empty. */
data class PartsPage(val parts: List<Part>, val hasNextPage: Boolean, val endCursor: String?)

/** The result of one call to the catalog. The ViewModel sees one of these and never sees HTTP or JSON. */
sealed interface PartsResult {
    data class Loaded(val page: PartsPage) : PartsResult
    data class Failed(val message: String) : PartsResult
}
