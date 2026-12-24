package dev.aether.feature.widgets.engine

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract

data class CalendarEventSnapshot(
    val title: String = "",
    val startMs: Long = 0L,
    val location: String = "",
    val hasPermission: Boolean = false
)

object CalendarStateReader {

    fun hasPermission(context: Context): Boolean =
        context.applicationContext.checkSelfPermission(Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun readNextEvent(context: Context): CalendarEventSnapshot {
        val appContext = context.applicationContext
        if (!hasPermission(appContext)) {
            return CalendarEventSnapshot(hasPermission = false)
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val end = now + 7L * 24L * 60L * 60L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, now)
            ContentUris.appendId(builder, end)

            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.ALL_DAY
            )
            val selection = "${CalendarContract.Instances.VISIBLE} = 1"
            val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

            appContext.contentResolver.query(
                builder.build(),
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val begin = cursor.getLong(1)
                    if (begin >= now - 60_000L) {
                        val title = cursor.getString(0).orEmpty().trim()
                        val location = cursor.getString(2).orEmpty().trim()
                        if (title.isNotEmpty()) {
                            return@runCatching CalendarEventSnapshot(
                                title = title,
                                startMs = begin,
                                location = location,
                                hasPermission = true
                            )
                        }
                    }
                }
            }
            CalendarEventSnapshot(hasPermission = true)
        }.getOrDefault(CalendarEventSnapshot(hasPermission = true))
    }
}
