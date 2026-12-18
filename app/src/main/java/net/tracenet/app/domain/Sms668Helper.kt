package net.tracenet.app.domain

import android.content.Context
import android.provider.Telephony
import android.telephony.SmsManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class Sms668SendResult(
    val dispatched: Boolean,
    val message: String
)

data class Sms668Reply(
    val found: Boolean,
    val body: String,
    val timestamp: Long
)

@Singleton
class Sms668Helper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun sendCnicTo668(digitsOnlyCnic: String): Sms668SendResult {
        return runCatching {
            val smsManager = context.getSystemService(SmsManager::class.java)
                ?: return Sms668SendResult(false, "SmsManager unavailable on this device")
            smsManager.sendTextMessage("668", null, digitsOnlyCnic, null, null)
            Sms668SendResult(true, "Dispatched CNIC ($digitsOnlyCnic) to 668")
        }.getOrElse { err ->
            Sms668SendResult(false, err.message ?: "Failed to dispatch 668 SMS")
        }
    }

    fun readLatest668Reply(): Sms668Reply {
        return runCatching {
            val uri = Telephony.Sms.Inbox.CONTENT_URI
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            context.contentResolver.query(
                uri,
                projection,
                "${Telephony.Sms.ADDRESS} LIKE ?",
                arrayOf("%668%"),
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val body = cursor.getString(cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)).orEmpty()
                    val date = cursor.getLong(cursor.getColumnIndexOrThrow(Telephony.Sms.DATE))
                    return@runCatching Sms668Reply(found = true, body = body, timestamp = date)
                }
            }
            Sms668Reply(found = false, body = "No 668 reply message in inbox yet", timestamp = 0L)
        }.getOrElse { err ->
            Sms668Reply(found = false, body = err.message ?: "Unable to read SMS inbox", timestamp = 0L)
        }
    }
}
