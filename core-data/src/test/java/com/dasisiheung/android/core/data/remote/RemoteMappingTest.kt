package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.Region
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 서버 응답(실제 서버가 내려 준 모양)을 읽고 앱 모델로 바꾸는 규칙. 네트워크는 쓰지 않는다. */
class RemoteMappingTest {
    private inline fun <reified T> decode(json: String): T = ApiJson.decodeFromString(json)

    @Test
    fun `빈 공간 목록 응답을 읽는다`() {
        val r = decode<ApiResult<PageDto<SpaceSummaryDto>>>(
            """{"success":true,"data":{"content":[],"page":0,"size":2,"totalElements":0,"totalPages":0,"hasNext":false}}""",
        )
        assertTrue(r.success)
        assertEquals(0, r.data!!.content.size)
        assertFalse(r.data!!.hasNext)
    }

    @Test
    fun `실패 응답은 코드와 입력칸별 이유를 담는다`() {
        val r = decode<ApiResult<JsonElement>>(
            """{"success":false,"error":{"code":"INVALID_INPUT","message":"요청 값이 올바르지 않습니다.","fieldErrors":[{"field":"password","reason":"must not be blank"}]}}""",
        )
        assertFalse(r.success)
        assertEquals("INVALID_INPUT", r.error!!.code)
        assertEquals("password", r.error!!.fieldErrors!!.single().field)
    }

    @Test
    fun `모르는 필드와 null 값이 있어도 읽는다`() {
        val dto = decode<SpaceDetailDto>(
            """{"id":7,"region":"BAEGOT","title":"배곧 상가","description":null,"rules":"퇴실 전 청소\n원상복구","address":"시흥시 배곧4로 1",
               "buildingName":null,"latitude":37.38,"longitude":126.73,"areaSqm":33.5,"dailyPrice":30000,
               "facilities":["WIFI","PARKING","UNKNOWN_NEW"],"activityTypes":["POPUP_STORE","MEETING"],
               "availableDates":["2026-11-10"],"photos":[{"id":2,"url":"b.jpg","sortOrder":1},{"id":1,"url":"a.jpg","sortOrder":0}],
               "provider":{"id":3,"name":"제공자"},"favoriteCount":2,"reviewCount":1,"ratingAverage":4.5,"favorited":true,"futureField":123}""",
        )
        val space = dto.toSpace()
        assertEquals("7", space.id)
        assertEquals(Region.BAEGOT, space.region)
        assertEquals(listOf(ActivityType.POPUP, ActivityType.MEETUP), space.activities)
        assertEquals(30_000, space.pricePerUnit)
        assertEquals(34, space.areaM2) // 33.5 반올림
        assertEquals(0, space.capacity) // 서버에 수용 인원이 없다
        assertEquals(2, space.facilities.size) // 모르는 시설 코드는 건너뛴다
        assertEquals(listOf("a.jpg", "b.jpg"), space.photoUrls) // sortOrder 순
        assertEquals("a.jpg", space.thumbnailUrl)
        assertEquals(listOf("퇴실 전 청소", "원상복구"), space.rules)
        assertEquals("space-7", space.host.conversationId)
    }

    @Test
    fun `공간 가격이 0이면 가격 문의로 본다`() {
        val space = decode<SpaceSummaryDto>("""{"id":1,"title":"a","dailyPrice":0}""").toSpace()
        assertNull(space.pricePerUnit)
    }

    @Test
    fun `서버 신청 상태를 앱 상태로 바꾼다`() {
        val today = LocalDate.of(2026, 11, 5)
        assertEquals(ApplicationStatus.REVIEWING, appStatus("PENDING", today, today))
        assertEquals(ApplicationStatus.CONFIRMED, appStatus("APPROVED", today.plusDays(1), today))
        assertEquals(ApplicationStatus.CONFIRMED, appStatus("APPROVED", today, today))
        assertEquals(ApplicationStatus.COMPLETED, appStatus("APPROVED", today.minusDays(1), today))
        assertEquals(ApplicationStatus.REJECTED, appStatus("REJECTED", today, today))
        assertEquals(ApplicationStatus.CANCELED, appStatus("CANCELLED", today, today))
        assertEquals(ApplicationStatus.AUTO_CLOSED, appStatus("CLOSED", today, today))
    }

    @Test
    fun `신청 상세를 앱 신청으로 바꾼다`() {
        val app = decode<ApplicationDto>(
            """{"id":12,"status":"REJECTED","statusReason":"정비 예정","space":{"id":5,"title":"공방","region":"JEONGWANG","address":"a"},
               "activityType":"EXHIBITION","activityTitle":"사진전","plan":"p","headcount":4,"startDate":"2026-12-01","endDate":"2026-12-03",
               "days":3,"listDailyPrice":20000,"listTotalPrice":60000,"totalPrice":50000,"negotiationStatus":"WAITING_PROVIDER",
               "pendingOfferAmount":50000,"offers":[],"createdAt":"2026-11-05T13:37:03.927019771+09:00"}""",
        ).toApplication()
        assertEquals("12", app.id)
        assertEquals("5", app.spaceId)
        assertEquals("전시 · 사진전", app.activitySummary)
        assertEquals(3, app.days)
        assertEquals(50_000, app.proposedPrice)
        assertEquals("정비 예정", app.rejectReason)
        assertEquals("2026.11.05", app.appliedAt)
        assertEquals("space-5", app.conversationId)
    }

    @Test
    fun `시각은 오프셋이 있어도 없어도 읽는다`() {
        assertEquals(LocalDateTime.of(2026, 11, 5, 13, 37, 3, 927_019_771), "2026-11-05T13:37:03.927019771+09:00".toDateTime())
        assertEquals(LocalDateTime.of(2026, 11, 5, 13, 37), "2026-11-05T13:37:00".toDateTime())
        assertNull("".toDateTime())
        assertNull(null.toDateTime())
    }

    @Test
    fun `얼마 전 표시`() {
        val now = LocalDateTime.of(2026, 11, 5, 12, 0)
        assertEquals("방금", "2026-11-05T11:59:40".agoLabel(now))
        assertEquals("5분 전", "2026-11-05T11:55:00".agoLabel(now))
        assertEquals("3시간 전", "2026-11-05T09:00:00".agoLabel(now))
        assertEquals("2일 전", "2026-11-03T12:00:00".agoLabel(now))
        assertEquals("2026.10.01", "2026-10-01T12:00:00".agoLabel(now))
    }

    @Test
    fun `커뮤니티 분류를 서버 분류와 주고받는다`() {
        assertEquals("RECRUIT", CommunityCategoryMap.toServer(PostCategory.NETWORKING))
        assertEquals("LOCAL_NEWS", CommunityCategoryMap.toServer(PostCategory.LOCAL_INFO))
        assertEquals("QUESTION", CommunityCategoryMap.toServer(PostCategory.QUOTE))
        PostCategory.entries.forEach { assertEquals(it, CommunityCategoryMap.fromServer(CommunityCategoryMap.toServer(it))) }
        // 앱에 없는 분류(공지)도 목록에서 사라지지 않는다.
        assertEquals(PostCategory.LOCAL_INFO, CommunityCategoryMap.fromServer("NOTICE"))
        assertEquals("공지", CommunityCategoryMap.label("NOTICE"))
    }

    @Test
    fun `활동 분류를 서버 코드와 주고받는다`() {
        ActivityType.entries.forEach { assertEquals(it, it.toApi().toActivityType()) }
        assertEquals("POPUP_STORE", ActivityType.POPUP.toApi())
        assertEquals("MEETING", ActivityType.MEETUP.toApi())
        assertNull("ETC".toActivityType())
    }
}
