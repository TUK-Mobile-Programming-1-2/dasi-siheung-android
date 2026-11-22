package com.dasisiheung.android.core.data.common

import android.content.ContentResolver
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_MAX_BYTES
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.RemoteApplications
import com.dasisiheung.android.core.data.remote.activityPhotoUriBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.RequestBody

class RemotePhotoRecordRepository internal constructor(
    private val calls: AuthorizedCalls,
    private val applications: RemoteApplications,
    private val body: (String) -> RequestBody,
) : PhotoRecordRepository {
    constructor(calls: AuthorizedCalls, applications: RemoteApplications, resolver: ContentResolver) :
        this(calls, applications, { activityPhotoUriBody(resolver, it, ACTIVITY_PHOTO_MAX_BYTES) })

    override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
        val id = applicationId.toLongOrNull() ?: throw PendingBackendException()
        val origin = calls.identity() // before anything suspends: the lookup may outlast this identity
        val files = withContext(Dispatchers.IO) { uris.map(body) } // resolver queries: callers are on the main thread
        calls.mutateOnce(origin) { auth -> applications.uploadPhotos(auth, id, phase, files) }.throwIfFailed()
    }

    override suspend fun list(applicationId: String): List<RecordedPhoto> {
        val id = applicationId.toLongOrNull() ?: return emptyList()
        val origin = calls.identity()
        return calls.read(origin) { auth -> applications.photos(auth, id) }.dataOrThrow().mapNotNull { dto ->
            val phase = ActivityPhotoPhase.entries.firstOrNull { it.name == dto.phase } ?: return@mapNotNull null
            val url = webImageUrl(dto.url) ?: return@mapNotNull null
            RecordedPhoto(
                id = dto.id,
                phase = phase,
                url = url,
                uploaderName = dto.uploaderName.orEmpty(),
                createdAt = dto.createdAt?.apiDateText().orEmpty(),
            )
        }
    }

    override suspend fun delete(applicationId: String, photoId: Long) {
        val id = applicationId.toLongOrNull() ?: throw PendingBackendException()
        val origin = calls.identity()
        calls.mutateOnce(origin) { auth -> applications.deletePhoto(auth, id, photoId) }.throwIfFailed()
    }
}
