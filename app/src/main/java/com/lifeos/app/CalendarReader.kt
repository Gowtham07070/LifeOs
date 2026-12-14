package com.lifeos.app

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import com.lifeos.core.CalendarAgenda
import com.lifeos.core.CalendarItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A calendar on the phone, such as a synced Google Calendar, that the owner can include or leave out. */
internal data class CalendarSource(val id:Long,val name:String,val account:String)

/**
 * Read-only access to the calendars already synced to the phone (Google Calendar included), through Android's calendar provider.
 * Needs only READ_CALENDAR: no Google sign-in, nothing is written to the calendar, and events are read live rather than copied
 * into the vault. Only time, title, all-day flag and place are read; attendees and descriptions are never queried.
 */
internal class CalendarReader(private val context:Context){
    companion object{
        private const val PREFS="calendar"
        private const val HIDDEN="hidden_calendars"
        private const val MAX_EVENTS=500
        internal val INSTANCE_COLUMNS=arrayOf(
            CalendarContract.Instances.EVENT_ID,CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,CalendarContract.Instances.ALL_DAY,CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_ID)
        /** Maps rows in [INSTANCE_COLUMNS] order. Rows with a missing id or time are skipped, never guessed. */
        internal fun items(cursor:Cursor,limit:Int=MAX_EVENTS):List<CalendarItem> = buildList{
            while(size<limit&&cursor.moveToNext()){
                if(cursor.isNull(0)||cursor.isNull(1)||cursor.isNull(6))continue
                val begin=cursor.getLong(1)
                val end=if(cursor.isNull(2))begin else cursor.getLong(2)
                add(CalendarItem(cursor.getLong(0),begin,maxOf(begin,end),CalendarAgenda.cleanTitle(cursor.getString(3)),
                    !cursor.isNull(4)&&cursor.getInt(4)==1,CalendarAgenda.cleanLocation(cursor.getString(5)),cursor.getLong(6)))
            }
        }
    }
    private val prefs get()=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    private val resolver:ContentResolver get()=context.contentResolver

    fun permitted():Boolean=context.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED

    /** Calendars the phone shows. Empty when permission is not granted. */
    suspend fun calendars():List<CalendarSource> = withContext(Dispatchers.IO){
        if(!permitted())return@withContext emptyList()
        resolver.query(CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID,CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,CalendarContract.Calendars.ACCOUNT_NAME),
            CalendarContract.Calendars.VISIBLE+"=1",null,CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)?.use{c->
            buildList{while(c.moveToNext()){if(!c.isNull(0))add(CalendarSource(c.getLong(0),c.getString(1).orEmpty().ifBlank{"Calendar"},c.getString(2).orEmpty()))}}
        }.orEmpty()
    }

    /** Calendars the owner left out. Every visible calendar is included until one is left out. */
    fun hiddenCalendars():Set<Long> = prefs.getStringSet(HIDDEN,emptySet()).orEmpty().mapNotNull{it.toLongOrNull()}.toSet()
    fun setIncluded(calendarId:Long,included:Boolean){
        val next=if(included)hiddenCalendars()-calendarId else hiddenCalendars()+calendarId
        check(prefs.edit().putStringSet(HIDDEN,next.map{it.toString()}.toSet()).commit())
    }

    /** Events from today through the next [days] days, grouped by day. Empty when permission is not granted. */
    suspend fun upcoming(now:Long=System.currentTimeMillis(),zone:ZoneId=ZoneId.systemDefault(),days:Int=CalendarAgenda.DAYS):Map<LocalDate,List<CalendarItem>> = withContext(Dispatchers.IO){
        if(!permitted())return@withContext emptyMap()
        val (from,until)=CalendarAgenda.window(now,zone,days)
        val uri=CalendarContract.Instances.CONTENT_URI.buildUpon().also{ContentUris.appendId(it,from);ContentUris.appendId(it,until)}.build()
        val hidden=hiddenCalendars()
        // Cancelled occurrences are left out; STATUS is often null for ordinary events.
        val selection=CalendarContract.Instances.VISIBLE+"=1 AND ("+CalendarContract.Instances.STATUS+" IS NULL OR "+CalendarContract.Instances.STATUS+"!="+CalendarContract.Instances.STATUS_CANCELED+")"
        val rows=resolver.query(uri,INSTANCE_COLUMNS,selection,null,CalendarContract.Instances.BEGIN+" ASC")?.use{items(it)}.orEmpty()
        CalendarAgenda.agenda(rows.filter{it.calendarId !in hidden},from,until,zone)
    }
}
