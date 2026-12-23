package dev.aliziwa.fieldnote

/*
 * Pure rules. A pure function has no state and no side effects: the same input always gives the
 * same output. Nothing in this file knows about HTTP, JSON, coroutines or Compose, so each rule has
 * a five-line test in RulesTest.kt with plain inputs.
 */

/** The only action type the app executes. Everything else the model sends is ignored and counted. */
const val ADD_PART = "add_part"

/** A part number the model may add. Same shape as the ones in the notes: three letters, a dash, four digits. */
private val PART_NUMBER = Regex("""^[A-Z]{3}-\d{4}$""")

/** What is left of the model's actions after the allowlist: the parts to add, and how many actions were dropped. */
data class AllowedActions(val parts: List<String>, val ignored: Int)

/**
 * The action allowlist. An allowlist names what is permitted; everything not named is refused.
 *
 * Only `add_part` with a valid part number is kept. Any other type (for example `clear_note`), and an
 * `add_part` whose value is not a part number, is counted as ignored. The caller shows the count, so a
 * model that tries to do something it should not is visible, not silent.
 */
fun allowActions(actions: List<ModelAction>): AllowedActions {
    val parts = mutableListOf<String>()
    var ignored = 0
    for (action in actions) {
        when {
            action.type == ADD_PART && PART_NUMBER.matches(action.value) -> parts += action.value
            else -> ignored++
        }
    }
    return AllowedActions(parts = parts, ignored = ignored)
}

/** A phone number like `555-010-4477`, also with dots or spaces, and with an optional `+1` in front. */
private val PHONE = Regex("""(?<!\w)(?:\+?1[-. ]?)?\d{3}[-. ]\d{3}[-. ]\d{4}(?!\w)""")

/** An email address like `name@example.com`. */
private val EMAIL = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")

/**
 * Replaces personal data in a note before the note leaves the device.
 * Phone numbers become `[phone]`, email addresses become `[email]`. Everything else is unchanged.
 * Emails are replaced first so that digits inside an address are never mistaken for a phone number.
 */
fun redact(note: String): String =
    note.replace(EMAIL, "[email]").replace(PHONE, "[phone]")
