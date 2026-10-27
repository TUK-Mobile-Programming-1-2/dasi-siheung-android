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
    data object CodeSent : AuthResult
    /** No verified backend contract yet (only GET /api/v1/system/ping is confirmed). */
    data object Unavailable : AuthResult
}

/** Seam for the future real auth client. Implementations may throw on network/server failure; callers must handle it. */
interface AuthRepository {
    suspend fun requestOtp(phone: String): AuthResult
    suspend fun loginWithOtp(phone: String, code: String): AuthResult
    suspend fun loginWithId(id: String, password: String): AuthResult
    suspend fun signup(role: UserRole, phone: String, id: String, password: String): AuthResult
}

/**
 * FAKE. No network, no credentials. Every login answers [AuthResult.Unavailable]
 * until the backend publishes auth endpoints; replace this class then.
 */
@Singleton
class FakeAuthRepository @Inject constructor() : AuthRepository {
    override suspend fun requestOtp(phone: String): AuthResult { delay(600); return AuthResult.CodeSent }
    override suspend fun loginWithOtp(phone: String, code: String): AuthResult { delay(800); return AuthResult.Unavailable }
    override suspend fun loginWithId(id: String, password: String): AuthResult { delay(800); return AuthResult.Unavailable }
    override suspend fun signup(role: UserRole, phone: String, id: String, password: String): AuthResult { delay(800); return AuthResult.Unavailable }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
    @Binds abstract fun authRepository(impl: FakeAuthRepository): AuthRepository
    @Binds abstract fun roleStore(impl: OnboardingRepository): RoleStore
}

object AuthValidation {
    // ponytail: storage guard only (keeps saved-state Bundles small), not the product ID rule; replace when the ID policy is confirmed.
    const val MAX_ID_INPUT = 100

    /** Korean mobile: 010 + 8 digits, hyphens optional. */
    fun normalizePhone(input: String): String? =
        input.filter(Char::isDigit).takeIf { it.length == 11 && it.startsWith("010") }

    fun isOtp(code: String) = code.length == 6 && code.all(Char::isDigit)

    /** Docs "계정·정책 규칙 > 비밀번호" (확정): 8–20 chars mixing letters, digits and symbols, and not equal to the ID. */
    data class PasswordCheck(val lengthAndMix: Boolean, val differsFromId: Boolean) {
        val ok get() = lengthAndMix && differsFromId
    }

    fun checkPassword(password: String, id: String) = PasswordCheck(
        lengthAndMix = password.length in 8..20 &&
            password.any { it in 'a'..'z' || it in 'A'..'Z' } &&
            password.any(Char::isDigit) &&
            password.any { !it.isLetterOrDigit() && !it.isWhitespace() },
        differsFromId = password.isNotEmpty() && password != id,
    )

    fun formatPhone(digits: String): String = when {
        digits.length <= 3 -> digits
        digits.length <= 7 -> "${digits.take(3)}-${digits.drop(3)}"
        else -> "${digits.take(3)}-${digits.substring(3, 7)}-${digits.drop(7).take(4)}"
    }
}
