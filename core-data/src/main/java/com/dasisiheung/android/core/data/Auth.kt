package com.dasisiheung.android.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class UserRole { CREATOR, PROVIDER }

/** Saves the COM-00 first-run choice. This is a UI preference only, never authorization (that must come from the server). */
interface RoleStore {
    suspend fun setRole(role: UserRole)
}

/** The production onboarding store. A corrupt file is replaced with empty preferences instead of failing every
 * read and write (audit F1). One instance per file: only the @Singleton [OnboardingRepository] calls this. */
internal fun onboardingStore(scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()), file: () -> File) =
    PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }, scope = scope, produceFile = file)
private val ROLE = stringPreferencesKey("role")

/** COM-00 first-run role, chosen once and stored on device. */
@Singleton
class OnboardingRepository(private val store: DataStore<Preferences>) : RoleStore {
    @Inject constructor(@ApplicationContext context: Context) : this(onboardingStore { context.preferencesDataStoreFile("onboarding") })

    val role: Flow<UserRole?> = store.data
        // A read error is "unknown", never "no role saved": emit nothing, keep the last known role, retry (audit F1/R1).
        // The host stays on its loading frame until a read succeeds. ponytail: fixed 1 s retry, no cap; collection is
        // lifecycle-scoped, so it only retries while a screen observes it.
        .retryWhen { cause, _ -> (cause is IOException).also { if (it) delay(1_000) } }
        .map { p -> p[ROLE]?.let { v -> UserRole.entries.firstOrNull { it.name == v } } }
    override suspend fun setRole(role: UserRole) { store.edit { it[ROLE] = role.name } }
}

sealed interface AuthResult {
    /** Login: the session is stored and published. Signup: the account exists, but no session (the server issues no tokens). */
    data object Success : AuthResult
    /** [detail] is the server's user-facing reason for an invalid field, if it sent one. */
    data class Failed(val failure: AuthFailure, val detail: String? = null) : AuthResult
    data object CodeSent : AuthResult // Deferred OTP code only; never a real server response.
    /** Signup phone check passed: [token] goes into the signup request for the same number. */
    data class Verified(val token: String) : AuthResult
    data object Unavailable : AuthResult
}

enum class AuthFailure { INVALID_CREDENTIALS, DUPLICATE_EMAIL, SUSPENDED, INVALID_INPUT, UNSUPPORTED_ACCOUNT, INVALID_OTP, PHONE_NOT_VERIFIED, NETWORK, UNKNOWN }

/** Email/password contract: [ServerSession] in release, a labelled fake in the debug source set. */
interface AuthRepository {
    /** True only for the debug fake: the auth screens label themselves and never open a signed-in host. */
    val isDemo: Boolean get() = false
    suspend fun login(email: String, password: String): AuthResult
    /** Sends the signup SMS code to a normalized [phone]: Success, Failed or Unavailable (debug fake). */
    suspend fun sendPhoneCode(phone: String): AuthResult = AuthResult.Unavailable
    /** Checks the 6-digit [code]: Verified(token), Failed or Unavailable (debug fake). */
    suspend fun verifyPhoneCode(phone: String, code: String): AuthResult = AuthResult.Unavailable
    suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String): AuthResult
}

/** Explicit API-boundary conversion only; the onboarding preference never grants authorization. */
fun UserRole.toSignupRole(): SignupRole = when (this) {
    UserRole.CREATOR -> SignupRole.USER
    UserRole.PROVIDER -> SignupRole.PROVIDER
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
    @Binds abstract fun roleStore(impl: OnboardingRepository): RoleStore
}

object AuthValidation {
    private val phonePattern = Regex("^01[016789]-?\\d{3,4}-?\\d{4}$")
    private val emailPattern = Regex("^[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)*$")
    private val passwordPattern = Regex("^(?=.*[A-Za-z])(?=.*\\d).{8,64}$")

    fun normalizePhone(input: String): String? = input.takeIf(phonePattern::matches)?.replace("-", "")
    fun isOtp(code: String) = code.length == 6 && code.all { it in '0'..'9' }
    fun isName(name: String) = name.isNotBlank() && name.length <= 30
    /**
     * Required, at most 254 chars, and a single `local@domain` shape: no whitespace, exactly one `@`,
     * a non-empty local part, and a domain of non-empty dot-separated labels (no leading/trailing/double dot).
     * Deliberately looser than the server's @Email; the server stays authoritative and answers 400 otherwise.
     */
    fun isEmail(email: String) = email.length <= 254 && emailPattern.matches(email)

    data class PasswordCheck(val lengthAndMix: Boolean) { val ok get() = lengthAndMix }
    fun checkPassword(password: String) = PasswordCheck(passwordPattern.matches(password))

    fun formatPhone(digits: String): String {
        val split = if (digits.length == 10) 6 else 7
        return when {
            digits.length <= 3 -> digits
            digits.length <= split -> "${digits.take(3)}-${digits.drop(3)}"
            else -> "${digits.take(3)}-${digits.substring(3, split)}-${digits.drop(split)}"
        }
    }
}
