package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.common.AccountRole

internal enum class QuickTileKind { Applications, Favorites, Reviews, Chats }
internal data class QuickTileSpec(val kind: QuickTileKind, val label: String)

/**
 * 마이 quick tiles for the signed-in role. A provider sees received applications and chats only (favorites and
 * reviews are creator-only); a creator tile whose exit is not connected is hidden rather than shown as a dead button.
 * Unknown role (no authenticated session): none.
 */
internal fun quickTiles(role: AccountRole?, hasFavorites: Boolean, hasReviews: Boolean): List<QuickTileSpec> = when (role) {
    AccountRole.PROVIDER -> listOf(QuickTileSpec(QuickTileKind.Applications, "받은 신청"), QuickTileSpec(QuickTileKind.Chats, "채팅"))
    AccountRole.CREATOR -> buildList {
        add(QuickTileSpec(QuickTileKind.Applications, "신청 내역"))
        if (hasFavorites) add(QuickTileSpec(QuickTileKind.Favorites, "찜한 공간"))
        if (hasReviews) add(QuickTileSpec(QuickTileKind.Reviews, "내 후기"))
        add(QuickTileSpec(QuickTileKind.Chats, "채팅"))
    }
    null -> emptyList()
}

internal data class EmptyChatText(val title: String, val message: String, val action: String?)

internal fun emptyChatText(role: AccountRole?): EmptyChatText = when (role) {
    AccountRole.PROVIDER -> EmptyChatText("아직 대화가 없어요", "창작자가 신청하거나 문의하면\n여기에서 대화를 이어갈 수 있어요.", "내 공간 보기")
    AccountRole.CREATOR -> EmptyChatText("아직 대화가 없어요", "공간 상세에서 제공자에게 문의하면\n여기에서 대화를 이어갈 수 있어요.", "공간 둘러보기")
    null -> EmptyChatText("아직 대화가 없어요", "로그인하면 대화를 볼 수 있어요.", null)
}
