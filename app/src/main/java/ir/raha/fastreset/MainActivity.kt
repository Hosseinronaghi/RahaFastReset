package ir.raha.fastreset

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var controller: ResetController
    private lateinit var primary: Button
    private lateinit var toggle: Switch
    private lateinit var disable: Button
    private var dialog: AlertDialog? = null
    private var syncingToggle = false
    private var polls = 0
    private var lastWarning = -3000L
    private var lastSubmit = -1000L
    private val expire = Runnable { controller.disarm(); render() }
    private val poll = Runnable { if (controller.foreground) update() }
    private val onRoleChange = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "revision" && controller.foreground) {
            dialog?.dismiss()
            controller.disarm()
            update()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        local().edit().remove("one_tap_enabled").apply()
        controller = ResetController(AndroidPolicy(this), LocalJournal(this))
        primary = findViewById(R.id.primary_button)
        toggle = findViewById(R.id.one_tap)
        disable = findViewById(R.id.disable_admin_button)
        val build = getString(R.string.build_info, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE)
        findViewById<TextView>(R.id.build_variant).text =
            if (java.text.DecimalFormatSymbols.getInstance().zeroDigit == '۰')
                build.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
            else build
        if (Build.VERSION.SDK_INT >= 26) applyFont(window.decorView, resources.getFont(R.font.vazirmatn))
        primary.setOnClickListener { if (interactive()) handlePrimary() }
        toggle.setOnCheckedChangeListener { _, enabling ->
            if (syncingToggle) return@setOnCheckedChangeListener
            controller.disarm()
            render()
            if (enabling && interactive()) {
                val expected = controller.view
                ask(R.string.one_tap_title, R.string.one_tap_message, R.string.enable_one_tap) {
                    if (!controller.enable(expected)) error(R.string.changed)
                    handler.removeCallbacks(expire)
                    handler.postDelayed(expire, 60_000)
                    render()
                }
            }
        }
        disable.setOnClickListener {
            if (!interactive()) return@setOnClickListener
            val expected = controller.view
            controller.disarm()
            render()
            ask(R.string.disable_title, R.string.disable_message, R.string.disable_admin) {
                primary.isEnabled = false
                val outcome = controller.revoke(expected)
                polls = 0
                update()
                if (outcome != Result.REMOVING) error(R.string.remove_error)
            }
        }
        findViewById<Button>(R.id.settings_button).setOnClickListener {
            if (interactive()) open(Intent(Settings.ACTION_SETTINGS), R.string.settings_error)
        }
    }

    private fun applyFont(v: View, font: Typeface) {
        if (v is TextView) v.setTypeface(font, v.typeface?.style ?: Typeface.NORMAL)
        if (v is ViewGroup) for (i in 0 until v.childCount) applyFont(v.getChildAt(i), font)
    }

    override fun onResume() {
        super.onResume()
        controller.foreground = true
        local().registerOnSharedPreferenceChangeListener(onRoleChange)
        polls = 0
        update()
    }

    override fun onPause() {
        controller.foreground = false
        local().unregisterOnSharedPreferenceChangeListener(onRoleChange)
        handler.removeCallbacksAndMessages(null)
        dialog?.dismiss()
        render()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dialog?.dismiss()
        controller.disarm()
        render()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::controller.isInitialized && controller.armed) {
            controller.disarm()
            render()
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (covered(event)) {
            if (::controller.isInitialized) { controller.disarm(); render() }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun covered(event: MotionEvent): Boolean {
        val blocked = event.flags and MotionEvent.FLAG_WINDOW_IS_OBSCURED != 0 ||
            (Build.VERSION.SDK_INT >= 29 && event.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED != 0)
        if (blocked && SystemClock.elapsedRealtime() - lastWarning > 2000L) {
            lastWarning = SystemClock.elapsedRealtime()
            Toast.makeText(this, R.string.covered, Toast.LENGTH_SHORT).show()
        }
        return blocked
    }

    private fun interactive() = controller.foreground && !isFinishing && dialog == null

    private fun open(intent: Intent, failure: Int) {
        controller.disarm()
        render()
        try { startActivity(intent) } catch (_: RuntimeException) { error(failure) }
    }

    private fun update() {
        handler.removeCallbacks(poll)
        controller.refresh()
        render()
        if (controller.view.status == Status.REMOVING && polls++ < 8)
            handler.postDelayed(poll, 500)
    }

    private fun render() {
        val state = controller.view
        val ready = state.status.ready
        val (title, info) = when (state.status) {
            Status.ADMIN -> R.string.ready to R.string.ready_description
            Status.OWNER -> R.string.ready_owner to R.string.ready_description
            Status.NEEDS_ADMIN -> R.string.admin_missing to R.string.admin_instructions
            Status.OWNER_REQUIRED -> R.string.owner_missing to R.string.owner_info
            Status.OTHER_USER -> R.string.not_primary to R.string.not_primary_info
            Status.RESTRICTED -> R.string.restriction to R.string.restricted_info
            Status.UNSUPPORTED -> R.string.not_supported to R.string.unsupported_info
            Status.UNKNOWN -> R.string.unknown to R.string.unknown_info
            Status.SUBMITTED -> R.string.sent to R.string.sent_info
            Status.REMOVING -> R.string.removing to R.string.removing_info
        }
        findViewById<TextView>(R.id.status).setText(title)
        findViewById<TextView>(R.id.description).setText(info)
        val armed = controller.armed
        val label = when {
            armed -> R.string.armed
            ready -> R.string.reset_button
            state.status == Status.NEEDS_ADMIN -> R.string.enable_admin
            state.status == Status.SUBMITTED -> R.string.ack
            else -> null
        }
        primary.visibility = if (label == null) View.GONE else View.VISIBLE
        primary.isEnabled = label != null && controller.foreground
        primary.setBackgroundResource(if (ready) R.drawable.danger else R.drawable.normal)
        if (label != null) primary.setText(label)
        syncingToggle = true
        toggle.isChecked = armed
        syncingToggle = false
        findViewById<View>(R.id.options).visibility = if (ready) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.consent_info).setText(if (armed) R.string.armed_info else R.string.one_tap_info)
        disable.visibility = if (state.admin && !state.owner && state.status != Status.REMOVING)
            View.VISIBLE else View.GONE
    }

    private fun handlePrimary() {
        val expected = controller.view
        when (expected.status) {
            Status.NEEDS_ADMIN -> open(enrollment(), R.string.access_error)
            Status.SUBMITTED -> ask(R.string.ack, R.string.ack_info, R.string.clear) {
                try { controller.acknowledge(expected) } catch (_: RuntimeException) { error(R.string.storage_error) }
                update()
            }
            Status.OWNER, Status.ADMIN -> {
                if (controller.armed && toggle.isChecked && primary.text == getString(R.string.armed))
                    submit(expected, false)
                else {
                    controller.disarm()
                    render()
                    ask(R.string.final_title, R.string.final_message, R.string.erase_now) { submit(expected, true) }
                }
            }
            else -> update()
        }
    }

    private fun submit(expected: Snapshot, confirmed: Boolean) {
        val time = SystemClock.elapsedRealtime()
        if (time - lastSubmit < 1000) return
        lastSubmit = time
        primary.isEnabled = false
        val result = controller.request(expected, confirmed)
        update()
        when (result) {
            Result.DENIED -> error(R.string.denied)
            Result.STORAGE -> error(R.string.storage_error)
            Result.BLOCKED -> error(R.string.changed)
            else -> Unit
        }
    }

    private fun error(message: Int) = ask(R.string.error, message, R.string.ok, null)

    private fun ask(title: Int, message: Int, positive: Int, action: (() -> Unit)?) {
        if (!interactive()) return
        val box = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton(positive, null).apply {
                if (action != null) setNegativeButton(R.string.cancel, null)
            }.create()
        dialog = box
        box.setOnDismissListener { if (dialog === box) dialog = null }
        box.show()
        box.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            filterTouchesWhenObscured = true
            setOnTouchListener { _, event -> covered(event) }
            setOnClickListener {
                if (dialog === box && controller.foreground && !isFinishing) {
                    isEnabled = false
                    dialog = null
                    box.dismiss()
                    action?.invoke()
                }
            }
        }
    }
}
