package com.dasisiheung.android.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class UserRole { CREATOR, PROVIDER }

/** Saves the COM-00 first-run choice. This is a UI preference only, never authorization (that must come from the server). */
interface RoleStore {
    suspend fun setRole(role: UserRole)
}

private val Context.onboarding by preferencesDataStore("onboarding")
private val ROLE = stringPreferencesKey("role")

/** COM-00 first-run role, chosen once and stored on device. */
@Singleton
class OnboardingRepository @Inject constructor(@param:ApplicationContext private val context: Context) : RoleStore {
    val role: Flow<UserRole?> = context.onboarding.data
        // A corrupt/unreadable file falls back to "no role saved" (COM-00 again) instead of crashing launch.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p -> p[ROLE]?.let { v -> UserRole.entries.firstOrNull { it.name == v } } }
    override suspend fun setRole(role: UserRole) { context.onboarding.edit { it[ROLE] = role.name } }
}

sealed interface AuthResult {
    data object CodeSent : AuthResult // Deferred OTP code only; never a real server response.
    data object Unavailable : AuthResult
}

/** Email/password source contract; real server binding is pending secure session storage. */
interface AuthRepository {
    suspend fun login(email: String, password: String): AuthResult
    suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String): AuthResult
}

/** Explicit API-boundary conversion only; the onboarding preference never grants authorization. */
fun UserRole.toSignupRole(): SignupRole = when (this) {
    UserRole.CREATOR -> SignupRole.USER
    UserRole.PROVIDER -> SignupRole.PROVIDER
}

/** FAKE: no network, account creation, tokens or successful authentication. */
@Singleton
class FakeAuthRepository @Inject constructor() : AuthRepository {
    override suspend fun login(email: String, password: String): AuthResult { delay(800); return AuthResult.Unavailable }
    override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String): AuthResult { delay(800); return AuthResult.Unavailable }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
    @Binds abstract fun authRepository(impl: FakeAuthRepository): AuthRepository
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
