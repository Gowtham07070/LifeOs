package com.lifeos.app

import android.database.MatrixCursor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifeos.core.CalendarItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CalendarCaptureTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "calendar-" + UUID.randomUUID() + ".db"
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = DateTimeFormatter.ofPattern("HH:mm")
    private var db: LifeDatabase? = null

    @Before fun setup() { System.loadLibrary("sqlcipher") }
    @After fun cleanup() { db?.close(); context.deleteDatabase(name); key.fill(0) }

    private fun open(): LifeDatabase = Room.databaseBuilder(context, LifeDatabase::class.java, name)
        .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
        .addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9).build()

    @Test fun calendarRowsAreReadSafelyAndBrokenRowsSkipped() {
        val cursor = MatrixCursor(CalendarReader.INSTANCE_COLUMNS)
        cursor.addRow(arrayOf<Any?>(7L, 1_000L, 2_000L, "  Standup\n call ", 0, " Office ", 3L))
        cursor.addRow(arrayOf<Any?>(null, 1_000L, 2_000L, "No id", 0, null, 3L))
        cursor.addRow(arrayOf<Any?>(8L, 5_000L, null, null, 1, null, 4L))
        cursor.addRow(arrayOf<Any?>(9L, 9_000L, 8_000L, "Ends before it starts", 0, null, 4L))
        val items = CalendarReader.items(cursor)
        assertEquals(listOf(7L, 8L, 9L), items.map { it.eventId })
        assertEquals("Standup call", items[0].title); assertEquals("Office", items[0].location); assertFalse(items[0].allDay)
        assertEquals("Untitled event", items[1].title); assertTrue(items[1].allDay); assertEquals(5_000L, items[1].end)
        assertEquals(9_000L, items[2].end)
        val limited = MatrixCursor(CalendarReader.INSTANCE_COLUMNS).apply { repeat(5) { addRow(arrayOf<Any?>(it.toLong(), 0L, 0L, "x", 0, null, 1L)) } }
        assertEquals(2, CalendarReader.items(limited, limit = 2).size)
    }

    @Test fun addingAnEventTwiceMakesOneTaskOnItsDay() = runBlocking {
        val repo = LifeRepository(open().also { db = it })
        val begin = ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val event = CalendarItem(42, begin, begin + 90 * 60_000, "Investor call", false, "Koramangala", 1)
        assertTrue(repo.addTaskFromCalendar(event, zone, clock))
        assertFalse(repo.addTaskFromCalendar(event, zone, clock))
        val task = repo.tasks.first().single()
        assertEquals("Investor call", task.title)
        assertEquals("2026-12-15", task.dueDate)
        assertEquals("From your calendar: 10:00 to 11:30\nKoramangala", task.notes)
        assertEquals(1, repo.pending.first())
        // The next week's occurrence of the same repeating event is a separate task.
        val nextWeek = event.copy(begin = begin + 7 * 86_400_000L, end = begin + 7 * 86_400_000L + 90 * 60_000)
        assertTrue(repo.addTaskFromCalendar(nextWeek, zone, clock))
        assertEquals(setOf("2026-12-15", "2026-12-22"), repo.tasks.first().map { it.dueDate }.toSet())
    }
}
