# Calendar

LifeOS reads upcoming events from calendars already synced to the phone, which includes Google Calendar, through Android's calendar provider (`CalendarReader`).

## Access and privacy
- Needs only the `READ_CALENDAR` runtime permission. There is no Google sign-in and no network call.
- Read-only: LifeOS never creates, edits or deletes calendar events.
- Only an event's time, title, all-day flag, place and calendar are read. Attendees and descriptions are never queried.
- Events are read live and are not copied into the vault. Only an event the owner turns into a task is stored, as an ordinary task.
- Without the permission every call returns an empty result; nothing crashes.

## What it returns
- `upcoming()` covers today through the next 7 days (`CalendarAgenda.DAYS`), grouped by day in the phone's time zone. All-day events come first, then by start time. An event that started before today shows on today.
- Cancelled occurrences are skipped. Rows with a missing id or time are skipped rather than guessed, and at most 500 events are read.
- Every visible calendar is included until the owner leaves one out (`setIncluded`, preference `calendar/hidden_calendars`).

## Event to task
`LifeRepository.addTaskFromCalendar` makes a task due on the event's day, with "From your calendar: 10:00 to 11:30" and the place in its notes, and queues it for sync. The task id comes from the event and the occurrence's start, so adding the same occurrence twice makes one task, and each week of a repeating event is its own task.

## Screens
The calendar list, the permission prompt and the calendar picker are screen work and are not part of this backend change.
