package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.SKELETON_DELAY_MS
import com.dasisiheung.android.core.data.loadInto
import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.Notice
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.common.WithdrawResult
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.FakePhotoRecordRepository
import com.dasisiheung.android.core.data.common.FakeSupportRepository
import com.dasisiheung.android.core.data.common.RecordedPhoto
import com.dasisiheung.android.core.data.ApiError
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.common.RemoteCallException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommonViewModelsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `사진 전송 중 중복 저장과 선택 변경을 막는다`() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val sent = mutableListOf<List<String>>()
        val photos = object : PhotoRecordRepository {
            override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
                sent += uris
                release.await()
            }
        }
        val vm = PhotoRecordViewModel(photos, SavedStateHandle())
        vm.save(); runCurrent()
        assertEquals(PhotoPhase.Editing, vm.state.value.phase)
        vm.add(listOf("a", "a")); vm.save(); runCurrent()
        vm.save(); vm.add(listOf("b")); vm.remove("a"); runCurrent()
        assertEquals(listOf(listOf("a")), sent)
        assertEquals(listOf("a"), vm.state.value.before)
        release.complete(Unit); advanceUntilIdle()
        assertEquals(PhotoPhase.Saved, vm.state.value.phase)
        assertEquals(emptyList<String>(), vm.state.value.before)
    }

    @Test fun `계정 변경 요청을 동시에 두 번 보내지 않는다`() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        var changes = 0
        var withdrawals = 0
        val account = object : AccountRepository by PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)) {
            override suspend fun changePassword(current: String, new: String) { changes++; release.await() }
            override suspend fun withdraw(password: String): WithdrawResult { withdrawals++; return WithdrawResult.WrongPassword }
        }
        val vm = AccountViewModel(account)
        vm.changePassword("old", "new"); runCurrent()
        vm.changePassword("old", "new"); vm.withdraw("old"); runCurrent()
        assertEquals(1, changes); assertEquals(0, withdrawals)
        release.complete(Unit); advanceUntilIdle()
        vm.consumeEvent()
        vm.withdraw("old"); advanceUntilIdle()
        assertEquals(1, withdrawals); assertFalse(vm.busy.value)
        assertEquals(AccountUiEvent.WithdrawWrongPassword, vm.event.value)
    }

    @Test fun `빠른 응답은 스켈레톤 없이 바로 그린다`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        backgroundScope.loadInto(target) { kotlinx.coroutines.delay(100); 1 }
        advanceTimeBy(150)
        assertEquals(LoadState.Loaded(1), target.value)
    }

    @Test fun `300ms가 넘으면 스켈레톤을 보인다`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        loadInto(target) { kotlinx.coroutines.delay(1000); 1 }
        advanceTimeBy(SKELETON_DELAY_MS + 1)
        assertEquals(LoadState.Skeleton, target.value)
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(1), target.value)
    }

    @Test fun `실패하면 Failed`() = runTest(dispatcher) {
        val target = MutableStateFlow<LoadState<Int>>(LoadState.Pending)
        loadInto(target) { error("network") }
        advanceUntilIdle()
        assertEquals(LoadState.Failed, target.value)
    }

    @Test fun `안읽음 배지는 99 초과 시 99+`() {
        assertEquals("99", unreadLabel(99))
        assertEquals("99+", unreadLabel(100))
    }

    @Test fun `채팅 필터는 상대 유형으로 거른다`() {
        fun conv(id: String, role: AccountRole) = Conversation(id, "", "", "", 0, role, "", "", 0L to 0L)
        val list = listOf(conv("a", AccountRole.PROVIDER), conv("b", AccountRole.CREATOR))
        assertEquals(listOf("a"), list.filteredBy(ChatFilter.PROVIDER).map { it.id })
        assertEquals(listOf("b"), list.filteredBy(ChatFilter.CREATOR).map { it.id })
        assertEquals(2, list.filteredBy(ChatFilter.ALL).size)
    }

    @Test fun `신고는 내용이 있어야 제출할 수 있고 실패 뒤에도 내용이 남는다`() = runTest(dispatcher) {
        val vm = ReportViewModel(FakeSupportRepository(), SavedStateHandle(mapOf("kind" to "space", "id" to "1024", "title" to "공간")))
        assertFalse(vm.state.value.canSubmit)
        vm.onDetail("비품이 달라요")
        assertTrue(vm.state.value.canSubmit)
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReportPhase.Done, vm.state.value.phase)
        vm.backToEditing()
        assertEquals("비품이 달라요", vm.state.value.detail)
    }

    @Test fun `신고 내용은 1000자에서 자른다`() {
        val vm = ReportViewModel(FakeSupportRepository(), SavedStateHandle())
        vm.onDetail("가".repeat(1200))
        assertEquals(REPORT_DETAIL_MAX, vm.state.value.detail.length)
    }

    @Test fun `아이디와 같은 비밀번호는 서버 오류 문구를 보여 준다`() = runTest(dispatcher) {
        val vm = AccountViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        vm.changePassword("old", "creator_siheung")
        advanceUntilIdle()
        assertEquals("아이디와 다른 비밀번호를 써 주세요", vm.passwordError.value)
        vm.changePassword("old", "newPass1!")
        advanceUntilIdle()
        assertEquals(AccountUiEvent.PasswordChanged, vm.event.value)
    }

    @Test fun `확정 예약이 없으면 탈퇴 접수`() = runTest(dispatcher) {
        val vm = AccountViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        vm.withdraw("fixture")
        advanceUntilIdle()
        assertEquals(AccountUiEvent.Withdrawn, vm.event.value)
    }

    @Test fun `휴대폰 번호는 숫자만 받고 인증번호 6자리가 있어야 바꿀 수 있다`() = runTest(dispatcher) {
        val vm = PhoneChangeViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        vm.onPhone("010-1234-5678")
        assertEquals("01012345678", vm.state.value.phone)
        vm.onCode("12345")
        assertFalse(vm.state.value.canSubmit)
        var resent: Boolean? = null
        vm.requestCode { resent = it }
        advanceUntilIdle()
        assertEquals(false, resent)
        vm.onCode("123456")
        assertTrue(vm.state.value.canSubmit)
    }

    @Test fun `사진은 탭별로 10장까지`() {
        val vm = PhotoRecordViewModel(FakePhotoRecordRepository(), SavedStateHandle())
        vm.add((1..12).map { "u$it" })
        assertEquals(PHOTO_MAX, vm.state.value.before.size)
        vm.selectTab(1)
        assertEquals(0, vm.state.value.current.size)
    }

    @Test fun `올라간 시점은 다시 보내지 않고 실패한 시점만 다시 올린다`() = runTest(dispatcher) {
        val sent = mutableListOf<Pair<ActivityPhotoPhase, List<String>>>()
        var failAfter = true
        val photos = object : PhotoRecordRepository {
            override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
                sent += phase to uris
                if (phase == ActivityPhotoPhase.AFTER && failAfter) throw java.io.IOException("offline")
            }
        }
        val vm = PhotoRecordViewModel(photos, SavedStateHandle())
        vm.add(listOf("b1")); vm.selectTab(1); vm.add(listOf("a1"))
        vm.save(); advanceUntilIdle()
        assertEquals(PhotoPhase.Failed, vm.state.value.phase)
        assertEquals(emptyList<String>(), vm.state.value.before); assertEquals(listOf("a1"), vm.state.value.after)
        failAfter = false
        vm.save(); advanceUntilIdle()
        assertEquals(PhotoPhase.Saved, vm.state.value.phase)
        assertEquals(listOf(ActivityPhotoPhase.BEFORE to listOf("b1"), ActivityPhotoPhase.AFTER to listOf("a1"), ActivityPhotoPhase.AFTER to listOf("a1")), sent)
    }

    @Test fun `틀린 비밀번호는 탈퇴 실패와 구분한다`() = runTest(dispatcher) {
        val seen = mutableListOf<String>()
        val account = object : AccountRepository by PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)) {
            override suspend fun withdraw(password: String): WithdrawResult { seen += password; return WithdrawResult.WrongPassword }
        }
        val vm = AccountViewModel(account)
        vm.withdraw("pw"); advanceUntilIdle()
        assertEquals(listOf("pw"), seen); assertEquals(AccountUiEvent.WithdrawWrongPassword, vm.event.value)
    }

    @Test fun `공지 상세는 그 공지 하나만 연다`() = runTest(dispatcher) {
        val opened = mutableListOf<String>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun notice(id: String): Notice? { opened += id; return if (id == "2") Notice("2", "공지", "t", "d", listOf("본문")) else null }
        }
        val found = NoticeDetailViewModel(support, SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "2"))); advanceUntilIdle()
        assertEquals(listOf("본문"), (found.state.value as LoadState.Loaded).data?.body)
        val gone = NoticeDetailViewModel(support, SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "9"))); advanceUntilIdle()
        assertEquals(null, (gone.state.value as LoadState.Loaded).data)
        assertEquals(listOf("2", "9"), opened)
    }

    @Test fun `공지 상세는 다른 ID의 공지가 오면 없는 공지로 본다`() {
        val n = Notice("2", "공지", "t", "d", listOf("본문"))
        assertEquals(LoadState.Loaded(n), LoadState.Loaded<Notice?>(n).onlyNotice("2"))
        assertEquals(LoadState.Loaded(null), LoadState.Loaded<Notice?>(n).onlyNotice("9"))
        assertEquals(LoadState.Failed, LoadState.Failed.onlyNotice("9"))
    }

    @Test fun `신고는 보내는 중에 다시 눌러도 한 번만 간다`() = runTest(dispatcher) {
        var sent = 0
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override fun reportReasons(kind: String) = listOf(com.dasisiheung.android.core.data.common.ReportReason("a", ""))
            override suspend fun report(target: com.dasisiheung.android.core.data.common.ReportTarget, reason: String, detail: String) { sent++; gate.await() }
        }
        val vm = ReportViewModel(support, SavedStateHandle())
        vm.onDetail("내용")
        vm.submit(); runCurrent(); vm.submit(); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(1, sent); assertEquals(ReportPhase.Done, vm.state.value.phase)
    }

    @Test fun `용량 표기`() {
        assertEquals("24.3MB", formatBytes((24.3 * 1024 * 1024).toLong()))
        assertEquals("512B", formatBytes(512))
    }

    @Test fun `대화방은 메시지를 불러오고 전송한다`() = runTest(dispatcher) {
        val messagesList = mutableListOf(
            com.dasisiheung.android.core.data.common.ChatMessage("1", "c1", 1L, "상대", false, "안녕", "10:00")
        )
        var readMarked: Long? = null
        val chat = object : com.dasisiheung.android.core.data.common.ChatRepository by com.dasisiheung.android.core.data.common.PendingChatRepository() {
            override suspend fun conversation(id: String) = com.dasisiheung.android.core.data.common.Conversation("c1", "상대방", "안녕", "10:00", 0, AccountRole.PROVIDER, "", "", 0L to 0L)
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<com.dasisiheung.android.core.data.common.ChatMessage> {
                return if (after != null) messagesList.filter { (it.id.toLongOrNull() ?: 0L) > after } else messagesList
            }
            override suspend fun sendMessage(conversationId: String, content: String): com.dasisiheung.android.core.data.common.ChatMessage {
                val m = com.dasisiheung.android.core.data.common.ChatMessage("2", conversationId, 2L, "나", true, content, "10:01")
                messagesList.add(m)
                return m
            }
            override suspend fun markRead(conversationId: String, lastMessageId: Long) {
                readMarked = lastMessageId
            }
        }
        val handle = SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "c1"))
        val vm = ChatRoomViewModel(handle, chat, FixtureAuthenticatedSession(AccountRole.PROVIDER))
        advanceUntilIdle()
        assertEquals(1, (vm.messages.value as LoadState.Loaded).data.size)
        assertEquals(null, readMarked) // Fetching alone is not viewing.
        vm.visibleMessagesChanged(1L)
        assertEquals(1L, readMarked)

        vm.onInput("반가워요")
        vm.send()
        advanceUntilIdle()
        assertEquals(2, (vm.messages.value as LoadState.Loaded).data.size)
        assertEquals(1L, readMarked)
        vm.visibleMessagesChanged(2L)
        assertEquals(1L, readMarked) // The newly visible message is our own reply.
        assertEquals("", vm.input.value)
    }

    @Test fun `대화 상대를 차단하면 더 보내지 않고, 저장 실패면 차단되지 않는다`() = runTest(dispatcher) {
        var blockedId: String? = null
        var sent = 0
        var fail = true
        val chat = object : com.dasisiheung.android.core.data.common.ChatRepository by com.dasisiheung.android.core.data.common.PendingChatRepository() {
            override suspend fun conversation(id: String) = com.dasisiheung.android.core.data.common.Conversation(
                "c1", "상대방", "", "", 0, AccountRole.CREATOR, "", "", 0L to 0L, counterpartId = "77")
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = emptyList<com.dasisiheung.android.core.data.common.ChatMessage>()
            override suspend fun sendMessage(conversationId: String, content: String) =
                com.dasisiheung.android.core.data.common.ChatMessage("${++sent}", conversationId, 2L, "나", true, content, "")
            override suspend fun block(conversation: com.dasisiheung.android.core.data.common.Conversation) {
                if (fail) throw IllegalStateException("disk")
                blockedId = conversation.counterpartId
            }
        }
        val vm = ChatRoomViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "c1")), chat, FixtureAuthenticatedSession(AccountRole.PROVIDER))
        advanceUntilIdle()
        var done = 0
        vm.block { done++ }; advanceUntilIdle()
        assertEquals(0, done); assertEquals(false, vm.conversation.value?.blocked); assertEquals("차단하지 못했어요. 잠시 뒤 다시 시도해 주세요.", vm.error.value)

        fail = false
        vm.block { done++ }; advanceUntilIdle()
        assertEquals(1, done); assertEquals("77", blockedId); assertEquals(true, vm.conversation.value?.blocked)
        vm.onInput("안녕"); vm.send(); advanceUntilIdle()
        assertEquals(0, sent)
    }

    @Test fun `폴링은 대화 한 건으로 차단 상태를 맞추고, 차단 거절은 서버 문구를 그대로 보인다`() = runTest(dispatcher) {
        var blockedOnServer = false
        val chat = object : com.dasisiheung.android.core.data.common.ChatRepository by com.dasisiheung.android.core.data.common.PendingChatRepository() {
            override suspend fun conversation(id: String) = Conversation("c1", "상대방", "", "", 0, AccountRole.CREATOR, "", "", 0L to 0L, blocked = blockedOnServer)
            override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = emptyList<com.dasisiheung.android.core.data.common.ChatMessage>()
            override suspend fun markRead(conversationId: String, lastMessageId: Long) = Unit
            override suspend fun sendMessage(conversationId: String, content: String): com.dasisiheung.android.core.data.common.ChatMessage =
                throw com.dasisiheung.android.core.data.common.RemoteCallException(com.dasisiheung.android.core.data.ApiResult.Failure(
                    com.dasisiheung.android.core.data.ApiResult.Kind.SERVER, 403, com.dasisiheung.android.core.data.ApiError("BLOCKED_MEMBER", "메시지를 보낼 수 없는 상대예요.")))
        }
        val vm = ChatRoomViewModel(SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "c1")), chat, FixtureAuthenticatedSession(AccountRole.PROVIDER))
        advanceUntilIdle()
        assertEquals(false, vm.conversation.value?.blocked)

        vm.onInput("안녕"); vm.send(); advanceUntilIdle()
        assertEquals("메시지를 보낼 수 없는 상대예요.", vm.error.value)
        assertEquals("안녕", vm.input.value)

        blockedOnServer = true
        vm.pollNewMessages(); advanceUntilIdle()
        assertEquals(true, vm.conversation.value?.blocked)
        blockedOnServer = false
        vm.pollNewMessages(); advanceUntilIdle()
        assertEquals(false, vm.conversation.value?.blocked)
    }

    @Test fun `차단 이외의 전송 실패는 기본 문구다`() {
        assertEquals(null, blockedMemberMessage(IllegalStateException("x")))
        val other = com.dasisiheung.android.core.data.common.RemoteCallException(com.dasisiheung.android.core.data.ApiResult.Failure(
            com.dasisiheung.android.core.data.ApiResult.Kind.SERVER, 403, com.dasisiheung.android.core.data.ApiError("FORBIDDEN", "권한 없음")))
        assertEquals(null, blockedMemberMessage(other))
    }

    @Test fun chatListFirstResumeDoesNotRepeatTheInitialLoadAndAStaleQuietResultIsDropped() = runTest(dispatcher) {
        val gates = ArrayDeque<CompletableDeferred<List<Conversation>>>()
        var calls = 0
        val chat = object : com.dasisiheung.android.core.data.common.ChatRepository by com.dasisiheung.android.core.data.common.PendingChatRepository() {
            override suspend fun conversations(): List<Conversation> { calls++; return CompletableDeferred<List<Conversation>>().also { gates += it }.await() }
        }
        val vm = ChatListViewModel(chat, FixtureAuthenticatedSession(AccountRole.CREATOR))
        runCurrent()
        vm.refreshQuietly() // first RESUMED poll while the init load is still in flight
        assertEquals(1, calls)
        gates.removeFirst().complete(emptyList()); runCurrent()
        assertTrue(vm.state.value is LoadState.Loaded)
        val stale = launch { vm.refreshQuietly() }; runCurrent()
        assertEquals(2, calls)
        vm.reload(); runCurrent() // manual retry supersedes the quiet request
        gates.removeFirst().complete(listOf(sampleConversation("old"))); stale.join()
        assertTrue(vm.state.value !is LoadState.Loaded)
        gates.removeFirst().complete(listOf(sampleConversation("new"))); runCurrent()
        assertEquals("new", (vm.state.value as LoadState.Loaded).data.single().id)
    }

    @Test fun `내 정보 불러오기 실패와 재시도 상태를 반영한다`() = runTest(dispatcher) {
        val base = PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR))
        val failedFlow = MutableStateFlow(true)
        val account = object : AccountRepository by base {
            override val profileLoadFailed = failedFlow
            override suspend fun refresh() { failedFlow.value = false }
        }
        val vm = MyViewModel(account)
        assertTrue(vm.loadFailed.value)
        vm.refresh(); advanceUntilIdle()
        assertFalse(vm.loadFailed.value)
    }

    @Test fun `저장된 활동 사진을 포함해 10장을 제한하고 서버 오류와 삭제를 반영한다`() = runTest(dispatcher) {
        val stored = (1..8).map {
            RecordedPhoto(id = it.toLong(), phase = ActivityPhotoPhase.BEFORE, url = "https://cdn.example.com/$it.jpg")
        }.toMutableList()
        val deletedIds = mutableListOf<Long>()
        val photos = object : PhotoRecordRepository {
            override suspend fun list(applicationId: String) = stored.toList()
            override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
                throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.SERVER, 409, ApiError("ACTIVITY_PHOTO_NOT_ALLOWED")))
            }
            override suspend fun delete(applicationId: String, photoId: Long) {
                deletedIds += photoId
                stored.removeAll { it.id == photoId }
            }
        }
        val vm = PhotoRecordViewModel(photos, SavedStateHandle(mapOf(CommonRoutes.ARG_ID to "7")))
        advanceUntilIdle()
        assertEquals(8, vm.state.value.uploadedBefore.size)

        vm.add(listOf("n1", "n2", "n3"))
        assertEquals(2, vm.state.value.before.size)
        assertEquals(PHOTO_MAX, vm.state.value.currentTotalCount)

        vm.save(); advanceUntilIdle()
        assertEquals(PhotoPhase.Failed, vm.state.value.phase)
        assertTrue(vm.state.value.errorMessage?.contains("이용 전 사진") == true)

        vm.backToEditing()
        vm.deleteUploaded(1L); advanceUntilIdle()
        assertEquals(listOf(1L), deletedIds)
        assertEquals(7, vm.state.value.uploadedBefore.size)
    }

    private fun sampleConversation(id: String) = Conversation(id, "상대방", "안녕", "10:00", 0, AccountRole.PROVIDER, "", "", 0L to 0L)
}
