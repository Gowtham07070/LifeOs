package com.lifeos.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** One occurrence of a calendar event, read-only. Attendees and descriptions are never read. */
data class CalendarItem(
    val eventId: Long,
    val begin: Long,
    val end: Long,
    val title: String,
    val allDay: Boolean,
    val location: String,
    val calendarId: Long,
)

object CalendarAgenda {
    const val DAYS = 7
    const val MAX_TITLE = 200
    const val MAX_LOCATION = 200
    const val UNTITLED = "Untitled event"
    private val spaces = Regex("\\s+")

    /** From the start of today, in the person's zone, to the start of the day [days] later. */
    fun window(now: Long, zone: ZoneId, days: Int = DAYS): Pair<Long, Long> {
        require(days in 1..31)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return today.atStartOfDay(zone).toInstant().toEpochMilli() to today.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun cleanTitle(raw: String?): String = raw.orEmpty().replace(spaces, " ").trim().take(MAX_TITLE).trim().ifEmpty { UNTITLED }
    fun cleanLocation(raw: String?): String = raw.orEmpty().replace(spaces, " ").trim().take(MAX_LOCATION).trim()

    /** Android stores all-day events at UTC midnight, so their day is read in UTC; timed events use the person's zone. */
    fun day(item: CalendarItem, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(item.begin).atZone(if (item.allDay) ZoneOffset.UTC else zone).toLocalDate()

    /**
     * Sorted, de-duplicated items that overlap the window, grouped by start day. An item that began before the window
     * (a late-night event or a multi-day leave still running) is listed on the window's first day. All-day items come first each day.
     */
    fun agenda(items: List<CalendarItem>, from: Long, until: Long, zone: ZoneId): Map<LocalDate, List<CalendarItem>> {
        require(from < until)
        val first = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        fun shown(item: CalendarItem) = maxOf(day(item, zone), first)
        return items.asSequence()
            .filter { it.end >= it.begin && it.begin < until && (it.end > from || (it.end == it.begin && it.begin >= from)) }
            .distinctBy { it.eventId to it.begin }
            .sortedWith(compareBy<CalendarItem>({ shown(it) }, { !it.allDay }, { it.begin }, { it.title }, { it.eventId }))
            .groupBy { shown(it) }
    }

    /** Same occurrence, same id: turning an event into a task twice gives one task. */
    fun taskId(item: CalendarItem): String = UUID.nameUUIDFromBytes("calendar:${item.eventId}:${item.begin}".toByteArray(Charsets.UTF_8)).toString()

    /** Task notes for an event: its time (or "All day") and place. */
    fun taskNotes(item: CalendarItem, zone: ZoneId, time: DateTimeFormatter): String {
        val start = Instant.ofEpochMilli(item.begin).atZone(zone)
        val end = Instant.ofEpochMilli(item.end).atZone(zone)
        val whenText = if (item.allDay) "All day" else start.format(time) + (if (item.end > item.begin) " to " + end.format(time) else "")
        return listOf("From your calendar: $whenText", item.location).filter { it.isNotBlank() }.joinToString("\n")
    }
}
