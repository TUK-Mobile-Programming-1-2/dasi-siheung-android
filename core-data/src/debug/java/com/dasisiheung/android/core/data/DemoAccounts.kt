package com.dasisiheung.android.core.data

/**
 * Pre-seeded demonstration account information from TEST_ACCOUNTS.md.
 * Deployed backend URL: https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app
 */
data class DemoAccount(
    val email: String,
    val name: String,
    val role: UserRole,
    val description: String,
    val details: String = "",
)

object DemoAccounts {
    const val DEFAULT_PASSWORD = "demo1234!"
    const val BACKEND_URL = "https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app"

    // ---- PROVIDER (공간 제공자) ----
    val PROVIDER1 = DemoAccount(
        email = "provider1@demo.dasisiheung.com",
        name = "김정왕",
        role = UserRole.PROVIDER,
        description = "정왕역 앞 코너 상가 · 한국공학대 앞 쇼룸",
        details = "확정 예약 1건, 답글 대기 후기 1개",
    )
    val PROVIDER2 = DemoAccount(
        email = "provider2@demo.dasisiheung.com",
        name = "박배곧",
        role = UserRole.PROVIDER,
        description = "배곧 카페거리 2층 갤러리 · 배곧 생명공원 앞 상가",
        details = "가격 제안 1건, 검토 중 신청 1건, 답글 대기 후기 1개",
    )
    val PROVIDER3 = DemoAccount(
        email = "provider3@demo.dasisiheung.com",
        name = "이거북",
        role = UserRole.PROVIDER,
        description = "거북섬 마리나 전망 공간 · 창고형 공간(검수 대기)",
        details = "검토 중 신청 1건, 이용자와 1:1 대화",
    )

    // ---- USER / CREATOR (이용자 · 창작자) ----
    val USER1 = DemoAccount(
        email = "user1@demo.dasisiheung.com",
        name = "최팝업",
        role = UserRole.CREATOR,
        description = "가격 제안 신청 1건, 찜 2곳",
        details = "지난 이용 후기 2개, 커뮤니티 모집 글",
    )
    val USER2 = DemoAccount(
        email = "user2@demo.dasisiheung.com",
        name = "정전시",
        role = UserRole.CREATOR,
        description = "확정 예약 1건, 찜 1곳",
        details = "지난 이용 후기 1개, 커뮤니티 공간 글",
    )
    val USER3 = DemoAccount(
        email = "user3@demo.dasisiheung.com",
        name = "한클래스",
        role = UserRole.CREATOR,
        description = "검토 중 신청 1건, 찜 1곳",
        details = "지난 이용 후기 1개, 커뮤니티 질문 글",
    )
    val USER4 = DemoAccount(
        email = "user4@demo.dasisiheung.com",
        name = "오체험",
        role = UserRole.CREATOR,
        description = "검토 중 신청 1건, 제공자와 1:1 대화",
        details = "찜 1곳, 지난 이용 후기 1개, 댓글",
    )

    val PROVIDERS = listOf(PROVIDER1, PROVIDER2, PROVIDER3)
    val USERS = listOf(USER1, USER2, USER3, USER4)
    val ALL = PROVIDERS + USERS

    fun findByEmail(email: String): DemoAccount? = ALL.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) }
}
