package com.moneytask.app.core.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Deterministic clock abstraction for financial periods, due dates, and recurrence. */
interface ClockProvider {
    fun nowInstant(): Instant
    fun today(): LocalDate
    fun zoneId(): ZoneId
    fun nowEpochMillis(): Long = nowInstant().toEpochMilli()
}

class SystemClockProvider(
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ClockProvider {
    override fun nowInstant(): Instant = Instant.now()
    override fun today(): LocalDate = LocalDate.now(zone)
    override fun zoneId(): ZoneId = zone
}
