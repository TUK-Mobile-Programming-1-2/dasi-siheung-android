package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthFailure
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** v3/AgreeTerms rows (842:92246). [viewable] rows show a 보기 link. */
enum class Term(val label: String, val required: Boolean, val viewable: Boolean) {
    Service("[필수] 서비스 이용약관", true, true),
    Privacy("[필수] 개인정보 수집 및 이용", true, true),
    Age14("[필수] 만 14세 이상이에요", true, false),
    Location("[필수] 위치기반서비스 이용약관", true, true),
    Marketing("[선택] 혜택 및 공간 이벤트 알림", false, false),
}

enum class SignupStep(val label: String) { Terms("약관 동의"), Account("계정 정보"), Done("") }

internal enum class SignupBackAction { Ignore, PreviousStep, ConfirmExit, Finish }

data class SignupState(
    val step: SignupStep = SignupStep.Terms,
    val agreed: Set<Term> = emptySet(),
    val viewing: Term? = null,
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    /** Signup SMS check: the code box shows once a code was sent; [phoneToken] is for [verifiedPhone] only. */
    val codeSent: Boolean = false,
    val code: String = "",
    val verifiedPhone: String? = null,
    val phoneToken: String? = null,
    val phoneBusy: Boolean = false,
    val password: String = "",
    val confirm: String = "",
    val submitting: Boolean = false,
    val message: String? = null,
    /** The bound repository is the labelled debug fake: nothing is really created. */
    val demo: Boolean = false,
) {
    val termsOk get() = Term.entries.filter { it.required }.all { it in agreed }
    val allAgreed get() = agreed.size == Term.entries.size
    val passwordCheck get() = AuthValidation.checkPassword(password)
    val confirmMatches get() = confirm.isNotEmpty() && confirm == password
    val phoneVerified get() = phoneToken != null && verifiedPhone != null && verifiedPhone == AuthValidation.normalizePhone(phone)
    val canSubmit get() = AuthValidation.isEmail(email) && AuthValidation.isName(name) &&
        AuthValidation.normalizePhone(phone) != null && phoneVerified && passwordCheck.ok && confirmMatches
    override fun toString() = "SignupState(step=$step, submitting=$submitting)" // never print passwords or the phone token (audit F2)
}

@HiltViewModel
class SignupViewModel @Inject constructor(private val auth: AuthRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<SignupState> = _state.asStateFlow()

    private fun restore(): SignupState {
        // Old OTP challenges never participate in the MVP signup flow.
        handle.remove<String>("signup_id")
        handle.remove<Long>("signup_challenge_deadline")
        handle.remove<Int>("signup_challenge_boot")
        val savedStep = handle.get<String>(KEY_STEP)
        return SignupState(
            step = if (savedStep in setOf("Phone", "Account", "Done")) SignupStep.Account else SignupStep.Terms,
            agreed = handle.get<ArrayList<String>>(KEY_AGREED).orEmpty().mapNotNull { n -> Term.entries.firstOrNull { it.name == n } }.toSet(),
            email = handle.get<String>(KEY_EMAIL).orEmpty(),
            name = handle.get<String>(KEY_NAME).orEmpty(),
            phone = handle.get<String>(KEY_PHONE).orEmpty(),
            demo = auth.isDemo,
        )
    }
    private fun edit(f: (SignupState) -> SignupState) {
        _state.update(f)
        _state.value.let {
            handle[KEY_STEP] = it.step.name
            handle[KEY_AGREED] = ArrayList(it.agreed.map(Term::name))
            handle[KEY_EMAIL] = it.email; handle[KEY_NAME] = it.name; handle[KEY_PHONE] = it.phone
        }
    }
    fun toggleAll() { if (!_state.value.submitting) edit { it.copy(agreed = if (it.allAgreed) emptySet() else Term.entries.toSet()) } }
    fun toggle(term: Term) { if (!_state.value.submitting) edit { it.copy(agreed = if (term in it.agreed) it.agreed - term else it.agreed + term) } }
    fun view(term: Term?) = edit { it.copy(viewing = term) }
    fun next() { if (_state.value.step == SignupStep.Terms && _state.value.termsOk) edit { it.copy(step = SignupStep.Account) } }
    fun back(): Boolean {
        if (_state.value.submitting) return true
        if (_state.value.step != SignupStep.Account) return false
        edit { it.copy(step = SignupStep.Terms, password = "", confirm = "", message = null) }
        return true
    }
    /** Back from a covered/transitioning entry cannot mutate the draft or request exit. */
    internal fun requestBack(active: Boolean): SignupBackAction {
        if (!active || _state.value.submitting) return SignupBackAction.Ignore
        return when (_state.value.step) {
            SignupStep.Account -> { back(); SignupBackAction.PreviousStep }
            SignupStep.Terms -> SignupBackAction.ConfirmExit
            SignupStep.Done -> SignupBackAction.Finish
        }
    }
    // Input caps keep SavedStateHandle bounded (audit F5). Name and password allow max+1 so their errors still show.
    fun onEmail(v: String) { if (!_state.value.submitting) edit { it.copy(email = v.trim().take(254), message = null) } }
    fun onName(v: String) { if (!_state.value.submitting) edit { it.copy(name = v.take(31), message = null) } }
    // A new number drops the old code and verification: the server binds the token to one number.
    fun onPhone(v: String) {
        if (_state.value.submitting || _state.value.phoneBusy) return
        edit { it.copy(phone = v.filter(Char::isDigit).take(11), codeSent = false, code = "", verifiedPhone = null, phoneToken = null, message = null) }
    }
    fun onCode(v: String) { if (!_state.value.submitting && !_state.value.phoneBusy) edit { it.copy(code = v.filter(Char::isDigit).take(6), message = null) } }

    fun sendCode() {
        val s = _state.value
        val phone = AuthValidation.normalizePhone(s.phone) ?: return
        if (s.phoneBusy || s.submitting) return
        edit { it.copy(phoneBusy = true, message = null) }
        viewModelScope.launch {
            val result = try { auth.sendPhoneCode(phone) }
            catch (e: CancellationException) { edit { it.copy(phoneBusy = false) }; throw e }
            catch (e: Exception) { edit { it.copy(phoneBusy = false, message = GENERIC_ERROR) }; return@launch }
            edit {
                when (result) {
                    AuthResult.Success -> it.copy(phoneBusy = false, codeSent = true, code = "", verifiedPhone = null, phoneToken = null)
                    is AuthResult.Failed -> it.copy(phoneBusy = false, message = result.userMessage())
                    AuthResult.Unavailable -> it.copy(phoneBusy = false, message = UNAVAILABLE_MESSAGE)
                    else -> it.copy(phoneBusy = false, message = GENERIC_ERROR)
                }
            }
        }
    }

    fun verifyCode() {
        val s = _state.value
        val phone = AuthValidation.normalizePhone(s.phone) ?: return
        if (!s.codeSent || !AuthValidation.isOtp(s.code) || s.phoneBusy || s.submitting) return
        edit { it.copy(phoneBusy = true, message = null) }
        viewModelScope.launch {
            val result = try { auth.verifyPhoneCode(phone, s.code) }
            catch (e: CancellationException) { edit { it.copy(phoneBusy = false) }; throw e }
            catch (e: Exception) { edit { it.copy(phoneBusy = false, message = GENERIC_ERROR) }; return@launch }
            edit {
                when (result) {
                    is AuthResult.Verified -> it.copy(phoneBusy = false, verifiedPhone = phone, phoneToken = result.token, code = "")
                    is AuthResult.Failed -> it.copy(phoneBusy = false, message = result.userMessage())
                    AuthResult.Unavailable -> it.copy(phoneBusy = false, message = UNAVAILABLE_MESSAGE)
                    else -> it.copy(phoneBusy = false, message = GENERIC_ERROR)
                }
            }
        }
    }
    fun onPassword(v: String) { if (!_state.value.submitting) edit { it.copy(password = v.take(65), message = null) } }
    fun onConfirm(v: String) { if (!_state.value.submitting) edit { it.copy(confirm = v.take(65), message = null) } }

    fun submit(role: UserRole) {
        val s = _state.value
        if (s.step != SignupStep.Account || s.submitting || !s.termsOk || !s.canSubmit) return
        val phone = AuthValidation.normalizePhone(s.phone) ?: return
        val token = s.phoneToken ?: return
        edit { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = try { auth.signup(role, s.email, s.password, s.name, phone, token) }
            catch (e: CancellationException) { edit { it.copy(submitting = false) }; throw e }
            catch (e: Exception) { edit { it.copy(submitting = false, message = GENERIC_ERROR) }; return@launch }
            edit {
                when (result) {
                    // Unavailable is the labelled debug preview, never a successful signup. Neither case signs in.
                    AuthResult.Success, AuthResult.Unavailable -> it.copy(step = SignupStep.Done, submitting = false, password = "", confirm = "")
                    // Expired or mismatched token: the number must be verified again.
                    is AuthResult.Failed ->
                        if (result.failure == AuthFailure.PHONE_NOT_VERIFIED) it.copy(submitting = false, message = result.userMessage(), codeSent = false, code = "", verifiedPhone = null, phoneToken = null)
                        else it.copy(submitting = false, message = result.userMessage())
                    else -> it.copy(submitting = false, message = GENERIC_ERROR)
                }
            }
        }
    }
}
private const val KEY_STEP = "signup_step"
private const val KEY_AGREED = "signup_agreed"
private const val KEY_EMAIL = "signup_email"
private const val KEY_NAME = "signup_name"
private const val KEY_PHONE = "signup_phone"
