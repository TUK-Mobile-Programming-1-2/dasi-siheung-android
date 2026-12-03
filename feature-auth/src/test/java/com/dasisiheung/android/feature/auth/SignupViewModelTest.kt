package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.AuthFailure
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.RoleStore
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun teardown() { Dispatchers.resetMain() }
    private open class FakeAuth : AuthRepository {
        var calls = 0; var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        var submitted: List<String>? = null; var role: UserRole? = null
        var token: String? = null
        override suspend fun login(email: String, password: String) = AuthResult.Unavailable
        override suspend fun sendPhoneCode(phone: String): AuthResult = AuthResult.Success
        override suspend fun verifyPhoneCode(phone: String, code: String): AuthResult = if (code == "123456") AuthResult.Verified("tok-$phone") else AuthResult.Failed(AuthFailure.INVALID_OTP)
        override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String): AuthResult {
            calls++; this.role = role; submitted = listOf(email, password, name, phone); token = phoneVerificationToken
            gate?.await(); error?.let { error = null; throw it }; return AuthResult.Unavailable
        }
    }
    private fun account(auth: FakeAuth = FakeAuth(), handle: SavedStateHandle = SavedStateHandle()) = SignupViewModel(auth, handle).apply {
        toggleAll(); next(); onEmail(" creator-with-long-email@example.com "); onName("이름"); onPhone("011-123-4567"); onPassword("hello123"); onConfirm("hello123")
        verifyPhone("123456")
    }
    private fun SignupViewModel.verifyPhone(code: String) {
        sendCode(); dispatcher.scheduler.runCurrent(); onCode(code); verifyCode(); dispatcher.scheduler.runCurrent()
    }
    @Test fun phoneMustBeVerifiedAndAnEditedNumberDropsTheVerification() = runTest(dispatcher) {
        val auth = FakeAuth(); val vm = account(auth)
        assertTrue(vm.state.value.phoneVerified); assertTrue(vm.state.value.canSubmit)
        vm.onPhone("01099998888"); assertFalse(vm.state.value.phoneVerified); assertFalse(vm.state.value.canSubmit)
        vm.submit(UserRole.CREATOR); runCurrent(); assertEquals(0, auth.calls)
        vm.verifyPhone("000000"); assertFalse(vm.state.value.phoneVerified); assertEquals("인증번호가 일치하지 않아요", vm.state.value.message)
        vm.verifyPhone("123456"); assertTrue(vm.state.value.canSubmit)
        vm.submit(UserRole.CREATOR); runCurrent(); assertEquals("tok-01099998888", auth.token)
    }
    @Test fun sendAndVerifyFailuresKeepThePhoneUnverifiedAndAllowRetry() = runTest(dispatcher) {
        var send: () -> AuthResult = { AuthResult.Failed(AuthFailure.NETWORK) }
        var verify: () -> AuthResult = { throw java.io.IOException("private") }
        val vm = SignupViewModel(object : FakeAuth() {
            override suspend fun sendPhoneCode(phone: String) = send()
            override suspend fun verifyPhoneCode(phone: String, code: String) = verify()
        }, SavedStateHandle()).apply { toggleAll(); next(); onPhone("01012345678") }
        vm.sendCode(); runCurrent()
        assertFalse(vm.state.value.codeSent); assertFalse(vm.state.value.phoneBusy); assertEquals("네트워크 연결을 확인하고 다시 시도해 주세요", vm.state.value.message)
        send = { AuthResult.Unavailable }; vm.sendCode(); runCurrent(); assertEquals(UNAVAILABLE_MESSAGE, vm.state.value.message)
        send = { throw java.io.IOException("private") }; vm.sendCode(); runCurrent(); assertEquals(GENERIC_ERROR, vm.state.value.message); assertFalse(vm.state.value.phoneBusy)
        send = { AuthResult.Success }; vm.sendCode(); runCurrent(); assertTrue(vm.state.value.codeSent)
        vm.onCode("123456"); vm.verifyCode(); runCurrent()
        assertFalse(vm.state.value.phoneVerified); assertFalse(vm.state.value.phoneBusy); assertEquals(GENERIC_ERROR, vm.state.value.message)
        verify = { AuthResult.Verified("tok") }; vm.verifyCode(); runCurrent(); assertTrue(vm.state.value.phoneVerified)
    }
    @Test fun restoreDropsThePhoneVerification() = runTest(dispatcher) {
        val handle = SavedStateHandle(); assertTrue(account(handle = handle).state.value.phoneVerified)
        val restored = SignupViewModel(FakeAuth(), handle).state.value
        assertEquals("0111234567", restored.phone)
        assertFalse(restored.codeSent); assertNull(restored.phoneToken); assertFalse(restored.phoneVerified)
        assertTrue(handle.keys().none { handle.get<Any>(it).toString().startsWith("tok") })
    }
    @Test fun expiredPhoneTokenAsksForANewCode() = runTest(dispatcher) {
        val vm = account(object : FakeAuth() {
            override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String) = AuthResult.Failed(AuthFailure.PHONE_NOT_VERIFIED)
        })
        vm.submit(UserRole.CREATOR); runCurrent()
        assertFalse(vm.state.value.phoneVerified); assertFalse(vm.state.value.codeSent); assertEquals(SignupStep.Account, vm.state.value.step)
    }
    @Test fun termsGoDirectlyToAccountAndRequiredTermsAreEnforced() {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle()); vm.next(); assertEquals(SignupStep.Terms, vm.state.value.step)
        Term.entries.filter { it.required }.forEach(vm::toggle); vm.next(); assertEquals(SignupStep.Account, vm.state.value.step)
        assertEquals(listOf(SignupStep.Terms, SignupStep.Account, SignupStep.Done), SignupStep.entries)
    }
    @Test fun invalidFieldsAndUnagreedTermsCannotSubmit() = runTest(dispatcher) {
        val auth = FakeAuth(); val vm = account(auth)
        for (invalid in listOf<(SignupViewModel) -> Unit>({ it.onEmail("bad") }, { it.onName(" ") }, { it.onPhone("01212345678") }, { it.onPassword("short1") }, { it.onConfirm("different") })) {
            val candidate = account(auth); invalid(candidate); candidate.submit(UserRole.CREATOR); runCurrent()
        }
        vm.toggle(Term.Privacy); vm.submit(UserRole.CREATOR); runCurrent(); assertEquals(0, auth.calls)
    }
    @Test fun submitsOnceFreezesFieldsAndShowsOnlyLabelledPreview() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }; val handle = SavedStateHandle(); val vm = account(auth, handle)
        vm.submit(UserRole.PROVIDER); vm.submit(UserRole.PROVIDER); runCurrent()
        vm.onEmail("other@example.com"); vm.onPhone("01099998888"); vm.onName("other"); vm.onPassword("other123"); vm.onConfirm("other123"); vm.back()
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.calls); assertEquals(UserRole.PROVIDER, auth.role)
        assertEquals(listOf("creator-with-long-email@example.com", "hello123", "이름", "0111234567"), auth.submitted)
        assertEquals(SignupStep.Done, vm.state.value.step); assertEquals("", vm.state.value.password); assertEquals("", vm.state.value.confirm)
        assertTrue(handle.keys().none { handle.get<Any>(it) == "hello123" })
    }
    @Test fun networkFailureAndCancellationResetAndAllowRetry() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = java.io.IOException("private") }; val vm = account(auth)
        vm.submit(UserRole.CREATOR); runCurrent(); assertEquals(SignupStep.Account, vm.state.value.step); assertEquals(GENERIC_ERROR, vm.state.value.message); assertFalse(vm.state.value.submitting)
        auth.error = CancellationException(); vm.submit(UserRole.CREATOR); runCurrent(); assertNull(vm.state.value.message); assertFalse(vm.state.value.submitting)
        vm.submit(UserRole.CREATOR); runCurrent(); assertEquals(SignupStep.Done, vm.state.value.step); assertEquals(3, auth.calls)
    }
    @Test fun realSuccessCompletesWithoutPasswordsAndFailureStaysOnTheForm() = runTest(dispatcher) {
        fun with(result: AuthResult) = account(object : FakeAuth() {
            override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String) = result
        })
        val done = with(AuthResult.Success); done.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Done, done.state.value.step); assertEquals("", done.state.value.password); assertFalse(done.state.value.demo)
        val taken = with(AuthResult.Failed(AuthFailure.DUPLICATE_EMAIL)); taken.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Account, taken.state.value.step); assertEquals("이미 가입된 이메일이에요", taken.state.value.message)
        assertEquals("hello123", taken.state.value.password); assertFalse(taken.state.value.submitting)
    }
    @Test fun restoreRetainsOnlyNonsecretFieldsAndNeverCompletesSignup() = runTest(dispatcher) {
        val handle = SavedStateHandle(); account(handle = handle)
        val restored = SignupViewModel(FakeAuth(), handle).state.value
        assertEquals(SignupStep.Account, restored.step); assertEquals("이름", restored.name); assertEquals("0111234567", restored.phone)
        assertEquals(Term.entries.toSet(), restored.agreed)
        assertEquals("creator-with-long-email@example.com", restored.email); assertEquals("", restored.password); assertEquals("", restored.confirm); assertFalse(restored.canSubmit)
        handle["signup_step"] = "Done"; assertEquals(SignupStep.Account, SignupViewModel(FakeAuth(), handle).state.value.step)
    }
    @Test fun oldOtpStateMigratesWithoutVerification() {
        val handle = SavedStateHandle(mapOf("signup_step" to "Phone", "signup_phone" to "01012345678", "signup_challenge_deadline" to 100L, "signup_challenge_boot" to 1, "signup_id" to "old"))
        val vm = SignupViewModel(FakeAuth(), handle)
        assertEquals(SignupStep.Account, vm.state.value.step); assertEquals("", vm.state.value.email)
        assertFalse(handle.contains("signup_challenge_deadline")); assertFalse(handle.contains("signup_id"))
    }
    @Test fun backToTermsClearsPasswordsAndPreservesAccountFields() {
        val vm = account(); assertTrue(vm.back()); assertEquals(SignupStep.Terms, vm.state.value.step)
        assertEquals("", vm.state.value.password); assertEquals("", vm.state.value.confirm); assertEquals("이름", vm.state.value.name)
        vm.next(); assertEquals(SignupStep.Account, vm.state.value.step); assertFalse(vm.state.value.canSubmit)
    }

    @Test fun returningToTermsForRoleChangeRetainsSafeDraftAndConsentOnRestore() {
        val handle = SavedStateHandle()
        val vm = account(handle = handle)
        vm.back() // role-change action is on the terms step
        val before = vm.state.value
        val restored = SignupViewModel(FakeAuth(), handle).state.value
        assertEquals(SignupStep.Terms, restored.step)
        assertEquals(before.agreed, restored.agreed)
        assertEquals(before.email, restored.email)
        assertEquals(before.name, restored.name)
        assertEquals(before.phone, restored.phone)
        assertEquals("", restored.password)
        assertEquals("", restored.confirm)
    }

    @Test fun outgoingAccountBackCannotChangeStepOrEraseDraft() {
        val vm = account()
        val before = vm.state.value
        assertEquals(SignupBackAction.Ignore, vm.requestBack(active = false))
        assertEquals(before, vm.state.value)
        assertEquals(SignupBackAction.PreviousStep, vm.requestBack(active = true))
        assertEquals(SignupStep.Terms, vm.state.value.step)
        assertEquals(before.agreed, vm.state.value.agreed)
        assertEquals(before.email, vm.state.value.email)
        assertEquals("", vm.state.value.password)
    }

    @Test fun termsBackOnlyRequestsExitConfirmationWithoutDiscardingDraft() {
        val vm = account().apply { back() }
        val before = vm.state.value
        assertEquals(SignupBackAction.Ignore, vm.requestBack(active = false))
        repeat(2) { assertEquals(SignupBackAction.ConfirmExit, vm.requestBack(active = true)) }
        assertEquals(before, vm.state.value)
    }

    @Test fun inFlightSignupBackCannotRequestExit() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = account(auth)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupBackAction.Ignore, vm.requestBack(active = true))
        assertEquals(SignupStep.Account, vm.state.value.step)
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(SignupBackAction.Finish, vm.requestBack(active = true))
    }

    /** R1: the role confirmed on COM-00 reaches signup even if the stored role has not been read successfully. */
    @Test fun signupGetsTheConfirmedRoleWithoutASuccessfulRead() = runTest(dispatcher) {
        val roles = RoleViewModel(object : RoleStore { override suspend fun setRole(role: UserRole) {} })
        roles.confirm(UserRole.PROVIDER); runCurrent()
        val role = checkNotNull(signupRole(confirmed = roles.confirmed.value, saved = null)) // DataStore not read yet
        val auth = FakeAuth(); account(auth).submit(role); runCurrent()
        assertEquals(UserRole.PROVIDER, auth.role)
    }

    /** R1: an unknown role is reported as unknown (the host then returns to COM-00); it never becomes CREATOR. */
    @Test fun unknownRoleIsNeverDefaultedToCreator() {
        assertNull(signupRole(confirmed = null, saved = null))
        assertEquals(UserRole.PROVIDER, signupRole(confirmed = null, saved = UserRole.PROVIDER))
        assertEquals(UserRole.PROVIDER, signupRole(confirmed = UserRole.PROVIDER, saved = UserRole.CREATOR)) // the newer confirmation wins
    }
}
