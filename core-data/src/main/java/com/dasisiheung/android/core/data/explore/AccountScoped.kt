package com.dasisiheung.android.core.data.explore

/**
 * 계정에 묶인 상태(대화방 번호, 신청서 초안, 찜 요약, 최근 검색 등)를 메모리에 들고 있는 저장소.
 * 저장소는 앱 전체에 하나(@Singleton)라서, 로그아웃·계정 전환 때 비우지 않으면 다음 계정이 이전 계정의 상태를 쓰게 된다.
 */
interface AccountScoped {
    fun clearAccountState()
}
