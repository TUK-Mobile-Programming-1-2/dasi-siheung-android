package com.dasisiheung.android.core.data.remote

import android.content.SharedPreferences
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.StoredSession
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.explore.ActivityType
import java.lang.reflect.Proxy
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ApplicationDraftPersistenceTest {
    private val imageUrls = ImageUrlResolver("")
    private val fixedToday = LocalDate.of(2026, 11, 20)

    private fun session(id: Long) = StoredSession(id, "user", "user@example.com", "USER")
    private fun api(): DasiApi = Proxy.newProxyInstance(DasiApi::class.java.classLoader, arrayOf(DasiApi::class.java)) { _, _, _ -> error("unexpected API call") } as DasiApi

    // Models the committed values retained across store and repository instances.
    private fun preferences(values: MutableMap<String, String>, fail: Boolean = false): SharedPreferences {
        val editor = Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { proxy, method, args ->
            when (method.name) {
                "putString" -> { if (!fail) values[args!![0] as String] = args[1] as String; proxy }
                "remove" -> { if (!fail) values.remove(args!![0] as String); proxy }
                "commit" -> !fail
                "apply" -> null
                else -> error(method.name)
            }
        } as SharedPreferences.Editor
        return Proxy.newProxyInstance(SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getString" -> values[args!![0] as String]
                "getAll" -> values.toMap()
                "edit" -> editor
                else -> error(method.name)
            }
        } as SharedPreferences
    }

    @Test fun `saved fields survive new repository and are isolated by account and space`() = runTest {
        val values = mutableMapOf<String, String>()
        val tokens = TokenStore().apply { save(session(1)) }
        val auth = AuthRepository(tokens)
        val first = RemoteApplicationRepository(api(), imageUrls, auth, PreferencesApplicationDraftStore(preferences(values)), today = { fixedToday })
        first.startDraft("11")
        first.updateDraft { it.copy(start = fixedToday.plusDays(10), end = fixedToday.plusDays(11), people = 3, noticeChecked = true, activityType = ActivityType.entries.first(), purpose = "purpose", visitors = "visitors", plan = "QA-DRAFT-2026", price = "1234", equipment = "equipment") }
        val expected = first.draft.value
        first.saveDraft()
        val second = RemoteApplicationRepository(api(), imageUrls, auth, PreferencesApplicationDraftStore(preferences(values)), today = { fixedToday })
        second.startDraft("11")
        assertEquals(expected, second.draft.value)
        second.startDraft("12")
        assertEquals("", second.draft.value!!.plan)
        second.updateDraft { it.copy(plan = "other space") }; second.saveDraft()
        tokens.save(session(2)); second.startDraft("11")
        assertEquals("", second.draft.value!!.plan)
        second.updateDraft { it.copy(plan = "other account") }; second.saveDraft()
        tokens.clear(); second.clearAccountState()
        assertNull(second.draft.value)
        tokens.save(session(1)); second.startDraft("11")
        assertEquals(expected, second.draft.value)
        second.startDraft("12"); assertEquals("other space", second.draft.value!!.plan)
    }

    @Test fun `draft started before the session restores is adopted, not wiped`() = runTest {
        val values = mutableMapOf<String, String>()
        val tokens = TokenStore().apply { save(session(1)) }
        val auth = AuthRepository(tokens)
        RemoteApplicationRepository(api(), imageUrls, auth, PreferencesApplicationDraftStore(preferences(values))).apply {
            startDraft("11"); updateDraft { it.copy(plan = "saved before process death") }; saveDraft()
        }
        // Cold start: the form opens before the stored session is restored.
        tokens.clear()
        val repo = RemoteApplicationRepository(api(), imageUrls, auth, PreferencesApplicationDraftStore(preferences(values)))
        repo.startDraft("11")
        tokens.save(session(1))
        repo.updateDraft { it.copy(people = 4) }
        assertEquals("saved before process death", repo.draft.value!!.plan)
        assertEquals(4, repo.draft.value!!.people)
        repo.updateDraft { it.copy(plan = "edited after restore") }; repo.saveDraft()
        assertEquals("edited after restore", repo.draft.value!!.plan)
    }

    @Test fun `account cleanup keeps an unowned draft for the member who appears`() = runTest {
        val tokens = TokenStore()
        val repo = RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), PreferencesApplicationDraftStore(preferences(mutableMapOf())))
        repo.startDraft("11"); repo.updateDraft { it.copy(plan = "typed before restore") }
        tokens.save(session(1))
        repo.clearAccountState() // AccountStateCleaner reacts to the scope change
        repo.updateDraft { it.copy(people = 2) }
        assertEquals("typed before restore", repo.draft.value!!.plan)
        repo.saveDraft()

        tokens.save(session(2))
        repo.clearAccountState() // now owned by member 1: another account must not see it
        assertNull(repo.draft.value)
    }

    @Test fun `drafts expire thirty days after the last save`() = runTest {
        val values = mutableMapOf<String, String>()
        var clock = 1_000L
        val store = PreferencesApplicationDraftStore(preferences(values)) { clock }
        val tokens = TokenStore().apply { save(session(1)) }
        RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), store).apply {
            startDraft("11"); updateDraft { it.copy(plan = "private text") }; saveDraft()
        }
        clock += PreferencesApplicationDraftStore.DRAFT_TTL_MILLIS - 1
        assertEquals("private text", store.read(1, "11")!!.plan)
        clock += 2
        assertNull(store.read(1, "11"))
        assertFalse(values.containsKey("draft_1_11"))
    }

    @Test fun `logout cleanup removes only the previous member's stored drafts`() = runTest {
        val values = mutableMapOf<String, String>()
        val tokens = TokenStore().apply { save(session(1)) }
        val auth = AuthRepository(tokens)
        val repo = RemoteApplicationRepository(api(), imageUrls, auth, PreferencesApplicationDraftStore(preferences(values)))
        repo.startDraft("11"); repo.updateDraft { it.copy(plan = "a") }; repo.saveDraft()
        repo.startDraft("12"); repo.updateDraft { it.copy(plan = "b") }; repo.saveDraft()
        tokens.save(session(2)); repo.startDraft("11"); repo.updateDraft { it.copy(plan = "other") }; repo.saveDraft()

        repo.forgetStoredDrafts(1)
        assertEquals(setOf("draft_2_11"), values.keys)
    }

    @Test fun `sign-in sweep keeps the member's own fresh drafts and drops others and expired ones`() = runTest {
        val values = mutableMapOf<String, String>()
        var clock = 1_000L
        val store = PreferencesApplicationDraftStore(preferences(values)) { clock }
        val tokens = TokenStore().apply { save(session(1)) }
        val repo = RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), store)
        repo.startDraft("11"); repo.updateDraft { it.copy(plan = "old own") }; repo.saveDraft()
        clock += PreferencesApplicationDraftStore.DRAFT_TTL_MILLIS + 1
        repo.startDraft("12"); repo.updateDraft { it.copy(plan = "fresh own") }; repo.saveDraft()
        tokens.save(session(2)); repo.startDraft("11"); repo.updateDraft { it.copy(plan = "left by expired session") }; repo.saveDraft()

        repo.sweepStoredDrafts(1) // member 1 signs in on this device
        assertEquals(setOf("draft_1_12"), values.keys)
    }

    @Test fun `restored draft with past dates comes back without the period`() = runTest {
        val past = fixedToday.minusDays(3)
        val values = mutableMapOf("draft_1_11" to "{\"start\":\"$past\",\"end\":\"${past.plusDays(1)}\",\"plan\":\"kept\"}")
        val tokens = TokenStore().apply { save(session(1)) }
        val repo = RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), PreferencesApplicationDraftStore(preferences(values)), today = { fixedToday })
        repo.startDraft("11")
        assertEquals("kept", repo.draft.value!!.plan)
        assertNull(repo.draft.value!!.start)
        assertNull(repo.draft.value!!.end)
    }

    @Test fun `unreadable stored draft is discarded so saving works again`() = runTest {
        val values = mutableMapOf("draft_1_11" to "{\"activityType\":\"RENAMED_ENUM\",\"plan\":\"old\"}")
        val tokens = TokenStore().apply { save(session(1)) }
        val repo = RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), PreferencesApplicationDraftStore(preferences(values)))
        repo.startDraft("11")
        assertEquals("", repo.draft.value!!.plan)
        assertFalse(values.containsKey("draft_1_11"))
        repo.updateDraft { it.copy(plan = "new") }
        repo.saveDraft()
        assertTrue(values.getValue("draft_1_11").contains("new"))
    }

    @Test fun `failed write or logged out session does not claim success`() = runTest {
        val tokens = TokenStore().apply { save(session(1)) }
        val repo = RemoteApplicationRepository(api(), imageUrls, AuthRepository(tokens), PreferencesApplicationDraftStore(preferences(mutableMapOf(), fail = true)))
        repo.startDraft("11"); repo.updateDraft { it.copy(plan = "draft") }
        assertTrue(runCatching { repo.saveDraft() }.isFailure)
        tokens.clear()
        assertTrue(runCatching { repo.saveDraft() }.isFailure)
    }
}
