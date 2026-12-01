package app.sada.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.PhoneLookup
import android.util.Log

data class CallLogEntry(val number: String?, val cachedName: String?, val type: Int, val dateMs: Long, val durationSec: Long)

class CallLogReader(context: Context) {
    private val context = context.applicationContext

    fun since(epochMs: Long): List<CallLogEntry> {
        if (!granted(Manifest.permission.READ_CALL_LOG)) return emptyList()
        val projection = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
        )
        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                "${CallLog.Calls.DATE} >= ?",
                arrayOf(epochMs.toString()),
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            CallLogEntry(
                                number = cursor.getString(0),
                                cachedName = cursor.getString(1),
                                type = cursor.getInt(2),
                                dateMs = cursor.getLong(3),
                                durationSec = cursor.getLong(4),
                            ),
                        )
                    }
                }
            } ?: emptyList()
        } catch (e: SecurityException) {
            Log.w(TAG, "Call log read denied", e)
            emptyList()
        }
    }

    fun lookupName(number: String): String? {
        if (number.isBlank() || !granted(Manifest.permission.READ_CONTACTS)) return null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return try {
            context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Contact lookup denied", e)
            null
        }
    }

    private fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "SadaCallLog"
    }
}
