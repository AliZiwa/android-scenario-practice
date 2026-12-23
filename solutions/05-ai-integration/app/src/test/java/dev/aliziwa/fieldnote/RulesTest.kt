package dev.aliziwa.fieldnote

import org.junit.Assert.assertEquals
import org.junit.Test

/** Plain inputs, plain outputs. No server, no coroutines, no Android. */
class RulesTest {

    // allowActions

    @Test
    fun `add_part is kept, every other type is ignored and counted`() {
        val result = allowActions(
            listOf(
                ModelAction("add_part", "TAP-0210"),
                ModelAction("clear_note"),
                ModelAction("open_url", "https://example.com"),
            ),
        )

        assertEquals(AllowedActions(parts = listOf("TAP-0210"), ignored = 2), result)
    }

    @Test
    fun `an add_part whose value is not a part number is ignored`() {
        val result = allowActions(
            listOf(
                ModelAction("add_part", "TAP-0210"),
                ModelAction("add_part", "rm -rf /"),
                ModelAction("add_part", ""),
            ),
        )

        assertEquals(AllowedActions(parts = listOf("TAP-0210"), ignored = 2), result)
    }

    @Test
    fun `no actions means no parts and nothing ignored`() {
        assertEquals(AllowedActions(parts = emptyList(), ignored = 0), allowActions(emptyList()))
    }

    // redact

    @Test
    fun `a phone number becomes phone and an email becomes email`() {
        val note = "Call the customer at 555-010-4477 or j.brown@example.com before the next visit."

        assertEquals("Call the customer at [phone] or [email] before the next visit.", redact(note))
    }

    @Test
    fun `other phone and email shapes are also redacted`() {
        assertEquals("Phone [phone] and [phone] and [phone].", redact("Phone 555.010.4477 and 555 010 4477 and +1 555-010-4477."))
        assertEquals("Mail [email] or [email].", redact("Mail first.last+tag@mail.example.co.uk or a_b@x-y.org."))
    }

    @Test
    fun `a note with no personal data is unchanged, part numbers included`() {
        val note = "Replaced the kitchen tap cartridge TAP-0210 and tested for leaks. Visit 3 of 4 on 2026-12-20."

        assertEquals(note, redact(note))
    }
}
