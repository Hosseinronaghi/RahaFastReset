package ir.raha.fastreset

import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowAlertDialog
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ScreenTest {
    private class Probe : Policy, Journal {
        override var pending: Status? = null
        var state = Snapshot(Status.ADMIN,true)
        var count = 0
        var revokes = 0
        override fun read() = state
        override fun submit(role: Status) { count++ }
        override fun remove() { revokes++ }
    }
    private val probe = Probe()
    private lateinit var harness: ActivityController<MainActivity>
    private lateinit var screen: MainActivity
    private fun start() {
        harness = Robolectric.buildActivity(MainActivity::class.java).create()
        screen = harness.get()
        val field=MainActivity::class.java.getDeclaredField("controller")
        field.isAccessible=true
        field.set(screen,ResetController(probe,probe))
        harness.start().resume().visible()
        idle()
    }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun primary() = screen.findViewById<Button>(R.id.primary_button)
    private fun toggle() = screen.findViewById<Switch>(R.id.one_tap)
    private fun dialog() = ShadowAlertDialog.getLatestAlertDialog()
    private fun choose(button:Int) {
        assertTrue(dialog().isShowing)
        dialog().getButton(button).performClick()
        idle()
    }

    @Test fun regularCancelAndConfirm() {
        start()
        primary().performClick()
        assertEquals(0,probe.count)
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(0,probe.count)
        primary().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        assertEquals(1,probe.count)
        assertEquals(screen.getString(R.string.ack),primary().text.toString())
        primary().performClick()
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(1,probe.count)
    }

    @Test fun oneTapRequiresConsentAndLocksAfterOne() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertFalse(toggle().isChecked)
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        assertTrue(toggle().isChecked)
        assertEquals(0,probe.count)
        primary().performClick()
        assertEquals(1,probe.count)
        assertEquals(Status.SUBMITTED,probe.pending)
    }

    @Test fun oneTapTimesOutAndDoesNotSurvivePause() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        shadowOf(Looper.getMainLooper()).idleFor(61,TimeUnit.SECONDS)
        assertFalse(toggle().isChecked)
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        harness.pause().resume()
        assertFalse(toggle().isChecked)
        assertEquals(0,probe.count)
    }

    @Test fun pendingRemovalAndCallback() {
        start()
        screen.findViewById<Button>(R.id.disable_admin_button).performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        assertEquals(1,probe.revokes)
        assertEquals(View.GONE, primary().visibility)
        probe.state=Snapshot(Status.NEEDS_ADMIN)
        shadowOf(Looper.getMainLooper()).idleFor(600,TimeUnit.MILLISECONDS)
        assertEquals(screen.getString(R.string.enable_admin), primary().text.toString())
        assertEquals(View.GONE, screen.findViewById<View>(R.id.options).visibility)
        assertEquals(0,probe.count)
    }

    @Test fun changedAccessBeforeConfirmation() {
        start()
        primary().performClick()
        probe.state=Snapshot(Status.OTHER_USER)
        choose(AlertDialog.BUTTON_POSITIVE)
        assertEquals(0,probe.count)
        assertEquals(View.GONE, primary().visibility)
    }

    @Test @Config(qualifiers="fa-rIR-ldrtl-w320dp-h600dp-night") fun persianBlocked() {
        probe.state=Snapshot(Status.RESTRICTED)
        start()
        assertEquals("محدودیت مدیریتی",screen.findViewById<TextView>(R.id.status).text.toString())
        assertEquals(View.GONE,primary().visibility)
        assertEquals(View.GONE,screen.findViewById<View>(R.id.options).visibility)
    }

    @Test fun disablingOneTapRestoresConfirmation() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        toggle().performClick()
        assertFalse(toggle().isChecked)
        primary().performClick()
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(0,probe.count)
    }

    @Test fun previousConsentIsDiscarded() {
        val app=org.robolectric.RuntimeEnvironment.getApplication()
        app.local().edit().putBoolean("one_tap_enabled",true).commit()
        start()
        assertFalse(screen.local().contains("one_tap_enabled"))
        assertFalse(toggle().isChecked)
        assertEquals(0,probe.count)
    }

    @Test fun roleCallbackDisarms() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        assertTrue(toggle().isChecked)
        probe.state=Snapshot(Status.NEEDS_ADMIN)
        RahaAdminReceiver().onDisabled(screen,android.content.Intent())
        idle()
        assertFalse(toggle().isChecked)
        assertEquals(View.GONE,screen.findViewById<View>(R.id.options).visibility)
        assertEquals(0,probe.count)
    }

    @Test fun managedOwnerCannotBeRemovedAndNoAutoRequests() {
        probe.state=Snapshot(Status.OWNER,true,true)
        start()
        assertEquals(View.GONE,screen.findViewById<View>(R.id.disable_admin_button).visibility)
        harness.pause().resume()
        idle()
        assertEquals(0,probe.count)
        assertEquals(0,probe.revokes)
    }

    private fun tap(id: Int) {
        screen.findViewById<View>(id).performClick()
        idle()
    }

    @Test fun accountsReviewNeverInfersRemovalOrResets() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        tap(R.id.accounts_button)
        assertFalse(toggle().isChecked)
        choose(AlertDialog.BUTTON_POSITIVE)
        assertEquals(android.provider.Settings.ACTION_SYNC_SETTINGS,shadowOf(screen).nextStartedActivity.action)
        harness.pause().resume()
        idle()
        choose(AlertDialog.BUTTON_POSITIVE)
        assertFalse(toggle().isChecked)
        assertNull(probe.pending)
        assertEquals(0,probe.count)
    }

    @Test fun disabledPowerServiceRequiresOptIn() {
        start()
        assertFalse(PowerMenuService.available())
        tap(R.id.power_button)
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertNull(shadowOf(screen).nextStartedActivity)
        tap(R.id.restart_button)
        choose(AlertDialog.BUTTON_POSITIVE)
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS,shadowOf(screen).nextStartedActivity.action)
        assertEquals(0,probe.count)
    }

    @Test fun lockPolicyIsSeparateFromResetPolicy() {
        start()
        val lock = DeviceTools(screen).enrollLock()
        val reset = screen.enrollment()
        val key = android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN
        assertNotEquals(lock.getParcelableExtra(key, android.content.ComponentName::class.java),reset.getParcelableExtra(key, android.content.ComponentName::class.java))
        assertEquals(android.content.ComponentName(screen,LockReceiver::class.java),lock.getParcelableExtra(key, android.content.ComponentName::class.java))
        tap(R.id.lock_button)
        choose(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(0,probe.count)
        assertEquals(0,probe.revokes)
    }

    @Test fun managedRestartRequiresFreshRole() {
        probe.state=Snapshot(Status.OWNER,true,true)
        start()
        tap(R.id.restart_button)
        probe.state=Snapshot(Status.NEEDS_ADMIN)
        choose(AlertDialog.BUTTON_POSITIVE)
        assertTrue(dialog().isShowing)
        assertNull(shadowOf(screen).nextStartedActivity)
        assertEquals(0,probe.count)
        assertEquals(View.GONE,screen.findViewById<View>(R.id.options).visibility)
    }

    @Test fun enteringSettingsCancelsOneTapAndShowsLanguage() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        tap(R.id.options_button)
        assertFalse(toggle().isChecked)
        assertEquals(screen.getString(R.string.language),dialog().listView.adapter.getItem(0).toString())
        assertEquals(0,probe.count)
    }

    @Test fun manualPersianAndDark() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        app.local().edit().putString("language","fa").putString("appearance","dark").commit()
        start()
        assertEquals("ریست کارخانه‌ای",primary().text.toString())
        assertEquals(View.LAYOUT_DIRECTION_RTL,screen.resources.configuration.layoutDirection)
        assertEquals(0x20,screen.resources.configuration.uiMode and 0x30)
        assertEquals("قفل فوری",screen.getString(R.string.lock))
        assertTrue(screen.findViewById<TextView>(R.id.build_variant).text.contains("۱.۲.۰"))
    }

    @Test @Config(qualifiers="fa-rIR-ldrtl-night") fun manualEnglishAndLight() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        app.local().edit().putString("language","en").putString("appearance","light").commit()
        start()
        assertEquals("Factory reset",primary().text.toString())
        assertEquals(View.LAYOUT_DIRECTION_LTR,screen.resources.configuration.layoutDirection)
        assertEquals(0x10,screen.resources.configuration.uiMode and 0x30)
    }

    @Test fun timerAndRoundCorners() {
        start()
        toggle().performClick()
        choose(AlertDialog.BUTTON_POSITIVE)
        shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.SECONDS)
        assertTrue(screen.findViewById<TextView>(R.id.consent_info).text.contains("58"))
        val button=primary()
        assertTrue(button.width > 0)
        assertEquals(button.width,button.height)
        val down=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_DOWN,1f,1f,0)
        assertFalse(button.dispatchTouchEvent(down))
        down.recycle()
        assertEquals(0,probe.count)
    }
}
