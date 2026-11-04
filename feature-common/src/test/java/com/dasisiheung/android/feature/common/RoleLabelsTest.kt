package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.common.AccountRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Provider-role wording of the shared 마이 / 채팅 screens; no creator-only entries in a provider session. */
class RoleLabelsTest {
    @Test fun providerSeesReceivedApplicationsAndChatsOnly() {
        val tiles = quickTiles(AccountRole.PROVIDER, hasFavorites = true, hasReviews = true) // exits present must not matter
        assertEquals(listOf(QuickTileKind.Applications to "받은 신청", QuickTileKind.Chats to "채팅"), tiles.map { it.kind to it.label })
        assertFalse(tiles.any { it.kind == QuickTileKind.Favorites || it.kind == QuickTileKind.Reviews })
    }

    @Test fun creatorKeepsAllFourWhenEveryExitIsConnected() {
        val tiles = quickTiles(AccountRole.CREATOR, hasFavorites = true, hasReviews = true)
        assertEquals(listOf("신청 내역", "찜한 공간", "내 후기", "채팅"), tiles.map { it.label })
    }

    @Test fun creatorTilesWithoutAConnectedExitAreHiddenNotDeadButtons() {
        assertEquals(listOf("신청 내역", "채팅"), quickTiles(AccountRole.CREATOR, hasFavorites = false, hasReviews = false).map { it.label })
        assertEquals(listOf("신청 내역", "찜한 공간", "채팅"), quickTiles(AccountRole.CREATOR, hasFavorites = true, hasReviews = false).map { it.label })
    }

    @Test fun unknownRoleShowsNoRoleSpecificTiles() {
        assertTrue(quickTiles(null, hasFavorites = true, hasReviews = true).isEmpty())
    }

    @Test fun emptyChatWordingFollowsTheRole() {
        val creator = emptyChatText(AccountRole.CREATOR)
        assertEquals("공간 둘러보기", creator.action)
        assertTrue(creator.message.contains("제공자에게 문의"))
        val provider = emptyChatText(AccountRole.PROVIDER)
        assertEquals("내 공간 보기", provider.action)
        assertFalse(provider.message.contains("제공자에게 문의")) // a provider does not message providers
        assertNull(emptyChatText(null).action) // unknown role: no navigation offered
    }
}
