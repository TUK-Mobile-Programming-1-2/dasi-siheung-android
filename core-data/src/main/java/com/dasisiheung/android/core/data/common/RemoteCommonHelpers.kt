package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse

/*
 * Release bindings of the 02 common repositories. What the server has no endpoint for stays pending and refuses,
 * exactly like Pending*Repository: nothing is faked and nothing is claimed as saved.
 */

/** A server call failed. Holds no body or personal text; a screen shows its own message. */
class RemoteCallException(val failure: ApiResult.Failure) : Exception("remote call failed: ${failure.kind} ${failure.status}")

internal fun <T> ApiResult<T>.dataOrThrow(): T = when (this) {
    is ApiResult.Failure -> throw RemoteCallException(this)
    is ApiResult.Success -> data ?: throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, status))
}

internal fun ApiResult<*>.throwIfFailed() { if (this is ApiResult.Failure) throw RemoteCallException(this) }

internal fun AuthorizedCalls.identity(): SessionSnapshot = snapshot.value.also { if (it.role == null) throw StaleSessionException() }

/** Existing lists have no paging controls. Read every page, or fail visibly instead of silently truncating it. */
internal suspend fun <T> completeList(maxPages: Int = 50, fetch: suspend (PageQuery) -> ApiResult<PageResponse<T>>): List<T> {
    val items = mutableListOf<T>()
    for (page in 0 until maxPages) {
        val result = fetch(PageQuery(page, 100)).dataOrThrow()
        if (result.page != page) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        items += result.content
        if (!result.hasNext) return items
    }
    throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
}

internal fun String.apiDateText() = take(10).replace('-', '.')

/** "010-****-4321", the shape the screens show. Only the last four digits ever reach the UI. */
/** Only an absolute http(s) address reaches the image loader: a bare path, file: or content: could make it read a local resource. */
internal fun webImageUrl(raw: String?): String? =
    raw?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

internal fun maskPhone(phone: String?): String = if (phone == null || phone.length < 8) "" else "${phone.take(3)}-****-${phone.takeLast(4)}"
