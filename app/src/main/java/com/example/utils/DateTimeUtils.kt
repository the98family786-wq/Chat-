package com.example.utils

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object DateTimeUtils {
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

    fun formatMessageTime(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return "Sending..."
        return timeFormat.format(date)
    }

    fun formatChatListTime(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return ""
        val now = System.currentTimeMillis()
        val diff = now - date.time
        return when {
            diff < TimeUnit.HOURS.toMillis(24) -> timeFormat.format(date)
            diff < TimeUnit.DAYS.toMillis(7) -> SimpleDateFormat("EEE", Locale.getDefault()).format(date)
            else -> dayFormat.format(date)
        }
    }

    fun formatLastSeen(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return "recently"
        val diffMin = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - date.time)
        return when {
            diffMin < 1 -> "just now"
            diffMin < 60 -> "${diffMin}m ago"
            diffMin < 1440 -> "today at ${timeFormat.format(date)}"
            else -> dateTimeFormat.format(date)
        }
    }

    fun formatEpoch(millis: Long): String {
        if (millis <= 0L) return ""
        return dateTimeFormat.format(Date(millis))
    }

    fun formatDurationSeconds(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
