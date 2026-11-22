package com.dasisiheung.android.core.data.common

import android.content.ContentResolver
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.ChangePasswordRequest
import com.dasisiheung.android.core.data.MEMBER_NOT_FOUND
import com.dasisiheung.android.core.data.MyProfile as MyProfileResponse
import com.dasisiheung.android.core.data.PROFILE_IMAGE_MAX_BYTES
import com.dasisiheung.android.core.data.ProfileImageUploadApi
import com.dasisiheung.android.core.data.RemoteMemberApi
import com.dasisiheung.android.core.data.WithdrawRequest
import com.dasisiheung.android.core.data.apiCall
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_TYPES
import com.dasisiheung.android.core.data.remote.contentUriBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import okhttp3.RequestBody

class RemoteAccountRepository internal constructor(
    private val session: AuthenticatedSession,
    private val calls: AuthorizedCalls,
    private val members: RemoteMemberApi,
    private val photos: ProfileImageUploadApi,
    private val photoBody: (String) -> RequestBody,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AccountRepository {
    constructor(session: AuthenticatedSession, calls: AuthorizedCalls, members: RemoteMemberApi, photos: ProfileImageUploadApi, resolver: ContentResolver) :
        this(session, calls, members, photos, { contentUriBody(resolver, it, ACTIVITY_PHOTO_TYPES, PROFILE_IMAGE_MAX_BYTES) })

    private class Loaded(val scope: Long, val profile: MyProfile)
    private val loaded = MutableStateFlow<Loaded?>(null)
    private val failedScope = MutableStateFlow<Long?>(null)
    /** Bumped by every applied write, guarded by `this`: a read that started before a write landed may carry the old photo. */
    private var writes = 0L

    // A profile only shows for the identity it was fetched for, also in the instant before a reload starts.
    override val profile: StateFlow<MyProfile> = combineState(session.snapshot, loaded) { snap, l ->
        if (l?.scope == snap.scope) l.profile else blankProfile(snap.role)
    }

    override val profileLoadFailed: StateFlow<Boolean> = combineState(
        session.snapshot,
        combineState(loaded, failedScope, ::Pair),
    ) { snap, (l, failed) ->
        snap.role != null && l?.scope != snap.scope && failed == snap.scope
    }

    init { scope.launch { session.snapshot.collectLatest { load(it) } } }

    override suspend fun refresh() = load(session.snapshot.value)

    private suspend fun load(origin: SessionSnapshot) {
        if (origin.role == null) {
            failedScope.value = null
            return
        }
        val readAt = synchronized(this) { writes }
        val result = try {
            calls.read(origin) { auth -> apiCall { members.me(auth) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val me = (result as? ApiResult.Success)?.data
        if (me != null) {
            show(origin, me, readAt)
        } else if (session.snapshot.value == origin && loaded.value?.scope != origin.scope) {
            failedScope.value = origin.scope
        }
    }

    /** [readAt] is the write count when a read started (null for a write's own reply); a write in between makes the read stale. */
    private fun show(origin: SessionSnapshot, me: MyProfileResponse, readAt: Long? = null) {
        synchronized(this) {
            val role = origin.role ?: return
            if (session.snapshot.value != origin) return
            if (readAt == null) writes++ else if (readAt != writes) return
            if (failedScope.value == origin.scope) failedScope.value = null
            // ponytail: the server has one name, no nickname, intro or region. The name stands in for the nickname until a contract exists.
            loaded.value = Loaded(origin.scope, MyProfile(
                name = me.name, nickname = me.name, intro = "", role = role, loginId = me.email, region = "",
                joinedAt = me.createdAt?.apiDateText().orEmpty(), maskedPhone = maskPhone(me.phone), hasConfirmedReservation = false, photoUrl = webImageUrl(me.profileImageUrl),
            ))
        }
    }

    /** One-shot body: [AuthorizedCalls.mutateOnce] never replays it. The reply carries the new profile, shown right away. */
    override suspend fun changeProfilePhoto(uri: String) {
        val origin = calls.identity() // before anything suspends: the lookup may outlast this identity
        val body = withContext(Dispatchers.IO) { photoBody(uri) } // resolver queries: callers are on the main thread
        // The picked file's own name stays on the device, as for activity photos.
        show(origin, calls.mutateOnce(origin) { auth -> apiCall { photos.upload(auth, MultipartBody.Part.createFormData("image", "profile", body)) } }.dataOrThrow())
    }

    override suspend fun removeProfilePhoto() {
        val origin = calls.identity()
        show(origin, calls.mutateOnce(origin) { auth -> apiCall { members.deleteProfileImage(auth) } }.dataOrThrow())
    }

    /** SET-01 edits nickname and intro; the server only has name and phone. */
    override suspend fun updateProfile(nickname: String, intro: String) = throw PendingBackendException()
    /** SET-02 is built around an OTP; the server has no OTP endpoint. */
    override suspend fun requestPhoneCode(phone: String) = throw PendingBackendException()
    override suspend fun changePhone(phone: String, code: String) = throw PendingBackendException()

    /** The server then revokes every refresh token, this device's too: the session ends as "expired" when the access token does. */
    override suspend fun changePassword(current: String, new: String) {
        val result = calls.mutateOnce(calls.identity()) { auth -> apiCall { members.password(auth, ChangePasswordRequest(current, new)) } }
        if (result !is ApiResult.Failure) return
        val message = result.error?.message
        throw when (result.error?.code) {
            "PASSWORD_MISMATCH" -> FieldErrorException("currentPassword", message ?: "현재 비밀번호가 일치하지 않아요")
            "SAME_AS_CURRENT_PASSWORD" -> FieldErrorException("newPassword", message ?: "현재 비밀번호와 다른 비밀번호를 써 주세요")
            "INVALID_INPUT" -> result.error.fieldErrors?.firstOrNull()?.let { FieldErrorException(it.field.orEmpty(), it.reason.orEmpty()) } ?: RemoteCallException(result)
            else -> RemoteCallException(result)
        }
    }

    /** Survives the screen leaving: once the server has the request, only this code can end the session. The call timeout bounds it. */
    override suspend fun withdraw(password: String): WithdrawResult = withContext(NonCancellable) {
        val origin = calls.identity()
        val result = calls.mutateOnce(origin) { auth -> apiCall { members.withdraw(auth, WithdrawRequest(password)) } }
        if (result is ApiResult.Failure) when (result.error?.code) {
            "PASSWORD_MISMATCH" -> return@withContext WithdrawResult.WrongPassword
            "WITHDRAWAL_BLOCKED_BY_APPLICATION" -> return@withContext WithdrawResult.BlockedByReservation
            MEMBER_NOT_FOUND -> Unit // an earlier attempt whose reply was lost already removed the account
            else -> return@withContext WithdrawResult.Unavailable
        }
        // Server confirmation is final. End the local identity even if disk deletion fails; never touch a replacement account.
        if (session.endAfterWithdrawal(origin) == SignOutOutcome.Stale) throw StaleSessionException()
        WithdrawResult.Accepted
    }

    override suspend fun logout(): SignOutOutcome = session.signOut()
}
