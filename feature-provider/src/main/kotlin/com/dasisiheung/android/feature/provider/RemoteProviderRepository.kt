package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.data.ApiError
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.ApplicationResponse
import com.dasisiheung.android.core.data.ApplicationSummaryResponse
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.ProviderOfferRequest
import com.dasisiheung.android.core.data.ProviderRemote
import com.dasisiheung.android.core.data.ProviderSpaceResponse
import com.dasisiheung.android.core.data.ProviderSpaceSummaryResponse
import com.dasisiheung.android.core.data.ProviderUpload
import com.dasisiheung.android.core.data.RejectApplicationRequest
import com.dasisiheung.android.core.data.SpacePhotoResponse
import com.dasisiheung.android.core.data.remote.ImageUrlResolver
import com.dasisiheung.android.core.data.SpaceProofResponse
import com.dasisiheung.android.core.data.SpaceWriteRequest
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.remote.EquipmentItem
import java.io.IOException
import java.io.InputStream
import java.math.BigDecimal
import java.net.URI
import java.text.NumberFormat
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

private const val PAGE_SIZE = 100

/**
 * The provider screens over the live contract, for ONE server identity ([origin]). Reads may be replayed after a
 * refreshed 401 ([AuthorizedCalls.read]); every mutation is sent at most once ([AuthorizedCalls.mutateOnce]).
 */
class RemoteProviderRepository(
    private val origin: SessionSnapshot,
    private val calls: AuthorizedCalls,
    private val remote: ProviderRemote,
    private val imageUrls: ImageUrlResolver,
) : ProviderRepository {
    override val registrationAvailable get() = true
    override val serverBacked get() = true
    override val sessionEnded: Flow<Unit> = calls.snapshot.filter { it != origin }.map { }

    override suspend fun spaces(): List<Space> =
        allPages({ auth, page -> remote.spaces.list(auth, query = page) }, { it.toSpace(imageUrls) }) { it.id }

    /** A status this build does not know has no tab and no action, so that row is not shown. */
    override suspend fun requests(): List<SpaceRequest> =
        allPages({ auth, page -> remote.applications.list(auth, page) }, { it.toRequest() }) { it.id }

    override suspend fun requestsOf(spaceId: String): List<SpaceRequest> {
        val id = spaceId.toLongOrNull()?.takeIf { it > 0 } ?: throw IOException("invalid space id")
        return allPages({ auth, page -> remote.applications.list(auth, page, spaceId = id) }, { it.toRequest() }) { it.id }
            .filter { it.spaceId == spaceId }
    }

    override suspend fun request(id: String): SpaceRequest =
        read { remote.applications.detail(it, id.toLong()) }.toRequest() ?: throw IOException("unknown request status")

    override suspend fun reviews(): List<ReceivedReview> = receivedReviews(null)

    override suspend fun reviewsOf(spaceId: String): List<ReceivedReview> =
        receivedReviews(spaceId.toLongOrNull()?.takeIf { it > 0 } ?: throw IOException("invalid space id")).filter { it.spaceId == spaceId }

    private suspend fun receivedReviews(spaceId: Long?): List<ReceivedReview> = allPages({ auth, page ->
        remote.reviews.list(auth, page, spaceId = spaceId).also {
            if (it is ApiResult.Failure && it.status in listOf(404, 405)) {
                throw ProviderFeatureUnavailableException("받은 후기 API는 아직 연결되지 않았어요")
            }
        }
    }, {
        if (it.id <= 0) throw IOException("invalid review id")
        ReceivedReview(it.id.toString(), it.spaceTitle ?: "이름 없는 공간", it.reviewerName ?: "이름 없음", it.rating, it.content.orEmpty(), it.reply,
            it.spaceId?.takeIf { id -> id > 0 }?.toString())
    }) { it.id }

    /** Backend #47 badge: replied=false with size 1, read for its totalElements only. */
    override suspend fun unrepliedReviewCount(): Int? =
        read { remote.reviews.list(it, PageQuery(0, 1), replied = false) }.totalElements.takeIf { it >= 0 }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()

    /**
     * Idempotent on the server (one chat per space and applicant), so a replay after a refreshed 401 is safe. A 403 is
     * about this one request (not a participant), so the server's reason is shown instead of the account-wide message.
     */
    override suspend fun openConversation(id: String): String = when (val result = calls.read(origin) { remote.applications.conversation(it, id.toLong()) }) {
        is ApiResult.Success -> result.data?.id?.takeIf { it > 0 }?.toString() ?: throw IOException("invalid conversation id")
        is ApiResult.Failure -> throw when (result.status) {
            401 -> ProviderAccessException("로그인을 확인하지 못했어요. 다시 시도해 주세요")
            403 -> ProviderAccessException(result.error?.message ?: "이 신청의 채팅을 열 수 없어요")
            404, 405 -> ProviderFeatureUnavailableException("채팅 연결은 아직 준비되지 않았어요")
            else -> IOException("conversation open failed")
        }
    }

    override suspend fun approve(id: String): SpaceRequest =
        decide { remote.applications.approve(it, id.toLong()) }.checkedDecision(id, RequestStatus.Approved)

    override suspend fun reject(id: String, reason: String): SpaceRequest =
        decide { remote.applications.reject(it, id.toLong(), RejectApplicationRequest(reason.trim())) }.checkedDecision(id, RequestStatus.Rejected)

    override suspend fun acceptOffer(id: String): SpaceRequest =
        decide { remote.applications.acceptOffer(it, id.toLong()) }.checkedOffer(id, Negotiation.Settled, null)

    override suspend fun rejectOffer(id: String, message: String?): SpaceRequest =
        decide {
            remote.applications.rejectOffer(
                it,
                id.toLong(),
                com.dasisiheung.android.core.data.ProviderRejectOfferRequest(message?.trim()?.ifEmpty { null }),
            )
        }.checkedOffer(id, Negotiation.OfferRejected, null)

    override suspend fun counterOffer(id: String, amount: Int, message: String?): SpaceRequest =
        decide { remote.applications.offer(it, id.toLong(), ProviderOfferRequest(amount, message)) }.checkedOffer(id, Negotiation.WaitingForApplicant, amount)

    /** Public and cached by the reader; no identity is involved. */
    override suspend fun options(): ProviderOptions = when (val result = remote.options.get()) {
        is ApiResult.Success -> result.data?.let { o ->
            ProviderOptions(o.activityTypes.choices(), o.facilities.choices(), o.buildingUses.choices(), o.commercialThemes.choices())
        } ?: throw IOException("empty options")
        is ApiResult.Failure -> throw IOException("options read failed")
    }

    override suspend fun space(id: String): SpaceDetail = read { remote.spaces.detail(it, id.toLong()) }.toDetail(imageUrls)

    override suspend fun proofs(id: String): List<ServerProof> = read { remote.spaces.proofs(it, id.toLong()) }.map { it.toServerProof() }

    /** A success without the new id leaves the space's existence unknown: treated like no answer, never as a failure to retry. */
    override suspend fun submit(draft: SpaceDraft): String =
        change { remote.writes.register(it, draft.toWrite(sendDates = true)) }?.id?.toString() ?: throw outcomeUnknown()

    override suspend fun update(id: String, draft: SpaceDraft, sendDates: Boolean) {
        change { remote.writes.update(it, id.toLong(), draft.toWrite(sendDates)) } ?: throw outcomeUnknown()
    }

    override suspend fun changeAvailableDates(id: String, dates: List<String>) {
        change { remote.writes.changeAvailableDates(it, id.toLong(), dates) } ?: throw outcomeUnknown()
    }

    override suspend fun pause(id: String) { change { remote.writes.pause(it, id.toLong()) } ?: throw outcomeUnknown() }
    override suspend fun resume(id: String) { change { remote.writes.resume(it, id.toLong()) } ?: throw outcomeUnknown() }
    override suspend fun resubmit(id: String) { change { remote.writes.resubmit(it, id.toLong()) } ?: throw outcomeUnknown() }

    override suspend fun addPhotos(id: String, files: List<LocalAttachment>, open: (LocalAttachment) -> InputStream): List<ServerPhoto> {
        if (files.isEmpty() || files.size > MAX_PHOTOS) throw SpaceRefusedException("사진 수를 확인해 주세요")
        return change { remote.writes.addPhotos(it, id.toLong(), files.map { f -> f.toUpload(open) }) }
            ?.takeIf { it.size >= files.size && it.map { p -> p.id }.distinct().size == it.size }
            ?.sortedBy { it.sortOrder }?.map { it.toServerPhoto(imageUrls) } ?: throw outcomeUnknown()
    }

    override suspend fun deletePhoto(id: String, photoId: String) { change { remote.writes.deletePhoto(it, id.toLong(), photoId.toLong()) } }

    override suspend fun reorderPhotos(id: String, photoIds: List<String>): List<ServerPhoto> =
        change { remote.writes.reorderPhotos(it, id.toLong(), photoIds.map(String::toLong)) }?.sortedBy { it.sortOrder }?.map { it.toServerPhoto(imageUrls) } ?: throw outcomeUnknown()

    override suspend fun addProof(id: String, typeCode: String, file: LocalAttachment, open: (LocalAttachment) -> InputStream): ServerProof =
        change { remote.writes.addProof(it, id.toLong(), typeCode, file.toUpload(open)) }?.toServerProof() ?: throw outcomeUnknown()

    override suspend fun deleteProof(id: String, proofId: String) { change { remote.writes.deleteProof(it, id.toLong(), proofId.toLong()) } }

    override suspend fun replyToReview(reviewId: String, content: String): ReviewReply {
        reviewReplyError(content)?.let { throw SpaceRefusedException(it) }
        return change { remote.reviews.reply(it, reviewId.toLong(), content.trim()) }
            ?.takeIf { it.id.toString() == reviewId && it.reply != null }?.let { ReviewReply(it.id.toString(), it.reply) } ?: throw outcomeUnknown()
    }

    private fun SpaceRequest.checkedOffer(target: String, expected: Negotiation, pending: Int?): SpaceRequest =
        takeIf { it.id == target && it.status == RequestStatus.Pending && it.negotiation == expected && it.pendingOfferAmount == pending && it.spaceId.isNotBlank() }
            ?: throw outcomeUnknown()

    private fun SpaceRequest.checkedDecision(target: String, expected: RequestStatus): SpaceRequest =
        takeIf { it.id == target && it.status == expected && it.spaceId.isNotBlank() } ?: throw outcomeUnknown()

    /**
     * Read the entire queried result (including a space-scoped result), never an arbitrary first 50 pages.
     * Validate progression and refuse malformed pages rather than returning a misleading partial list.
     * Rows are converted (null = no row) and ID-checked page by page so raw pages are not kept, but a bad row or a
     * duplicate ID is thrown only after the last page: a later page's failure still wins, as with whole-list conversion.
     */
    private suspend fun <T, R : Any> allPages(
        fetch: suspend (String, PageQuery) -> ApiResult<PageResponse<T>>,
        convert: (T) -> R?,
        id: (R) -> String,
    ): List<R> {
        val items = ArrayList<R>()
        val ids = HashSet<String>()
        var badRow: Exception? = null
        var duplicate = false
        var page = 0
        do {
            val requested = page++
            val current = read { fetch(it, PageQuery(requested, PAGE_SIZE)) }
            if (current.page != requested || current.size !in 1..PAGE_SIZE || current.content.size > current.size ||
                current.totalElements < 0 || current.totalPages < 0 || (current.hasNext && current.content.isEmpty())) {
                throw IOException("invalid provider page")
            }
            if (badRow == null) try {
                for (row in current.content) convert(row)?.let { if (ids.add(id(it))) items += it else duplicate = true }
            } catch (e: Exception) {
                badRow = e; items.clear(); ids.clear()
            }
            if (current.hasNext && page == Int.MAX_VALUE) throw IOException("provider page index overflow")
        } while (current.hasNext)
        badRow?.let { throw it }
        if (duplicate) throw IOException("duplicate provider rows")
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

    private fun outcomeUnknown() = DecisionOutcomeUnknownException("처리 결과를 확인하지 못했어요. 목록을 확인해 주세요")

    /**
     * A 4xx answer means the server refused, so nothing changed and its message says why. Without an answer (network,
     * 5xx, unreadable body) the decision may have been applied: the caller re-reads the list and never sends it again.
     */
    private suspend fun decide(call: suspend (String) -> ApiResult<ApplicationResponse>): SpaceRequest =
        when (val result = calls.mutateOnce(origin, call)) {
            is ApiResult.Success -> try {
                result.data?.toRequest()
            } catch (_: DateTimeException) {
                null
            } ?: throw outcomeUnknown()
            is ApiResult.Failure -> throw when (result.status) {
                401 -> ProviderAccessException("로그인을 다시 확인했어요. 한 번 더 시도해 주세요")
                403 -> ProviderAccessException(result.error?.message ?: "이 신청을 처리할 권한이 없어요")
                in 400..499 -> ApprovalBlockedException(result.error?.message ?: "처리할 수 없는 신청이에요")
                else -> outcomeUnknown()
            }
        }

    /** Same rule as [decide] for space changes; the data may legitimately be absent, as on a delete. */
    private suspend fun <T> change(call: suspend (String) -> ApiResult<T>): T? = when (val result = calls.mutateOnce(origin, call)) {
        is ApiResult.Success -> result.data
        is ApiResult.Failure -> throw when (result.status) {
            401 -> ProviderAccessException("로그인을 다시 확인했어요. 한 번 더 시도해 주세요")
            403 -> ProviderAccessException(result.error?.message ?: "이 공간을 관리할 권한이 없어요")
            in 400..499 -> SpaceRefusedException(result.error.refusalText())
            else -> outcomeUnknown()
        }
    }
}

private fun formatWon(value: Int) = NumberFormat.getInstance(Locale.KOREA).format(value)

/**
 * The server supplies public photos without URL credentials.
 * A null [imageUrls] validates an already resolved, absolute URL for the viewer.
 */
internal fun providerPhotoUrl(value: String?, imageUrls: ImageUrlResolver? = null): String? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val source = runCatching { URI(raw) }.getOrNull() ?: return null
    if (source.scheme != null && source.scheme !in listOf("https", "http")) return null
    val resolved = imageUrls?.resolve(raw) ?: raw
    val uri = runCatching { URI(resolved) }.getOrNull() ?: return null
    return resolved.takeIf {
        uri.scheme in listOf("https", "http") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
    }
}

/** Carry the server's representative photo into the card. */
private fun ProviderSpaceSummaryResponse.toSpace(imageUrls: ImageUrlResolver): Space {
    val status = SpaceStatus.fromServer(status)
    return Space(
        id = id.toString(),
        name = title ?: "이름 없는 공간",
        summary = "${formatWon(dailyPrice)}원 / 일 · 사진 ${photoCount}장 · 증빙 ${proofCount}건",
        status = status,
        fixReason = reviewComment?.takeIf { status == SpaceStatus.RevisionRequested || status == SpaceStatus.OnHold },
        thumbnailUrl = providerPhotoUrl(thumbnailUrl, imageUrls),
    )
}

private fun negotiationOf(negotiationStatus: String?) = when (negotiationStatus) {
    "NONE", "AGREED" -> Negotiation.Settled
    "WAITING_PROVIDER" -> Negotiation.WaitingForProvider
    "WAITING_APPLICANT" -> Negotiation.WaitingForApplicant
    "OFFER_REJECTED" -> Negotiation.OfferRejected
    else -> Negotiation.Unknown
}

private fun ApplicationSummaryResponse.toRequest(): SpaceRequest? = RequestStatus.fromServer(status)?.let {
    SpaceRequest(
        id.toString(), spaceId.toString(), applicantName ?: "이름 없음", activityTitle ?: activityType.orEmpty(),
        LocalDate.parse(startDate), LocalDate.parse(endDate), totalPrice, plan = null, status = it, negotiation = negotiationOf(negotiationStatus),
        conversationId = conversationId?.takeIf { id -> id > 0 }?.toString(),
        activityType = activityType,
        createdAt = createdAt,
    )
}

private fun ApplicationResponse.toRequest(): SpaceRequest? = RequestStatus.fromServer(status)?.let {
    SpaceRequest(
        id.toString(), space?.id?.toString().orEmpty(), applicant?.name ?: "이름 없음", activityTitle ?: activityType.orEmpty(),
        LocalDate.parse(startDate), LocalDate.parse(endDate), totalPrice, plan.orEmpty(), it, statusReason, negotiationOf(negotiationStatus),
        conversationId = conversationId?.takeIf { id -> id > 0 }?.toString(), pendingOfferAmount = pendingOfferAmount, listTotalPrice = listTotalPrice,
        headcount = headcount,
        activityType = activityType,
        listDailyPrice = listDailyPrice,
        createdAt = createdAt,
        decidedAt = decidedAt,
        respondingSide = respondingSide,
        offerableSides = offerableSides.toSet(),
        offers = offers.map { o ->
            OfferEntry(o.id.toString(), o.proposerSide, o.proposerName, o.amount, o.message, o.createdAt, o.acceptedAt, o.rejectedAt, o.rejectionMessage)
        },
    )
}

private fun List<com.dasisiheung.android.core.data.OptionChoice>.choices() = map { ProviderChoice(it.code, it.label) }

private fun SpacePhotoResponse.toServerPhoto(imageUrls: ImageUrlResolver) = ServerPhoto(id.toString(), sortOrder, providerPhotoUrl(url, imageUrls))
private fun SpaceProofResponse.toServerProof() = ServerProof(id.toString(), proofType, originalName, fileSize)

/** The signed proof links stop here. Area text is normalized so "33.060" reads as the form's own "33.06". */
private fun ProviderSpaceResponse.toDetail(imageUrls: ImageUrlResolver): SpaceDetail {
    val (parsedEtc, cleanDescription) = extractBuildingUseEtc(buildingUse, description.orEmpty())
    val resolvedBuildingUseEtc = normalizedBuildingUseEtc(buildingUse, buildingUseEtc) ?: parsedEtc
    return SpaceDetail(
        SpaceStatus.fromServer(status),
        SpaceDraft(
            spaceId = id.toString(), name = title.orEmpty(), description = cleanDescription, rules = rules.orEmpty(), address = address.orEmpty(),
            buildingName = buildingName.orEmpty(), unitNumber = unitNumber.orEmpty(), latitude = coordinateText(latitude), longitude = coordinateText(longitude),
            area = areaSqm?.let { BigDecimal(it).stripTrailingZeros().toPlainString() }.orEmpty(), pricePerDay = dailyPrice.toString(),
            availableDates = availableDates, facilityCodes = facilities.toSet(), activityCodes = activityTypes.toSet(),
            buildingUseCode = buildingUse, buildingUseEtc = resolvedBuildingUseEtc, commercialThemeCode = commercialTheme,
            capacity = maxCapacity?.toString().orEmpty(), equipment = equipment.map { EquipmentRow(it.name, it.quantity.toString()) },
            negotiable = priceNegotiable,
        ),
        photos.sortedBy { it.sortOrder }.map { it.toServerPhoto(imageUrls) },
        proofs.map { it.toServerProof() },
        reviewComment = reviewComment,
    )
}

/** Only ever called on a draft that passed [stepError]. Optional text left empty is left out, which clears it on an update. */
internal fun SpaceDraft.toWrite(sendDates: Boolean) = SpaceWriteRequest(
    title = name.trim(), description = formatDescriptionWithBuildingUseEtc(description, buildingUseCode, buildingUseEtc), rules = rules.trim().ifEmpty { null }, address = address.trim(),
    buildingName = buildingName.trim().ifEmpty { null }, unitNumber = unitNumber.trim().ifEmpty { null },
    latitude = checkNotNull(coordinateOf(latitude, MAX_LATITUDE)), longitude = checkNotNull(coordinateOf(longitude, MAX_LONGITUDE)),
    areaSqm = area, buildingUse = checkNotNull(buildingUseCode), buildingUseEtc = normalizedBuildingUseEtc(buildingUseCode, buildingUseEtc),
    commercialTheme = commercialThemeCode, dailyPrice = pricePerDay.toInt(),
    facilities = facilityCodes.sorted(), activityTypes = activityCodes.sorted(), availableDates = availableDates.takeIf { sendDates },
    maxCapacity = capacity.takeIf { it.isNotEmpty() }?.toInt(), equipment = equipment.map { EquipmentItem(it.name.trim(), it.quantity.toInt()) },
    priceNegotiable = negotiable,
)

private fun LocalAttachment.toUpload(open: (LocalAttachment) -> InputStream) = ProviderUpload(name, mimeType, sizeBytes) { open(this) }

private val spaceFieldLabels = mapOf(
    "title" to "공간명", "description" to "공간 소개", "rules" to "이용 수칙", "address" to "도로명 주소", "buildingName" to "건물 이름",
    "unitNumber" to "호실", "latitude" to "위도", "longitude" to "경도", "areaSqm" to "전용 면적", "buildingUse" to "건축물 용도",
    "buildingUseEtc" to "기타 건축물 용도",
    "commercialTheme" to "상권 테마", "dailyPrice" to "기본 요금", "facilities" to "보유 시설", "activityTypes" to "허용 활동", "availableDates" to "이용 가능 날짜",
    "maxCapacity" to "최대 수용 인원", "equipment" to "비품", "equipmentNamesUnique" to "비품", "priceNegotiable" to "가격 협의",
)
private val equipmentField = Regex("""equipment\[(\d{1,3})]\.(name|quantity)""")

/** "equipment[1].quantity" names the row as the form numbers it. */
private fun spaceFieldLabel(field: String?): String {
    equipmentField.matchEntire(field.orEmpty())?.let { m ->
        return "${m.groupValues[1].toInt() + 1}번째 비품 ${if (m.groupValues[2] == "name") "이름" else "수량"}"
    }
    return spaceFieldLabels[field] ?: "입력값"
}

/** Plain text for the screen: the field the server named, or its message. */
private fun ApiError?.refusalText(): String {
    val field = this?.fieldErrors?.firstOrNull()
    val reason = field?.reason
    return when {
        reason != null -> "${spaceFieldLabel(field.field)}: $reason"
        else -> this?.message ?: "처리할 수 없는 요청이에요"
    }
}
