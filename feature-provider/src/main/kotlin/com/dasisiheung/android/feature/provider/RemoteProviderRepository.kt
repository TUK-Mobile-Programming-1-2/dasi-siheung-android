package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.ApplicationResponse
import com.dasisiheung.android.core.data.ApplicationSummaryResponse
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.ProviderRemote
import com.dasisiheung.android.core.data.ProviderSpaceSummaryResponse
import com.dasisiheung.android.core.data.RejectApplicationRequest
import com.dasisiheung.android.core.data.common.SessionSnapshot
import java.io.IOException
import java.text.NumberFormat
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

private const val PAGE_SIZE = 100
private const val MAX_PAGES = 50

/**
 * The provider screens over the live contract, for ONE server identity ([origin]). Reads may be replayed after a
 * refreshed 401 ([AuthorizedCalls.read]); a decision is sent at most once ([AuthorizedCalls.mutateOnce]).
 * Registration stays off: [SpaceDraft] does not collect the required description, coordinates or activity types.
 */
class RemoteProviderRepository(
    private val origin: SessionSnapshot,
    private val calls: AuthorizedCalls,
    private val remote: ProviderRemote,
) : ProviderRepository {
    override val sessionEnded: Flow<Unit> = calls.snapshot.filter { it != origin }.map { }

    override suspend fun spaces(): List<Space> =
        allPages { auth, page -> remote.spaces.list(auth, query = page) }.map { it.toSpace() }

    /** A status this build does not know has no tab and no action, so that row is not shown. */
    override suspend fun requests(): List<SpaceRequest> =
        allPages { auth, page -> remote.applications.list(auth, page) }.mapNotNull { it.toRequest() }

    override suspend fun request(id: String): SpaceRequest =
        read { remote.applications.detail(it, id.toLong()) }.toRequest() ?: throw IOException("unknown request status")

    override suspend fun approve(id: String): SpaceRequest = decide { remote.applications.approve(it, id.toLong()) }

    override suspend fun reject(id: String, reason: String): SpaceRequest =
        decide { remote.applications.reject(it, id.toLong(), RejectApplicationRequest(reason)) }

    override suspend fun submit(draft: SpaceDraft): List<Space> =
        throw UnsupportedOperationException("space registration is not connected")

    /**
     * The screens count and overlap over the whole list, so every page is read; past the cap it fails instead of
     * showing a silently cut list. ponytail: all pages each time, filter by status on the server if lists grow.
     */
    private suspend fun <T> allPages(fetch: suspend (String, PageQuery) -> ApiResult<PageResponse<T>>): List<T> {
        val items = ArrayList<T>()
        var page = 0
        do {
            val current = read { fetch(it, PageQuery(page++, PAGE_SIZE)) }
            items += current.content
            if (current.hasNext && page == MAX_PAGES) throw IOException("more pages than the client reads")
        } while (current.hasNext)
        return items
    }

    private suspend fun <T> read(call: suspend (String) -> ApiResult<T>): T = when (val result = calls.read(origin, call)) {
        is ApiResult.Success -> result.data ?: throw IOException("empty response")
        is ApiResult.Failure -> throw when (result.status) {
            401 -> ProviderAccessException("로그인을 확인하지 못했어요. 다시 시도해 주세요")
            403 -> ProviderAccessException("이 계정으로는 제공자 정보를 볼 수 없어요")
            else -> IOException("provider read failed")
        }
    }

    /**
     * A 4xx answer means the server refused, so nothing changed and its message says why. Without an answer (network,
     * 5xx, unreadable body) the decision may have been applied: the caller re-reads the list and never sends it again.
     */
    private suspend fun decide(call: suspend (String) -> ApiResult<ApplicationResponse>): SpaceRequest {
        val unknown = DecisionOutcomeUnknownException("처리 결과를 확인하지 못했어요. 목록을 확인해 주세요")
        return when (val result = calls.mutateOnce(origin, call)) {
            is ApiResult.Success -> try {
                result.data?.toRequest()
            } catch (_: DateTimeException) {
                null
            } ?: throw unknown
            is ApiResult.Failure -> throw when (result.status) {
                401 -> ProviderAccessException("로그인을 다시 확인했어요. 한 번 더 시도해 주세요")
                403 -> ProviderAccessException(result.error?.message ?: "이 신청을 처리할 권한이 없어요")
                in 400..499 -> ApprovalBlockedException(result.error?.message ?: "처리할 수 없는 신청이에요")
                else -> unknown
            }
        }
    }
}

private val won = NumberFormat.getInstance(Locale.KOREA)

/** No image loader yet: the card keeps its placeholder, and thumbnailUrl is not read. */
private fun ProviderSpaceSummaryResponse.toSpace(): Space {
    val status = SpaceStatus.fromServer(status)
    return Space(
        id = id.toString(),
        name = title ?: "이름 없는 공간",
        summary = "${won.format(dailyPrice)}원 / 일 · 사진 ${photoCount}장 · 증빙 ${proofCount}건",
        status = status,
        fixReason = reviewComment?.takeIf { status == SpaceStatus.RevisionRequested || status == SpaceStatus.OnHold },
    )
}

private fun isNegotiating(negotiationStatus: String?) = negotiationStatus == "WAITING_PROVIDER" || negotiationStatus == "WAITING_APPLICANT"

private fun ApplicationSummaryResponse.toRequest(): SpaceRequest? = RequestStatus.fromServer(status)?.let {
    SpaceRequest(
        id.toString(), spaceId.toString(), applicantName ?: "이름 없음", activityTitle ?: activityType.orEmpty(),
        LocalDate.parse(startDate), LocalDate.parse(endDate), totalPrice, plan = null, status = it, negotiating = isNegotiating(negotiationStatus),
    )
}

private fun ApplicationResponse.toRequest(): SpaceRequest? = RequestStatus.fromServer(status)?.let {
    SpaceRequest(
        id.toString(), space?.id?.toString().orEmpty(), applicant?.name ?: "이름 없음", activityTitle ?: activityType.orEmpty(),
        LocalDate.parse(startDate), LocalDate.parse(endDate), totalPrice, plan.orEmpty(), it, statusReason, isNegotiating(negotiationStatus),
    )
}
