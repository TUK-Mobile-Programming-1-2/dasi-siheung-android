package com.dasisiheung.android

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PushTokenRegistrarTest {
    private class Device(var bound: Boolean = false) {
        var signedIn = true
        var token = "t1"
        var deleteFails = false
        var invalidateResult = true
        var invalidateGate: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<String>()
        val sync = PushTokenSync(
            signedIn = { signedIn },
            fcmToken = { token },
            invalidate = {
                invalidateGate?.await()
                calls += "invalidate:$token"
                if (invalidateResult) token = "t2"
                invalidateResult
            },
            put = { calls += "put:$it" },
            delete = { calls += "delete:$it"; if (deleteFails) throw java.io.IOException("offline") },
            loadBound = { bound },
            saveBound = { bound = it },
        )
    }

    @Test fun normalSignOutUnregistersOnServerAndKeepsTheToken() = runTest {
        val d = Device()
        d.sync.register()
        d.sync.unregister()
        d.signedIn = false
        d.sync.signedOut()
        assertEquals(listOf("put:t1", "delete:t1"), d.calls)
        assertFalse(d.bound)
    }

    @Test fun unauthenticatedEndInvalidatesTheLocalTokenInsteadOfAnUnauthorizedDelete() = runTest {
        val d = Device()
        d.sync.register()
        d.signedIn = false // withdrawal or expiry cleared the session before any DELETE could carry a bearer
        d.sync.unregister()
        d.sync.signedOut()
        d.sync.signedOut()
        assertEquals(listOf("put:t1", "invalidate:t1"), d.calls)
        assertFalse(d.bound)
    }

    @Test fun failedSignOutDeleteStaysBoundAndIsInvalidatedAfterSignOut() = runTest {
        val d = Device().apply { deleteFails = true }
        d.sync.register()
        d.sync.unregister()
        assertTrue(d.bound)
        d.signedIn = false
        d.sync.signedOut()
        assertEquals(listOf("put:t1", "delete:t1", "invalidate:t1"), d.calls)
    }

    @Test fun unfinishedInvalidationIsRetriedByALaterRun() = runTest {
        val first = Device().apply { signedIn = false; invalidateResult = false }
        first.bound = true
        first.sync.signedOut()
        assertTrue(first.bound) // persisted for the next start
        val next = Device(bound = first.bound).apply { signedIn = false }
        next.sync.signedOut()
        assertEquals(listOf("invalidate:t1"), next.calls)
        assertFalse(next.bound)
    }

    @Test fun neverSignedInDeviceIsLeftAlone() = runTest {
        val d = Device().apply { signedIn = false }
        d.sync.signedOut()
        d.sync.unregister()
        assertTrue(d.calls.isEmpty())
    }

    @Test fun newSignInWaitsForInvalidationAndRegistersTheFreshToken() = runTest {
        val d = Device()
        d.sync.register()
        d.signedIn = false
        d.invalidateGate = CompletableDeferred()
        val out = launch { d.sync.signedOut() }
        runCurrent()
        d.signedIn = true // the next account signs in while Firebase is still deleting
        val again = launch { d.sync.register() }
        runCurrent()
        assertEquals(listOf("put:t1"), d.calls)
        d.invalidateGate!!.complete(Unit)
        out.join(); again.join()
        assertEquals(listOf("put:t1", "invalidate:t1", "put:t2"), d.calls)
    }

    @Test fun signOutStepArrivingAfterANewSignInDeletesNothing() = runTest {
        val d = Device()
        d.sync.register()
        d.sync.signedOut() // late: the state is already signed in again
        assertEquals(listOf("put:t1"), d.calls)
        assertTrue(d.bound)
    }
}
