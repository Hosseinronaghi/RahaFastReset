package ir.raha.fastreset

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.os.UserManager

internal enum class Status {
    UNKNOWN, UNSUPPORTED, OTHER_USER, RESTRICTED, NEEDS_ADMIN, OWNER_REQUIRED,
    ADMIN, OWNER, REMOVING, SUBMITTED;
    val ready get() = this == ADMIN || this == OWNER
}
internal data class Snapshot(
    val status: Status, val admin: Boolean = false, val owner: Boolean = false,
    val revision: Long = 0L
)
internal fun eligibility(api: Int, target: Int, systemUser: Boolean?, admin: Boolean,
                         owner: Boolean, restricted: Boolean): Status = when {
    api < 23 || systemUser == null -> Status.UNSUPPORTED
    !systemUser -> Status.OTHER_USER
    restricted -> Status.RESTRICTED
    owner && !admin -> Status.UNKNOWN
    owner -> Status.OWNER
    api >= 34 && target >= 34 -> Status.OWNER_REQUIRED
    admin -> Status.ADMIN
    else -> Status.NEEDS_ADMIN
}

internal interface Policy {
    fun read(): Snapshot
    fun submit(role: Status)
    fun remove()
}
internal class AndroidPolicy(private val context: Context) : Policy {
    private val policy get() = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val component = ComponentName(context, RahaAdminReceiver::class.java)
    override fun read(): Snapshot {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN))
            return Snapshot(Status.UNSUPPORTED)
        val dpm = policy ?: return Snapshot(Status.UNKNOWN)
        val users = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return Snapshot(Status.UNKNOWN)
        val api = Build.VERSION.SDK_INT
        val system = if (Build.VERSION.SDK_INT >= 23) users.isSystemUser else null
        val active = dpm.isAdminActive(component)
        val owner = dpm.isDeviceOwnerApp(context.packageName)
        val restricted = users.hasUserRestriction(UserManager.DISALLOW_FACTORY_RESET)
        val state = eligibility(api, context.applicationInfo.targetSdkVersion, system, active, owner, restricted)
        return Snapshot(state, active, owner, context.local().getLong("revision", 0))
    }

    @Suppress("DEPRECATION")
    override fun submit(role: Status) {
        val dpm = checkNotNull(policy)
        check(role.ready)
        if (role == Status.OWNER && Build.VERSION.SDK_INT >= 34) dpm.wipeDevice(0)
        else dpm.wipeData(0)
    }

    override fun remove() = checkNotNull(policy).removeActiveAdmin(component)
}

internal fun Context.enrollment(): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, RahaAdminReceiver::class.java))
    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation))

internal interface Journal {
    var pending: Status?
}
internal class LocalJournal(context: Context) : Journal {
    private val prefs = context.local()
    override var pending: Status?
        get() = when (prefs.getString("pending", null)) {
            null -> null
            "REMOVING" -> Status.REMOVING
            else -> Status.SUBMITTED
        }
        set(value) {
            // Persist a barrier before crossing the system-service boundary, even on process death.
            check(prefs.edit().putString("pending", value?.name).commit())
        }
}

internal enum class Result { SENT, BLOCKED, DENIED, UNCERTAIN, STORAGE, REMOVING }

internal class ResetController(private val policy: Policy, private val journal: Journal,
                               private val now: () -> Long = { SystemClock.elapsedRealtime() }) {
    private var granted: Snapshot? = null
    private var deadline = 0L
    private var busy = false
    var foreground = false
        set(value) { field = value; if (!value) disarm() }
    var view = Snapshot(Status.UNKNOWN)
        private set
    val armed get() = foreground && granted != null && granted == view && now() < deadline
    val secondsLeft get() = if (armed) ((deadline - now() + 999L) / 1000).coerceAtLeast(0).toInt() else 0
    fun disarm() { granted = null }
    fun refresh(): Snapshot {
        view = try {
            val current = policy.read()
            when (journal.pending) {
                Status.SUBMITTED -> current.copy(status = Status.SUBMITTED)
                Status.REMOVING -> when {
                    !current.admin && current.status !in setOf(Status.UNKNOWN, Status.UNSUPPORTED) -> {
                        journal.pending = null
                        current
                    }
                    else -> current.copy(status = Status.REMOVING)
                }
                else -> current
            }
        } catch (_: RuntimeException) { Snapshot(Status.UNKNOWN) }
        if (!armed) disarm()
        return view
    }

    fun enable(expected: Snapshot): Boolean {
        if (!foreground || busy || !expected.status.ready || refresh() != expected) return false
        granted = expected
        deadline = now() + 60_000L
        return true
    }

    // This entry point is invoked only by a foreground button or its positive confirmation.
    fun request(expected: Snapshot, confirmed: Boolean): Result {
        if (!foreground || busy || !expected.status.ready || refresh() != expected ||
            (!confirmed && !armed)) return Result.BLOCKED
        disarm()
        return transact(Status.SUBMITTED) { policy.submit(expected.status) }
    }

    fun revoke(expected: Snapshot): Result {
        disarm()
        if (!foreground || busy || !expected.admin || expected.owner || refresh() != expected ||
            expected.status == Status.REMOVING) return Result.BLOCKED
        return transact(Status.REMOVING) { policy.remove() }
    }

    private fun transact(lock: Status, action: () -> Unit): Result {
        busy = true
        view = view.copy(status = lock)
        try {
            try { journal.pending = lock } catch (_: RuntimeException) { return Result.STORAGE }
            try { action() }
            catch (_: SecurityException) {
                try { journal.pending = null } catch (_: RuntimeException) { return Result.STORAGE }
                return Result.DENIED
            } catch (_: RuntimeException) {
                // An uncertain response must never cause an automatic retry.
                return Result.UNCERTAIN
            }
            return if (lock == Status.REMOVING) Result.REMOVING else Result.SENT
        } finally { busy = false }
    }

    fun acknowledge(expected: Snapshot) {
        disarm()
        if (foreground && !busy && expected.status in setOf(Status.SUBMITTED, Status.REMOVING)
            && refresh() == expected) journal.pending = null
    }
}
