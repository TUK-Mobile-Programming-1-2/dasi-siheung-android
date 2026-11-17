package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChatPushLoaderTest {
    private class Identity : AuthenticatedSession {
        override val snapshot = MutableStateFlow(SessionSnapshot(AccountRole.PROVIDER, 1))
        var restoreFails = false
        override suspend fun restore() { if (restoreFails) throw IllegalStateException("secure store unavailable") }
        override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome {
            snapshot.value = SessionSnapshot(null, 2)
            return SignOutOutcome.Done
        }
    }
    private val identity = Identity()
    private var queries = 0
    private var conversation: suspend () -> Conversation? = {
        Conversation("7", "server title", "", "", 1, AccountRole.CREATOR, "", "", 0L to 0L)
    }
    private var messages: suspend () -> List<ChatMessage> = { listOf(ChatMessage("10", "7", 2, "server sender", false, "authorized server text")) }
    private val chat = object : ChatRepository by PendingChatRepository() {
        override suspend fun conversation(id: String): Conversation? { queries++; return conversation() }
        override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?) = messages()
    }
    private val loader = ChatPushLoader(identity, chat)

    @Test fun delayedPushAfterLogoutOrDeniedForNewAccountCannotProduceContent() = runBlocking {
        identity.signOut(identity.snapshot.value)
        assertNull(loader.load("7")); assertEquals(0, queries)
        identity.snapshot.value = SessionSnapshot(AccountRole.PROVIDER, 3)
        conversation = { null }
        assertNull(loader.load("7"))
        conversation = { throw IllegalStateException("denied") }
        assertNull(loader.load("7"))
    }

    @Test fun previouslyLoadedThreadDoesNotBypassAuthorizationAndMessagesMustSucceed() = runBlocking {
        assertEquals("authorized server text", loader.load("7")!!.messages.single().content)
        conversation = { null }
        assertNull(loader.load("7")); assertEquals(2, queries)
        conversation = { Conversation("7", "server", "", "", 1, AccountRole.CREATOR, "", "", 0L to 0L) }
        messages = { throw IllegalStateException("offline") }
        assertNull(loader.load("7"))
    }

    @Test fun identityChangeDuringConversationOrMessageLookupDropsResult() = runBlocking {
        val original = conversation
        conversation = { identity.snapshot.value = SessionSnapshot(AccountRole.PROVIDER, 2); original() }
        assertNull(loader.load("7"))
        conversation = original
        messages = { identity.snapshot.value = SessionSnapshot(null, 3); emptyList() }
        assertNull(loader.load("7"))
    }

    @Test fun invalidIdsAndCancellationDoNotProduceNotification() = runBlocking {
        assertNull(loader.load("0")); assertNull(loader.load("7/path")); assertEquals(0, queries)
        conversation = { throw CancellationException() }
        try { loader.load("7"); fail("cancellation must propagate") } catch (_: CancellationException) { }
    }
    @Test fun failedSessionRestoreDropsPushWithoutStartingChatLookup() = runBlocking {
        identity.restoreFails = true
        assertNull(loader.load("7")); assertEquals(0, queries)
    }

}
