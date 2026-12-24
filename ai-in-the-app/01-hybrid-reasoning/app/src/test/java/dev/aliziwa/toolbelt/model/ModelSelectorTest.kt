package dev.aliziwa.toolbelt.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelSelectorTest {

    @Test
    fun `key and network means frontier`() {
        assertEquals(Backend.FRONTIER, chooseBackend(hasApiKey = true, online = true, modelFileExists = true).backend)
        assertEquals(Backend.FRONTIER, chooseBackend(hasApiKey = true, online = true, modelFileExists = false).backend)
    }

    @Test
    fun `offline with a model file means on-device, even with a key`() {
        val choice = chooseBackend(hasApiKey = true, online = false, modelFileExists = true)

        assertEquals(Backend.ON_DEVICE, choice.backend)
        assertEquals("Offline, so the on-device model runs instead of the API.", choice.reason)
    }

    @Test
    fun `no key with a model file means on-device`() {
        assertEquals(Backend.ON_DEVICE, chooseBackend(hasApiKey = false, online = true, modelFileExists = true).backend)
    }

    @Test
    fun `nothing available means the demo script`() {
        assertEquals(Backend.DEMO, chooseBackend(hasApiKey = false, online = true, modelFileExists = false).backend)
        assertEquals(Backend.DEMO, chooseBackend(hasApiKey = true, online = false, modelFileExists = false).backend)
        assertEquals(Backend.DEMO, chooseBackend(hasApiKey = false, online = false, modelFileExists = false).backend)
    }

    @Test
    fun `every choice has a reason the screen can show`() {
        for (key in listOf(true, false)) for (online in listOf(true, false)) for (file in listOf(true, false)) {
            assert(chooseBackend(key, online, file).reason.isNotBlank())
        }
    }
}
