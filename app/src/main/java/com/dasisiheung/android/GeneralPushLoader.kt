package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** A push is a hint: only known entities accessible to the current identity may generate a notification. */
class GeneralPushLoader @Inject constructor(
    private val session: AuthenticatedSession,
    private val inquiries: SupportRepository,
    private val applications: ApplicationRepository,
    private val providers: ProviderRepositories,
) {
    data class Loaded(val identity: SessionSnapshot, val applicationId: String?, val title: String, val text: String)

    suspend fun load(
        type: String?,
        applicationId: String?,
        inquiryId: String?,
        pushTitle: String? = null,
        pushBody: String? = null,
    ): Loaded? = try {
        session.restore()
        val origin = session.snapshot.value
        if (origin.role == null) return null
        val result = when {
            type == "INQUIRY_ANSWERED" -> {
                val id = inquiryId?.toLongOrNull()?.takeIf { it > 0 } ?: return null
                val inquiry = inquiries.inquiry(id) ?: return null
                if (inquiry.id != id || inquiry.status != "ANSWERED") return null
                Loaded(origin, null, "문의 답변", "문의에 답변이 도착했어요.")
            }
            applicationId != null -> {
                val id = applicationId.toLongOrNull()?.takeIf { it > 0 }?.toString() ?: return null
                val found = when (origin.role) {
                    AccountRole.CREATOR -> applications.application(id)?.id == id
                    AccountRole.PROVIDER -> providers.forIdentity(origin).request(id).id == id
                    else -> false
                }
                if (!found) return null
                val (defaultTitle, defaultBody) = when (type) {
                    "PRICE_OFFER_RECEIVED" -> "가격 제안 도착" to "새로운 가격 제안이 도착했어요. 신청 내역을 확인해 주세요."
                    "PRICE_OFFER_ACCEPTED" -> "가격 제안 수락" to "상대가 가격 제안을 수락했어요."
                    "PRICE_OFFER_REJECTED" -> "가격 제안 거절" to "상대가 가격 제안을 거절했어요. 다시 제안할 수 있어요."
                    else -> "신청 알림" to "신청 내역을 확인해 주세요."
                }
                Loaded(
                    origin,
                    id,
                    pushTitle?.trim()?.takeIf { it.isNotEmpty() } ?: defaultTitle,
                    pushBody?.trim()?.takeIf { it.isNotEmpty() } ?: defaultBody,
                )
            }
            else -> null // Unknown hints do not carry enough information to authorize.
        }
        result?.takeIf { session.snapshot.value == origin }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun current(identity: SessionSnapshot) = identity.role != null && session.snapshot.value == identity
}
