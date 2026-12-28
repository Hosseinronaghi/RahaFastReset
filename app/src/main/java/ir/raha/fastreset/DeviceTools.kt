package ir.raha.fastreset

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import java.util.Locale
import kotlin.math.roundToInt

// This receiver never declares the wipe-data policy.
class LockReceiver : DeviceAdminReceiver()

// No event subscription, gesture injection, window content or external action endpoints.
class PowerMenuService : AccessibilityService() {
    companion object {
        private var active: PowerMenuService? = null
        internal fun available() = active != null
        internal fun showMenu() = active?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) == true
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        active = this
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: Intent?): Boolean {
        if (active === this) active = null
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        if (active === this) active = null
        super.onDestroy()
    }
}

internal class DeviceTools(private val context: Context) {
    private val dpm get() = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val locker = ComponentName(context, LockReceiver::class.java)
    fun canLock() = try { dpm.isAdminActive(locker) } catch (_: RuntimeException) { false }
    fun secure(): Boolean {
        val guard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return if (Build.VERSION.SDK_INT >= 23) guard.isDeviceSecure else guard.isKeyguardSecure
    }
    fun enrollLock() = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, locker)
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.lock_prompt))
    fun removeLock() = dpm.removeActiveAdmin(locker)
    fun lock() {
        check(canLock() && secure())
        dpm.lockNow()
    }
    fun reboot() {
        if (Build.VERSION.SDK_INT < 24) throw UnsupportedOperationException()
        check(dpm.isDeviceOwnerApp(context.packageName))
        dpm.reboot(ComponentName(context, RahaAdminReceiver::class.java))
    }
}

internal fun Context.presentation(): Context {
    val prefs = local()
    val lang = prefs.getString("language", "")
    val appearance = prefs.getString("appearance", "")
    if (lang.isNullOrEmpty() && appearance.isNullOrEmpty()) return this
    val config = Configuration(resources.configuration)
    if (lang == "fa" || lang == "en") {
        val locale = Locale.forLanguageTag(lang)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
    }
    val night = when (appearance) {
        "dark" -> Configuration.UI_MODE_NIGHT_YES
        "light" -> Configuration.UI_MODE_NIGHT_NO
        else -> null
    }
    if (night != null) config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}

// Keep the round touch target aligned with the visible button, including large text sizes.
class ResetButton(context: Context, attrs: AttributeSet) : Button(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val natural = (178 * density * resources.configuration.fontScale.coerceIn(1f,1.35f)).roundToInt()
        val size = minOf(natural, MeasureSpec.getSize(widthMeasureSpec))
        val side = (size * .115f).roundToInt()
        val exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        setPadding(side,0,side,0)
        super.onMeasure(exact,exact)
        val height = (layout?.height ?: lineHeight) + (compoundDrawables[1]?.intrinsicHeight ?: 0) + compoundDrawablePadding
        val pad = ((size - height) / 2).coerceAtLeast(0)
        setPadding(side,pad,side,pad)
        super.onMeasure(exact,exact)
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val radius = width * .5f
        val x = event.x - radius
        val y = event.y - radius
        if (x*x + y*y > radius*radius) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) return false
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        return super.dispatchTouchEvent(event)
    }
}
