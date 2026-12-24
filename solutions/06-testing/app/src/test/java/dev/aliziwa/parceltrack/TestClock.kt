package dev.aliziwa.parceltrack

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * A clock the test moves by hand. `Clock.fixed` would do for "just now"; this one also lets a test
 * say "three minutes passed" between two fetches.
 */
class TestClock(private var now: Instant = Instant.parse("2026-12-24T10:00:00Z")) : Clock() {

    fun advance(by: Duration) {
        now = now.plus(by)
    }

    override fun instant(): Instant = now
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
}
