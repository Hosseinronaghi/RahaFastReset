package ir.raha.fastreset

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

internal fun Context.local() = getSharedPreferences("local_preferences", Context.MODE_PRIVATE)

class RahaAdminReceiver : DeviceAdminReceiver() {
    private fun invalidate(context: Context) {
        val prefs = context.local()
        prefs.edit().remove("one_tap_enabled").putLong("revision", prefs.getLong("revision", 0L)+1).apply()
    }
    override fun onDisabled(context: Context, intent: Intent) = invalidate(context)
    override fun onEnabled(context: Context, intent: Intent) = invalidate(context)
}
