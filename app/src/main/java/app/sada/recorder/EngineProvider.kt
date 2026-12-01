package app.sada.recorder

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log
import app.sada.SadaApp
import app.sada.shell.DaemonProtocol

object EngineCallGate {
    fun accepts(callingUid: Int, method: String, hasBinder: Boolean): Boolean =
        callingUid == Process.SHELL_UID && method == DaemonProtocol.METHOD_SEND_BINDER && hasBinder
}

class EngineProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val callingUid = Binder.getCallingUid()
        // Extras other than shell are not unparceled at all
        val binder = extras?.takeIf { callingUid == Process.SHELL_UID }?.getBinder(DaemonProtocol.EXTRA_BINDER)
        if (!EngineCallGate.accepts(callingUid, method, binder != null) || binder == null) {
            Log.w(TAG, "Rejected $method from uid $callingUid")
            return null
        }
        val container = (context?.applicationContext as? SadaApp)?.container ?: return null
        container.engineLink.attach(binder, extras?.getInt(DaemonProtocol.EXTRA_PORT) ?: 0)
        return Bundle()
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        const val TAG = "SadaEngineProvider"
    }
}
