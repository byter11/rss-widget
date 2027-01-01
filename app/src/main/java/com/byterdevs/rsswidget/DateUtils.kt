package com.byterdevs.rsswidget

import android.text.format.DateFormat
import org.ocpsoft.prettytime.PrettyTime
import java.util.Calendar
import java.util.Date

object DateUtils {
    fun formatDate(date: Date?, dateFormat: String, use24HourTime: Boolean = false): String {
        if (date == null || dateFormat == "off") return ""
        return if (dateFormat == "absolute") {
            formatAsTodayOrFullDate(date, use24HourTime)
        } else {
            PrettyTime().format(date)
        }
    }

    private fun formatAsTodayOrFullDate(date: Date, use24HourTime: Boolean): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { time = date }
        val timePattern = if (use24HourTime) "HH:mm" else "h:mm a"

        return if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            "Today, " + DateFormat.format(timePattern, date).toString()
        } else {
            DateFormat.format("MMM d, yyyy $timePattern", date).toString()
        }
    }
}
