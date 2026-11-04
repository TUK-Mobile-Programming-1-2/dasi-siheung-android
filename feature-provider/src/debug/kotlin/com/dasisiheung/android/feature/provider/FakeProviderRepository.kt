package com.dasisiheung.android.feature.provider

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import java.time.LocalDate
import kotlinx.coroutines.delay

// DEBUG SOURCE SET ONLY: local fixtures for the preview host and tests. Release has no fake provider data in its classpath.

/** The preview host's VM: same owner rule as the main overload, always over the local fixtures. */
@Composable
fun providerViewModel(owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)): ProviderViewModel =
    providerViewModel(owner) { FakeProviderRepository() }

class FakeProviderRepository(private val latencyMs: Long = 400) : ProviderRepository {
    override val registrationAvailable get() = true
    private val d = LocalDate.of(2026, 11, 1)
    private var spaces = listOf(
        Space("s1", "배곧 아브뉴프랑 팝업A", "80㎡ · 30,000원 / 일", SpaceStatus.Published),
        Space("s2", "정왕동 상가 2층 전시공간", "검수 심사 중 · 증빙 재첨부 필요", SpaceStatus.RevisionRequested,
            "임대차계약서를 알아볼 수 없어요. 다시 첨부해 주세요."),
    )
    var requests = listOf(
        SpaceRequest("r1", "s1", "홍길동", "팝업 판매 · 공예품", d, d.plusDays(2), 85_000,
            "시흥 로컬 청년 창작자들과 함께 자체 제작 수공예품을 전시 및 판매합니다."),
        SpaceRequest("r2", "s1", "김OO", "전시", d.plusDays(1), d.plusDays(2), 60_000, "소규모 사진 전시"),
        SpaceRequest("r3", "s1", "박OO", "워크숍", d, d.plusDays(2), 90_000, "가죽 공예 원데이 클래스"),
    )
    var failNext = false

    private suspend fun step() { delay(latencyMs); if (failNext) { failNext = false; error("fake failure") } }

    override suspend fun spaces(): List<Space> { step(); return spaces }
    override suspend fun requests(): List<SpaceRequest> = requests
    override suspend fun request(id: String): SpaceRequest = requests.first { it.id == id }

    // Single assignment after computing the whole new list = atomic within this simulation.
    override suspend fun approve(id: String): SpaceRequest {
        step()
        requests = approve(id, requests)
        return requests.first { it.id == id }
    }

    override suspend fun reject(id: String, reason: String): SpaceRequest {
        step()
        rejectReasonError(reason)?.let { throw IllegalArgumentException(it) }
        val target = requests.firstOrNull { it.id == id && it.status == RequestStatus.Pending }
            ?: throw ApprovalBlockedException("이미 처리된 신청이에요")
        val rejected = target.copy(status = RequestStatus.Rejected, statusReason = reason.trim())
        requests = requests.map { if (it.id == id) rejected else it }
        return rejected
    }

    override suspend fun submit(draft: SpaceDraft): List<Space> {
        step()
        spaces = spaces + Space("s${spaces.size + 1}", draft.name, "${draft.area}㎡ · ${draft.pricePerDay}원 / 일", SpaceStatus.PendingReview)
        return spaces
    }
}
