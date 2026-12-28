package ir.raha.fastreset

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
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
    private val tick = object : Runnable {
        override fun run() {
            if (!controller.foreground) return
            if (!controller.armed) {
                controller.disarm()
                render()
                return
            }
            findViewById<TextView>(R.id.consent_info).text =
                digits(getString(R.string.countdown, controller.secondsLeft))
            handler.postDelayed(this, 1000)
        }
    }
    private val tools by lazy { DeviceTools(this) }
    private var reviewing = false
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.presentation())

    @Suppress("DEPRECATION")
    private fun digits(value: String) = if (resources.configuration.locale.language == "fa")
        value.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
    else value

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
        findViewById<TextView>(R.id.build_variant).text = digits(build)
        val body = findViewById<View>(R.id.content)
        body.layoutDirection = resources.configuration.layoutDirection
        if (resources.configuration.screenWidthDp > 560) body.layoutParams.width = dp(560)
        if (Build.VERSION.SDK_INT >= 26) applyFont(window.decorView, resources.getFont(R.font.vazirmatn))
        reviewing = savedInstanceState?.getBoolean("reviewing") == true
        primary.setOnClickListener {
            if (interactive()) {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                handlePrimary()
            }
        }
        bind(R.id.options_button) { settings() }
        bind(R.id.accounts_button) {
            ask(R.string.accounts, R.string.accounts_guide, R.string.accounts_open) {
                reviewing = true
                try { startActivity(Intent(Settings.ACTION_SYNC_SETTINGS)) }
                catch (_: RuntimeException) {
                    reviewing = false
                    open(Intent(Settings.ACTION_SETTINGS), R.string.settings_error)
                }
            }
        }
        bind(R.id.power_button) { power() }
        bind(R.id.restart_button) {
            val expected = controller.refresh()
            if (direct(expected)) {
                ask(R.string.restart, R.string.restart_confirm, R.string.restart) {
                    if (controller.refresh() != expected) error(R.string.changed)
                    else safely { tools.reboot() }
                    render()
                }
            } else power()
        }
        bind(R.id.lock_button) {
            safely {
                when {
                    !tools.secure() -> ask(R.string.lock, R.string.lock_secure, R.string.settings) {
                        open(Intent(Settings.ACTION_SECURITY_SETTINGS), R.string.settings_error)
                    }
                    !tools.canLock() -> ask(R.string.lock, R.string.lock_prompt, R.string.lock_allow) {
                        open(tools.enrollLock(), R.string.access_error)
                    }
                    else -> tools.lock()
                }
            }
        }
        toggle.setOnCheckedChangeListener { _, enabling ->
            if (syncingToggle) return@setOnCheckedChangeListener
            controller.disarm()
            render()
            if (enabling && interactive()) {
                val expected = controller.view
                ask(R.string.one_tap_title, R.string.one_tap_message, R.string.enable_one_tap) {
                    if (!controller.enable(expected)) error(R.string.changed)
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
        bind(R.id.settings_button) {
            if (interactive()) open(Intent(Settings.ACTION_SETTINGS), R.string.settings_error)
        }
    }

    private fun direct(snapshot: Snapshot) = Build.VERSION.SDK_INT >= 24 &&
        snapshot.status == Status.OWNER && snapshot.owner && snapshot.admin

    private fun safely(action: () -> Unit) {
        try { action() } catch (_: RuntimeException) { error(R.string.denied) }
    }

    private fun bind(id: Int, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener {
            if (interactive()) {
                controller.disarm()
                render()
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                it.animate().scaleX(.98f).scaleY(.98f).setDuration(65).withEndAction {
                    it.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                }.start()
                action()
            }
        }
    }

    private fun power() {
        if (PowerMenuService.available()) {
            safely { if (!PowerMenuService.showMenu()) error(R.string.check_power) }
        } else ask(R.string.power, R.string.power_enable, R.string.access) {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.string.settings_error)
        }
    }

    private fun settings() {
        val entries = mutableListOf(R.string.language, R.string.theme, R.string.warning_title, R.string.power_disable)
        if (tools.canLock()) entries.add(R.string.lock_remove)
        listDialog(R.string.app_options, entries.map { getString(it) }) { pos ->
            when(entries[pos]) {
                R.string.language -> preference("language", R.string.language, listOf("", "fa", "en"),
                    listOf(getString(R.string.auto_language), "فارسی", "English"))
                R.string.theme -> preference("appearance", R.string.theme, listOf("", "light", "dark"),
                    listOf(getString(R.string.theme_auto),getString(R.string.theme_light),getString(R.string.theme_dark)))
                R.string.warning_title -> ask(R.string.warning_title,R.string.safety_notice,R.string.ok,null)
                R.string.power_disable -> open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.string.settings_error)
                R.string.lock_remove -> ask(R.string.lock_remove,R.string.lock_remove_info,R.string.lock_remove) {
                    safely { tools.removeLock() }
                    handler.postDelayed(poll, 600)
                }
            }
        }
    }

    private fun preference(key: String, title: Int, values: List<String>, labels: List<String>) {
        val selected = values.indexOf(local().getString(key, ""))
        listDialog(title, labels, selected) { pos ->
            if (selected != pos) {
                local().edit().putString(key, values[pos]).apply()
                recreate()
            }
        }
    }

    private fun listDialog(title: Int, labels: List<String>, selected: Int = -1, choose: (Int) -> Unit) {
        if (!interactive()) return
        val builder = AlertDialog.Builder(this).setTitle(title).setNegativeButton(R.string.close,null)
        val click = android.content.DialogInterface.OnClickListener { box, index ->
            if (dialog === box && controller.foreground && !isFinishing) {
                dialog = null
                box.dismiss()
                choose(index)
            }
        }
        if (selected >= 0) builder.setSingleChoiceItems(labels.toTypedArray(),selected,click)
        else builder.setItems(labels.toTypedArray(),click)
        showBox(builder.create())
    }

    private fun showBox(box: AlertDialog) {
        dialog = box
        box.setOnDismissListener { if (dialog === box) dialog = null }
        box.show()
        box.window?.decorView?.let {
            it.layoutDirection = resources.configuration.layoutDirection
            if (Build.VERSION.SDK_INT >= 26) applyFont(it, resources.getFont(R.font.vazirmatn))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("reviewing", reviewing)
        super.onSaveInstanceState(outState)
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
        if (reviewing) {
            reviewing = false
            ask(R.string.accounts_return, R.string.accounts_result, R.string.ok, null)
        }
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
        findViewById<View>(R.id.orbit).visibility = primary.visibility
        findViewById<TextView>(R.id.restart_note).setText(if (direct(state)) R.string.restart_direct else R.string.restart_note)
        if (!armed) findViewById<TextView>(R.id.lock_note).setText(if (tools.canLock()) R.string.lock_note else R.string.lock_setup)
        if (label != null) primary.setText(label)
        syncingToggle = true
        toggle.isChecked = armed
        syncingToggle = false
        findViewById<View>(R.id.options).visibility = if (ready) View.VISIBLE else View.GONE
        handler.removeCallbacks(tick)
        findViewById<TextView>(R.id.consent_info).text = if (armed)
            digits(getString(R.string.countdown, controller.secondsLeft)) else getString(R.string.one_tap_info)
        if (armed) handler.postDelayed(tick, 1000)
        findViewById<TextView>(R.id.description).apply {
            setText(if (armed) R.string.armed_info else info)
            @Suppress("DEPRECATION")
            setTextColor(resources.getColor(if (armed) R.color.warn else R.color.muted))
        }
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
        showBox(box)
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
