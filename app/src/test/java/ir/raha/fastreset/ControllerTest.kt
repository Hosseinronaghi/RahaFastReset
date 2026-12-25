package ir.raha.fastreset

import org.junit.Assert.*
import org.junit.Test

class ControllerTest {
    private class Fake : Policy, Journal {
        var state = Snapshot(Status.ADMIN, true)
        var sent = 0
        var removes = 0
        var now = 0L
        var failRead = false
        var failStore = false
        var failure: RuntimeException? = null
        var during: (() -> Unit)? = null
        override var pending: Status? = null
            set(value) { if (failStore) error("storage"); field = value }
        override fun read(): Snapshot { if (failRead) error("service"); return state }
        override fun submit(role: Status) {
            assertEquals(Status.SUBMITTED, pending)
            sent++
            during?.invoke()
            failure?.let { throw it }
        }
        override fun remove() {
            assertEquals(Status.REMOVING, pending)
            removes++
            failure?.let { throw it }
        }
        fun controller() = ResetController(this, this) { now }.apply { foreground = true; refresh() }
    }
    private val fake = Fake()
    private val c = fake.controller()
    private val ready = c.view
    @Test fun matrix() {
        for (api in 21..37) for (target in listOf(32,33,34,36)) {
            for (user in listOf(true,false,null)) for (active in listOf(true,false))
                for (owner in listOf(true,false)) for (limited in listOf(true,false)) {
                    val got = eligibility(api, target, user, active, owner, limited)
                    val safe = api >= 23 && user == true && active && !limited &&
                        (owner || target < 34 || api < 34)
                    assertEquals("api=$api target=$target user=$user active=$active owner=$owner limited=$limited", safe, got.ready)
                    if (got.ready) assertEquals(owner,got==Status.OWNER)
                }
        }
    }
    @Test fun defaultsToConfirm() {
        assertFalse(c.armed)
        assertEquals(Result.BLOCKED,c.request(ready,false))
        assertEquals(0,fake.sent)
        assertEquals(Result.SENT,c.request(ready,true))
        assertEquals(1,fake.sent)
    }
    @Test fun oneTapAndBurst() {
        assertTrue(c.enable(ready))
        fake.during = { assertEquals(Result.BLOCKED,c.request(ready,true)) }
        repeat(10) { c.request(ready,false) }
        assertEquals(1,fake.sent)
        assertFalse(c.armed)
        assertEquals(Status.SUBMITTED,fake.controller().view.status)
        assertEquals(Result.BLOCKED,fake.controller().request(ready,true))
        assertEquals(1,fake.sent)
    }
    @Test fun timerAndPause() {
        assertTrue(c.enable(ready))
        fake.now = 59999
        assertTrue(c.armed)
        fake.now++
        assertFalse(c.armed)
        assertEquals(Result.BLOCKED,c.request(ready,false))
        assertTrue(c.enable(ready))
        c.foreground = false
        assertEquals(Result.BLOCKED,c.request(ready,true))
        c.foreground = true
        assertFalse(c.armed)
        assertEquals(0,fake.sent)
    }
    @Test fun lostRoleAndRevision() {
        for (changed in listOf(ready.copy(revision=5L),Snapshot(Status.OWNER,true,true),
            Snapshot(Status.NEEDS_ADMIN),Snapshot(Status.OTHER_USER),Snapshot(Status.RESTRICTED))) {
            fake.state=ready
            assertTrue(c.enable(ready))
            fake.state=changed
            assertEquals(Result.BLOCKED,c.request(ready,false))
            assertFalse(c.armed)
            assertEquals(Result.BLOCKED,c.request(ready,true))
        }
        assertEquals(0,fake.sent)
    }
    @Test fun removalRemainsLocked() {
        assertTrue(c.enable(ready))
        assertEquals(Result.REMOVING,c.revoke(ready))
        repeat(12) {
            assertEquals(Status.REMOVING,c.refresh().status)
            assertFalse(c.enable(ready))
            assertEquals(Result.BLOCKED,c.request(ready,true))
        }
        assertEquals(1,fake.removes)
        fake.state=Snapshot(Status.NEEDS_ADMIN)
        assertEquals(Status.NEEDS_ADMIN,c.refresh().status)
        assertNull(fake.pending)
        fake.state=ready
        assertEquals(Result.BLOCKED,c.request(ready,false))
        assertEquals(0,fake.sent)
    }
    @Test fun allNonReadyBlocked() {
        for (state in Status.entries.filterNot { it.ready }) {
            fake.state=Snapshot(state)
            c.refresh()
            assertFalse(c.enable(c.view))
            assertEquals(Result.BLOCKED,c.request(c.view,true))
        }
        assertEquals(0,fake.sent)
    }
    @Test fun noOwnerRemoval() {
        fake.state=Snapshot(Status.OWNER,true,true)
        assertEquals(Result.BLOCKED,c.revoke(c.refresh()))
        assertEquals(0,fake.removes)
    }
    @Test fun permissionDeniedClearsConsent() {
        fake.failure=SecurityException()
        c.enable(ready)
        assertEquals(Result.DENIED,c.request(ready,false))
        assertNull(fake.pending)
        assertFalse(c.armed)
    }
    @Test fun unknownOutcomeNeverRetries() {
        fake.failure=IllegalStateException()
        assertEquals(Result.UNCERTAIN,c.request(ready,true))
        val restarted=fake.controller()
        assertEquals(Status.SUBMITTED,restarted.view.status)
        restarted.acknowledge(restarted.view)
        assertEquals(1,fake.sent)
        assertNull(fake.pending)
        assertFalse(restarted.armed)
    }
    @Test fun readOrWriteFailureIsSafe() {
        fake.failRead=true
        assertEquals(Status.UNKNOWN,c.refresh().status)
        assertEquals(Result.BLOCKED,c.request(ready,true))
        fake.failRead=false
        fake.failStore=true
        assertEquals(Result.STORAGE,c.request(ready,true))
        assertEquals(0,fake.sent)
    }
}
