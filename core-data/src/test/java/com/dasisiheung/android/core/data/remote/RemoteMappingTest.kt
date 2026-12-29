package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.Region
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** 서버 응답(실제 서버가 내려 준 모양)을 읽고 앱 모델로 바꾸는 규칙. 네트워크는 쓰지 않는다. */
class RemoteMappingTest {
    private val imageUrls = ImageUrlResolver("")

    private inline fun <reified T> decode(json: String): T = ApiJson.decodeFromString(json)

    @Test
    fun `신청 응답의 협상 상태와 제안 내역을 읽는다`() {
        val dto = decode<ApplicationDto>(
            """{"id":3,"status":"PENDING","startDate":"2026-12-01","endDate":"2026-12-03","totalPrice":90000,"negotiationStatus":"WAITING_APPLICANT","pendingOfferAmount":90000,
               "offers":[{"id":1,"proposerSide":"APPLICANT","proposerName":"창작","amount":70000,"createdAt":"2026-11-16T09:05:00"},
                         {"id":2,"proposerSide":"PROVIDER","proposerName":"제공","amount":90000,"message":"이 금액이 최선이에요","createdAt":"2026-11-16T14:30:00"}]}""",
        )
        val app = dto.toApplication(imageUrls, LocalDate.of(2026, 11, 20))
        assertEquals(com.dasisiheung.android.core.data.explore.NegotiationStatus.WAITING_APPLICANT, app.negotiation)
        assertTrue(app.awaitingMyAnswer)
        assertEquals(listOf(true, false), app.offers.map { it.fromMe })
        assertEquals("11.16 14:30", app.offers[1].at)
        assertEquals("이 금액이 최선이에요", app.offers[1].message)
    }

    @Test
    fun `모르는 협상 상태는 협상 없음으로 본다`() {
        assertEquals(com.dasisiheung.android.core.data.explore.NegotiationStatus.NONE, com.dasisiheung.android.core.data.explore.NegotiationStatus.from("NEW_CODE"))
    }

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
               "availableDates":["2026-11-10"],"photos":[{"id":2,"url":"https://abc.supabase.co/b.jpg","sortOrder":1},{"id":1,"url":"https://abc.supabase.co/a.jpg","sortOrder":0}],
               "provider":{"id":3,"name":"제공자"},"favoriteCount":2,"reviewCount":1,"ratingAverage":4.5,"favorited":true,"futureField":123}""",
        )
        val space = dto.toSpace(imageUrls)
        assertEquals("7", space.id)
        assertEquals(Region.BAEGOT, space.region)
        assertEquals(listOf(ActivityType.POPUP, ActivityType.MEETUP), space.activities)
        assertEquals(30_000, space.pricePerUnit)
        assertEquals(34, space.areaM2) // 33.5 반올림
        assertEquals(0, space.capacity) // 서버가 수용 인원을 정하지 않으면 null → 0(정보 없음)
        assertTrue(space.negotiable) // 값이 없으면 협의 가능(서버 기본값 true)
        assertEquals(2, space.facilities.size) // 모르는 시설 코드는 건너뛴다
        assertEquals(listOf("https://abc.supabase.co/a.jpg", "https://abc.supabase.co/b.jpg"), space.photoUrls) // sortOrder 순
        assertEquals("https://abc.supabase.co/a.jpg", space.thumbnailUrl)
        assertEquals(listOf("퇴실 전 청소", "원상복구"), space.rules)
        assertEquals("space-7", space.host.conversationId)
    }

    @Test
    fun `공간 가격이 0이면 가격 문의로 본다`() {
        val space = decode<SpaceSummaryDto>("""{"id":1,"title":"a","dailyPrice":0}""").toSpace(imageUrls)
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
        ).toApplication(imageUrls)
        assertEquals("12", app.id)
        assertEquals("5", app.spaceId)
        assertEquals("전시 · 사진전", app.activitySummary)
        assertEquals(3, app.days)
        assertEquals(50_000, app.proposedPrice)
        assertEquals("정비 예정", app.rejectReason)
        assertEquals("2026.11.05", app.appliedAt)
        assertEquals("application-12", app.conversationId) // 서버가 대화 번호를 안 주면 신청 번호로 가리킨다
    }

    @Test
    fun `신청에 대화 번호가 있으면 그 번호를 쓴다`() {
        val app = decode<ApplicationDto>(
            """{"id":12,"status":"PENDING","space":{"id":5,"title":"공방"},"startDate":"2026-12-01","endDate":"2026-12-03","conversationId":77}""",
        ).toApplication(imageUrls)
        assertEquals("77", app.conversationId)
        val summary = decode<ApplicationSummaryDto>(
            """{"id":13,"status":"PENDING","spaceId":5,"startDate":"2026-12-01","endDate":"2026-12-03","conversationId":null}""",
        ).toApplication(imageUrls)
        assertEquals("application-13", summary.conversationId)
    }

    @Test
    fun `공간의 수용 인원과 협의 가능 여부를 읽는다`() {
        val summary = decode<SpaceSummaryDto>("""{"id":1,"title":"a","maxCapacity":30,"priceNegotiable":false}""").toSpace(imageUrls)
        assertEquals(30, summary.capacity)
        assertFalse(summary.negotiable)
        val unset = decode<SpaceSummaryDto>("""{"id":2,"title":"b","maxCapacity":null,"priceNegotiable":true}""").toSpace(imageUrls)
        assertEquals(0, unset.capacity)
        assertTrue(unset.negotiable)
    }

    @Test
    fun `공간 상세의 비품은 이름과 수량으로 보이고 시설이 뒤에 붙는다`() {
        val space = decode<SpaceDetailDto>(
            """{"id":7,"title":"a","facilities":["WIFI"],"equipment":[{"name":"빔 프로젝터","quantity":2},{"name":"의자","quantity":10}],
               "maxCapacity":15,"priceNegotiable":false}""",
        ).toSpace(imageUrls)
        assertEquals(listOf("빔 프로젝터", "의자", "와이파이"), space.equipment.map { it.name })
        assertEquals("2개", space.equipment.first().note)
        assertEquals(15, space.capacity)
        assertFalse(space.negotiable)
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
    fun `커뮤니티 분류는 서버 분류와 이름이 같다`() {
        PostCategory.entries.forEach { assertEquals(it, CommunityCategoryMap.fromServer(CommunityCategoryMap.toServer(it))) }
        assertEquals("SPACE_STORY", CommunityCategoryMap.toServer(PostCategory.SPACE_STORY))
        assertEquals("공지", PostCategory.NOTICE.label)
        // 모르는 새 분류가 와도 글이 사라지지 않는다.
        assertEquals(PostCategory.LOCAL_NEWS, CommunityCategoryMap.fromServer("SOMETHING_NEW"))
    }

    @Test
    fun `사진 주소는 전체 주소면 그대로, 경로만 오면 서버 주소를 붙인다`() {
        val first = ImageUrlResolver("https://api.example.com/")
        val second = ImageUrlResolver("https://another.example")
        val space = SpaceSummaryDto(id = 1, title = "Space", thumbnailUrl = "/files/a.jpg")

        assertEquals("https://abc.supabase.co/a.jpg", first.resolve(" https://abc.supabase.co/a.jpg "))
        assertEquals("http://images.example/a.jpg", first.resolve("http://images.example/a.jpg"))
        assertEquals("https://api.example.com/files/a.jpg", space.toSpace(first).thumbnailUrl)
        assertEquals("https://another.example/files/a.jpg", space.toSpace(second).thumbnailUrl)
        assertEquals("https://api.example.com/files/a.jpg", first.resolve("files/a.jpg"))
        assertNull(first.resolve(null))
        assertNull(first.resolve("  "))
    }

    @Test
    fun `활동 분류를 서버 코드와 주고받는다`() {
        ActivityType.entries.forEach { assertEquals(it, it.toApi().toActivityType()) }
        assertEquals("POPUP_STORE", ActivityType.POPUP.toApi())
        assertEquals("MEETING", ActivityType.MEETUP.toApi())
        assertNull("ETC".toActivityType())
    }

    @Test
    fun `공간 상세 DTO는 buildingUseEtc 선택 필드를 읽는다`() {
        val withEtc = decode<SpaceDetailDto>("""{"id":7,"buildingUse":"ETC","buildingUseEtc":"복합 문화 공간"}""")
        assertEquals("ETC", withEtc.buildingUse)
        assertEquals("복합 문화 공간", withEtc.buildingUseEtc)
        val withoutEtc = decode<SpaceDetailDto>("""{"id":8,"buildingUse":"SALES"}""")
        assertNull(withoutEtc.buildingUseEtc)
    }

    @Test
    fun `댓글 DTO의 작성자 ID와 수정 시각을 읽는다`() {
        val edited = decode<CommentDto>(
            """{"id":11,"postId":5,"author":{"id":42,"name":"창작자","role":"USER"},"content":"수정본","createdAt":"2026-11-18T10:00:00","editedAt":"2026-11-18T10:05:00"}""",
        )
        val fresh = decode<CommentDto>(
            """{"id":12,"postId":5,"author":{"id":99,"name":"이웃","role":"USER"},"content":"원본"}""",
        )
        assertEquals(42L, edited.author?.id)
        assertEquals("2026-11-18T10:05:00", edited.editedAt)
        assertNull(fresh.editedAt)
    }

    @Test
    fun `공간 DTO의 위도 경도를 앱 모델로 전달하고 유효 좌표를 판별한다`() {
        val valid = decode<SpaceDetailDto>("""{"id":1,"title":"배곧 공간","latitude":37.3696,"longitude":126.7279}""").toSpace(imageUrls)
        val zero = decode<SpaceDetailDto>("""{"id":2,"title":"좌표 없음"}""").toSpace(imageUrls)
        assertEquals(37.3696, valid.latitude, 0.0001)
        assertEquals(126.7279, valid.longitude, 0.0001)
        assertTrue(valid.hasValidCoordinates)
        assertFalse(zero.hasValidCoordinates)
    }

    @Test
    fun `이용 신청 제출 시 공간 허용 활동·정원·정가 상한·날짜를 맞춘다`() {
        val server = MockWebServer().apply { start() }
        try {
            val fixedToday = LocalDate.of(2026, 11, 20)
            val api = backendRetrofit(server.url("/").toString(), OkHttpClient()).create<DasiApi>()
            val repo = RemoteApplicationRepository(api, imageUrls, today = { fixedToday })

            // 1) 허용 활동(EXHIBITION만 허용), 정원 5명 클램프, dailyPrice=0이면 제안 금액(offerAmount) 생략
            server.enqueue(
                MockResponse.Builder().code(200).body(
                    """{"success":true,"data":{"id":9,"title":"전시공간","dailyPrice":0,"maxCapacity":5,"priceNegotiable":true,"activityTypes":["EXHIBITION"],"availableDates":["2026-12-01","2026-12-02"]}}""",
                ).build(),
            )
            server.enqueue(
                MockResponse.Builder().code(201).body(
                    """{"success":true,"data":{"id":101,"status":"PENDING","startDate":"2026-12-01","endDate":"2026-12-02","totalPrice":0}}""",
                ).build(),
            )
            repo.startDraft("9")
            repo.updateDraft {
                it.copy(
                    start = LocalDate.of(2026, 12, 1),
                    end = LocalDate.of(2026, 12, 2),
                    people = 20,
                    noticeChecked = true,
                    purpose = "팝업 판매 작품 전시",
                    plan = "작품 전시 계획",
                    price = "50000",
                    equipment = "조명 2개",
                )
            }
            val app = runBlocking { repo.submit() }
            assertEquals("101", app.id)
            assertEquals("/api/v1/spaces/9", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            val applyBody = server.takeRequest(5, TimeUnit.SECONDS)?.body?.utf8().orEmpty()
            assertTrue(applyBody.contains(""""activityType":"EXHIBITION""""))
            assertTrue(applyBody.contains(""""headcount":5"""))
            assertFalse(applyBody.contains(""""offerAmount""""))
            assertTrue(applyBody.contains("필요 비품: 조명 2개"))

            // 2) 희망 대관료가 일수 × 등록가 합계를 넘기면 제출 전에 막는다
            server.enqueue(
                MockResponse.Builder().code(200).body(
                    """{"success":true,"data":{"id":10,"title":"일반공간","dailyPrice":10000,"maxCapacity":20,"priceNegotiable":true,"activityTypes":["POPUP_STORE"]}}""",
                ).build(),
            )
            repo.startDraft("10")
            repo.updateDraft {
                it.copy(
                    start = LocalDate.of(2026, 12, 1),
                    end = LocalDate.of(2026, 12, 2),
                    people = 4,
                    noticeChecked = true,
                    purpose = "팝업 판매",
                    plan = "판매 계획",
                    price = "25000",
                )
            }
            val priceErr = assertThrows(ApiException::class.java) { runBlocking { repo.submit() } }
            assertEquals("INVALID_OFFER_PRICE", priceErr.code)
            assertEquals("/api/v1/spaces/10", server.takeRequest(5, TimeUnit.SECONDS)?.target)
            assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))

            // 3) 열려 있지 않은 날이 기간에 포함되면 제출 전에 막는다
            server.enqueue(
                MockResponse.Builder().code(200).body(
                    """{"success":true,"data":{"id":11,"title":"부분오픈","dailyPrice":10000,"maxCapacity":20,"priceNegotiable":false,"activityTypes":["POPUP_STORE"],"availableDates":["2026-12-01"]}}""",
                ).build(),
            )
            repo.startDraft("11")
            repo.updateDraft {
                it.copy(
                    start = LocalDate.of(2026, 12, 1),
                    end = LocalDate.of(2026, 12, 2),
                    people = 2,
                    noticeChecked = true,
                    purpose = "팝업 판매",
                    plan = "계획",
                )
            }
            val dateErr = assertThrows(ApiException::class.java) { runBlocking { repo.submit() } }
            assertEquals("PERIOD_NOT_AVAILABLE", dateErr.code)
        } finally {
            server.close()
        }
    }

    @Test
    fun `제안 거절 상태와 거절 사유 및 알림함 매핑을 읽는다`() {
        val dto = decode<ApplicationDto>(
            """{"id":9,"status":"PENDING","startDate":"2026-12-01","endDate":"2026-12-02","totalPrice":100000,
               "negotiationStatus":"OFFER_REJECTED","respondingSide":null,"offerableSides":["APPLICANT","PROVIDER"],
               "offers":[{"id":1,"proposerSide":"PROVIDER","proposerName":"제공자","amount":90000,"rejectedAt":"2026-11-20T01:10:00","rejectionMessage":"정가로 부탁해요","createdAt":"2026-11-20T01:00:00"}]}""",
        )
        val app = dto.toApplication(imageUrls, LocalDate.of(2026, 11, 20))
        assertEquals(com.dasisiheung.android.core.data.explore.NegotiationStatus.OFFER_REJECTED, app.negotiation)
        assertFalse(app.awaitingMyAnswer)
        assertTrue(app.canCounterOffer)
        assertEquals(setOf("APPLICANT", "PROVIDER"), app.offerableSides)
        assertTrue(app.offers.single().rejected)
        assertEquals("정가로 부탁해요", app.offers.single().rejectionMessage)

        val now = LocalDateTime.of(2026, 11, 20, 10, 30)
        val offerNoti = NotificationDto(
            id = 5,
            type = "PRICE_OFFER_REJECTED",
            title = "가격 제안 거절",
            body = "상대가 제안을 거절했습니다.",
            applicationId = 9,
            read = false,
            createdAt = "2026-11-20T10:20:00",
        ).toInboxItem(now)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.PRICE_OFFER, offerNoti.kind)
        assertEquals("9", offerNoti.targetId)
        assertTrue(offerNoti.unread)
        assertEquals("10분 전", offerNoti.time)

        val approvedNoti = NotificationDto(
            id = 6,
            type = "APPLICATION_APPROVED",
            title = "승인 완료",
            body = "예약이 확정되었습니다.",
            applicationId = 9,
            read = true,
            createdAt = "2026-11-20T10:25:00",
        ).toInboxItem(now)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.CONFIRMED, approvedNoti.kind)
        assertFalse(approvedNoti.unread)
    }

    @Test
    fun `후기 응답의 활동 유형과 이용 기간 및 제공자 답글을 매핑한다`() {
        val popup = decode<ReviewDto>(
            """{"id":101,"spaceId":42,"spaceTitle":"배곧 전시장","reviewerName":"로스터리","activityType":"POPUP_STORE",
               "startDate":"2026-11-01","endDate":"2026-11-03","rating":5,"content":"커피 팝업을 열기 좋았어요",
               "reply":"방문 감사합니다","repliedAt":"2026-11-05T10:00:00","createdAt":"2026-11-04T09:00:00.123456"}""",
        ).toReview()
        assertEquals("101", popup.id)
        assertEquals("로스터리", popup.author)
        assertEquals("2026.11.04", popup.date)
        assertEquals(ActivityType.POPUP, popup.activity)
        assertEquals(3, popup.usedDays)
        assertEquals("2026.11.01 ~ 2026.11.03", popup.usagePeriod)
        assertEquals("방문 감사합니다", popup.reply)

        val singleDay = decode<ReviewDto>(
            """{"id":102,"activityType":"EXHIBITION","startDate":"2026-10-15","endDate":"2026-10-15","rating":4,"content":"전시하기 편했어요"}""",
        ).toReview()
        assertEquals(ActivityType.EXHIBIT, singleDay.activity)
        assertEquals(1, singleDay.usedDays)
        assertEquals("2026.10.15", singleDay.usagePeriod)

        val invalidPeriod = decode<ReviewDto>(
            """{"id":103,"activityType":"UNKNOWN","startDate":"2026-11-05","endDate":"2026-11-01","rating":4,"content":"이전 후기"}""",
        ).toReview()
        assertNull(invalidPeriod.activity)
        assertNull(invalidPeriod.usagePeriod)
    }

    @Test
    fun `CHAT_MESSAGE 알림은 conversationId만 targetId로 매핑하고 applicationId를 오인하지 않는다`() {
        val now = LocalDateTime.of(2026, 11, 20, 10, 30)

        val withConversation = decode<NotificationDto>(
            """{"id":10,"type":"CHAT_MESSAGE","title":"새 메시지","body":"안녕하세요","applicationId":9,"conversationId":77,"read":false,"createdAt":"2026-11-20T10:28:00"}""",
        ).toInboxItem(now)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.MESSAGE, withConversation.kind)
        assertEquals("77", withConversation.targetId)
        assertTrue(withConversation.unread)

        val withoutConversation = decode<NotificationDto>(
            """{"id":11,"type":"CHAT_MESSAGE","title":"","body":"대화방 번호 없음","applicationId":9,"read":false,"createdAt":"2026-11-20T10:29:00"}""",
        ).toInboxItem(now)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.MESSAGE, withoutConversation.kind)
        assertEquals("", withoutConversation.targetId)
        assertEquals("새 메시지", withoutConversation.title)

        val nonPositiveConversation = NotificationDto(
            id = 12,
            type = "CHAT_MESSAGE",
            title = "새 메시지",
            body = "잘못된 번호",
            applicationId = 9,
            conversationId = 0,
        ).toInboxItem(now)
        assertEquals("", nonPositiveConversation.targetId)

        val applicationNoti = decode<NotificationDto>(
            """{"id":13,"type":"APPLICATION_APPROVED","title":"예약 확정","body":"확정됐어요","applicationId":9,"conversationId":77,"read":true}""",
        ).toInboxItem(now)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.CONFIRMED, applicationNoti.kind)
        assertEquals("9", applicationNoti.targetId)
    }
}
