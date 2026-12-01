package com.example.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.database.The98Database
import com.example.firebase.DeliveryStatus
import com.example.firebase.FirebaseModule
import com.example.firebase.MessageType
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class ScheduledMessageWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val scheduleId = inputData.getString(KEY_SCHEDULE_ID) ?: return Result.failure()
        val db = The98Database.getInstance(applicationContext)
        val dao = db.scheduledMessageDao()
        val scheduled = dao.getById(scheduleId) ?: return Result.success()
        if (scheduled.status != "PENDING") return Result.success()

        val authUid = FirebaseModule.auth.currentUser?.uid ?: return Result.retry()
        if (authUid != scheduled.senderId) return Result.failure()

        val firestore = FirebaseModule.firestore
        val memberUids = scheduled.memberUidsCsv.split(",").filter { it.isNotBlank() }
        if (memberUids.isEmpty()) return Result.failure()

        return try {
            val msgRef = firestore.collection("messages").document()
            val payload = mapOf(
                "chatId" to scheduled.chatId,
                "senderId" to scheduled.senderId,
                "senderName" to scheduled.senderName,
                "memberUids" to memberUids,
                "messageType" to MessageType.TEXT.name,
                "text" to scheduled.text,
                "deliveryStatus" to DeliveryStatus.SENT.name,
                "deliveredToUids" to listOf(scheduled.senderId),
                "readByUids" to listOf(scheduled.senderId),
                "edited" to false,
                "deletedForEveryone" to false,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).await()
            firestore.collection("chats").document(scheduled.chatId).update(
                mapOf(
                    "lastMessageText" to scheduled.text,
                    "lastMessageSenderId" to scheduled.senderId,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            dao.updateStatus(scheduleId, "SENT")
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_SCHEDULE_ID = "schedule_id"

        fun enqueue(context: Context, scheduleId: String, delayMillis: Long) {
            val data = Data.Builder().putString(KEY_SCHEDULE_ID, scheduleId).build()
            val request = OneTimeWorkRequestBuilder<ScheduledMessageWorker>()
                .setInitialDelay(delayMillis.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
