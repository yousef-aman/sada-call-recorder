package app.sada.shell

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.system.Os
import android.util.Log
import java.lang.reflect.Field
import java.lang.reflect.Method

// Ported from ShizukuService.sendBinderToUserApp and IContentProviderUtils in Shizuku 13.6.0 (RikkaApps), Apache-2.0
// Runs in app_process as shell, where hidden APIs are not restricted
@SuppressLint("PrivateApi")
class BinderDelivery private constructor(
    private val getService: Method,
    private val getContentProviderExternal: Method,
    private val holderProvider: Field,
    private val removeContentProviderExternal: Method,
    private val providerCall: Method,
) {
    fun send(extras: Bundle, userId: Int): Boolean {
        val name = DaemonProtocol.AUTHORITY
        var activityManager: Any? = null
        var provider: Any? = null

        /*
         When we pass IBinder through binder (and really crossed process), the receive side (here is system_server process)
         will always get a new instance of android.os.BinderProxy.

         In the implementation of getContentProviderExternal and removeContentProviderExternal, received
         IBinder is used as the key of a HashMap. But hashCode() is not implemented by BinderProxy, so
         removeContentProviderExternal will never work.

         Luckily, we can pass null. When token is token, count will be used.
         */
        val token: IBinder? = null

        try {
            activityManager = getService.invoke(null)
            provider = getContentProviderExternal.invoke(activityManager, name, userId, token, name)
                ?.let { holderProvider.get(it) }
            if (provider == null) {
                Log.e(TAG, "provider is null $name $userId")
                return false
            }
            if (!(provider as IInterface).asBinder().pingBinder()) {
                Log.e(TAG, "provider is dead $name $userId")
                return false
            }
            val reply = callCompat(provider, null, name, DaemonProtocol.METHOD_SEND_BINDER, null, extras)
            if (reply != null) {
                Log.i(TAG, "send binder to $name in user $userId")
                return true
            }
            Log.w(TAG, "failed to send binder to $name in user $userId")
            return false
        } catch (tr: Throwable) {
            Log.e(TAG, "failed send binder to $name in user $userId", tr)
            return false
        } finally {
            if (provider != null) {
                try {
                    removeContentProviderExternal.invoke(activityManager, name, token, userId)
                } catch (tr: Throwable) {
                    Log.w(TAG, "removeContentProviderExternal", tr)
                }
            }
        }
    }

    private fun callCompat(
        provider: Any,
        callingPkg: String?,
        authority: String,
        method: String,
        arg: String?,
        extras: Bundle,
    ): Bundle? = providerCall.invoke(
        provider,
        AttributionSource.Builder(Os.getuid()).setPackageName(callingPkg).build(),
        authority,
        method,
        arg,
        extras,
    ) as Bundle?

    companion object {
        private const val TAG = "SadaDelivery"

        fun resolve(): BinderDelivery {
            val activityManager = type("android.app.IActivityManager")
            val int = Int::class.javaPrimitiveType!!
            return BinderDelivery(
                method(type("android.app.ActivityManager"), "getService"),
                method(activityManager, "getContentProviderExternal", String::class.java, int, IBinder::class.java, String::class.java),
                field(type("android.app.ContentProviderHolder"), "provider"),
                method(activityManager, "removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, int),
                method(
                    type("android.content.IContentProvider"),
                    "call",
                    AttributionSource::class.java,
                    String::class.java,
                    String::class.java,
                    String::class.java,
                    Bundle::class.java,
                ),
            )
        }

        private fun type(name: String): Class<*> = Class.forName(name)

        private fun method(owner: Class<*>, name: String, vararg params: Class<*>): Method = try {
            owner.getMethod(name, *params)
        } catch (e: NoSuchMethodException) {
            throw NoSuchMethodException("${owner.name}.$name(${params.joinToString { it.name }})")
        }

        private fun field(owner: Class<*>, name: String): Field = try {
            owner.getField(name)
        } catch (e: NoSuchFieldException) {
            throw NoSuchFieldException("${owner.name}.$name")
        }
    }
}
