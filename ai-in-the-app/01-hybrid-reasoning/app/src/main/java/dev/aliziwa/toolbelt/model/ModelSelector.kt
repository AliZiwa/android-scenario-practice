package dev.aliziwa.toolbelt.model

/** Which kind of model answers. */
enum class Backend { FRONTIER, ON_DEVICE, DEMO }

/** The decision and the reason for it, shown on screen so the user is never guessing which model ran. */
data class BackendChoice(val backend: Backend, val reason: String)

/**
 * Pure decision: frontier model when there is a key and a network; on-device model when there is a
 * model file; the demo script otherwise. Tested with booleans, no Android.
 */
fun chooseBackend(hasApiKey: Boolean, online: Boolean, modelFileExists: Boolean): BackendChoice = when {
    hasApiKey && online -> BackendChoice(Backend.FRONTIER, "API key set and online.")
    modelFileExists && hasApiKey -> BackendChoice(Backend.ON_DEVICE, "Offline, so the on-device model runs instead of the API.")
    modelFileExists -> BackendChoice(Backend.ON_DEVICE, "No API key, model file found.")
    hasApiKey -> BackendChoice(Backend.DEMO, "Offline and no model file. The demo script answers.")
    else -> BackendChoice(Backend.DEMO, "No API key and no model file. The demo script answers.")
}

/** Answers "is there a network right now". Android gives the real answer; tests give a boolean. */
fun interface Connectivity {
    fun isOnline(): Boolean
}
