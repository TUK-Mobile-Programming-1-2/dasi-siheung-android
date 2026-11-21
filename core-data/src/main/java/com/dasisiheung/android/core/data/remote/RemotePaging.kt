package com.dasisiheung.android.core.data.remote

import kotlinx.coroutines.CancellationException

/** 서버 목록 한 페이지의 최대 개수(OpenAPI: 페이지 크기 최대 100). */
internal const val SERVER_PAGE_MAX = 100

/** 한 페이지를 받다 실패하면 같은 페이지를 이만큼 더 시도한다(모두 실패하면 예외를 던진다). */
internal const val PAGE_ATTEMPTS = 3

/**
 * 한 목록에서 받을 최대 페이지 수(100건 × 200 = 2만 건). 서버가 hasNext를 계속 true로 줘도 끝없이 돌지 않게 하는 안전장치다.
 * 실제 목록(알림·찜·신청·후기)이 닿을 수 없는 크기로 잡고, 닿으면 잘린 목록 대신 실패로 알린다.
 */
internal const val MAX_PAGES = 200

/**
 * 일시적인 실패만 다시 시도한다: 네트워크 끊김(IOException), 서버 5xx, 408 시간 초과.
 * 4xx·서버가 거절한 요청·응답 해석 실패·세션 변경처럼 다시 보내도 같은 답이 오는 오류는 바로 던진다.
 */
private fun Exception.isRetryable(): Boolean = when (this) {
    is java.io.IOException -> true
    is ApiException -> httpStatus >= 500 || httpStatus == 408
    else -> false
}

/**
 * 서버 목록을 `hasNext`가 false가 될 때까지 끝까지 모은다.
 *
 * - 같은 id가 다시 오면 처음 받은 것만 담는다(페이지 경계에서 밀린 항목 중복 방지).
 * - 빈 페이지, 또는 새 항목이 하나도 없는 페이지에서 멈춘다(서버가 page를 무시해도 무한히 돌지 않는다).
 * - 한 페이지가 실패하면 그 페이지를 [PAGE_ATTEMPTS]번까지 다시 받는다. 그래도 실패하면 예외를 그대로 던진다.
 *   일부만 모인 목록을 전체처럼 보여 주지 않도록, 호출한 쪽이 실패 상태를 잡고 다시 시도할 수 있게 한다.
 */
internal suspend fun <T> fetchAllPages(
    id: (T) -> Any?,
    fetch: suspend (page: Int) -> PageDto<T>,
): List<T> {
    val seen = HashSet<Any?>()
    val out = ArrayList<T>()
    var page = 0
    while (true) {
        val res = fetchWithRetry(page, fetch)
        var added = 0
        for (item in res.content) {
            if (seen.add(id(item))) {
                out += item
                added++
            }
        }
        if (!res.hasNext || res.content.isEmpty() || added == 0) break
        page++
        // 상한에 닿았는데 서버가 아직 더 있다고 하면 잘린 목록을 전체처럼 보이지 않고 실패로 알린다.
        if (page >= MAX_PAGES) throw IllegalStateException("list exceeds $MAX_PAGES pages")
    }
    return out
}

/** 다시 시도 사이 쉬는 시간의 기본값. 바로 다시 보내면 잠깐의 끊김·503에 거의 다 같이 실패한다. */
internal const val RETRY_BACKOFF_MS = 400L

private suspend fun <T> fetchWithRetry(page: Int, fetch: suspend (page: Int) -> PageDto<T>): PageDto<T> {
    var last: Exception? = null
    repeat(PAGE_ATTEMPTS) { attempt ->
        if (attempt > 0) kotlinx.coroutines.delay(RETRY_BACKOFF_MS * attempt)
        try {
            return fetch(page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isRetryable()) throw e
            last = e
        }
    }
    throw checkNotNull(last)
}
