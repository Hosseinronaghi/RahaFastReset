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
}
