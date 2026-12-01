package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.ui.DsImage
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR

/*
 * 03 탐색·신청 화면들이 함께 쓰는 작은 부품. 이름은 Figma 레이어 이름을 따른다(space-card, pill, section-head …).
 */

// ── 사진 자리 ───────────────────────────────────────────────

/** 공간 사진. 서버 주소의 사진을 불러오고, 없거나 실패하면 '이미지 없음'을 보인다([DsImage]). */
@Composable
internal fun SpacePhoto(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = DsRadius.sm,
    content: @Composable BoxScope.() -> Unit = {},
) = DsImage(url, modifier, corner = corner, content = content)

/** 사진 위 알약(pill). Raised = 흰 바탕 글자, Shade = 어두운 반투명(1 / 5), Point = 주황(지금 · 도예 마켓), Scrim = 진한 반투명. */
internal enum class PillTone { Raised, Shade, Scrim, Point, Surface }

@Composable
internal fun Pill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val c = Ds.colors
    val (bg, fg) = when (tone) {
        PillTone.Raised -> c.surfaceRaised to c.text
        PillTone.Shade -> c.shade to c.onMedia
        PillTone.Scrim -> c.scrim to c.onMedia
        PillTone.Point -> c.point to c.onPoint
        PillTone.Surface -> c.surface to c.textSub
    }
    Box(modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = if (tone == PillTone.Shade || tone == PillTone.Surface) DsType.captionStrong else DsType.captionBold, color = fg, maxLines = 1)
    }
}

/**
 * v3/FavButton. 터치 영역 44(Figma fav-hit), Off = 흰 테두리 하트(사진 위), On = 주황 채움.
 * 누르면 찜이 켜지고 꺼진다(켜지면 화면이 TOAST 찜 추가를 띄운다).
 */
@Composable
internal fun FavButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, onPhoto: Boolean = true) {
    Box(
        modifier.size(44.dp).clip(CircleShape)
            .dsClickable(role = Role.Switch, onClick = onToggle)
            .semantics {
                contentDescription = "찜"
                stateDescription = if (on) "찜함" else "찜 안 함"
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            on -> DsIcon(UiR.drawable.ic_heart_fill, tint = Ds.colors.point, size = iconSize)
            onPhoto -> androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(UiR.drawable.ic_fav_photo), contentDescription = null, modifier = Modifier.size(iconSize),
            )
            else -> DsIcon(UiR.drawable.ic_heart, tint = Ds.colors.text, size = iconSize)
        }
    }
}

// ── 공간 카드 ───────────────────────────────────────────────

/** 별점 행: ★ 4.6 (14). */
@Composable
internal fun RatingRow(rating: Double, count: Int, modifier: Modifier = Modifier, starSize: Dp = 12.dp) {
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = "별점 $rating, 후기 ${count}개" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        DsIcon(UiR.drawable.ic_star_fill, tint = Ds.colors.star, size = starSize)
        Text("$rating", style = DsType.captionBold, color = Ds.colors.text)
        Text("($count)", style = DsType.caption, color = Ds.colors.textSub)
    }
}

/** 가격: 30,000원 /일. 가격이 없으면 '가격 문의'(color/text-sub). [large]는 v3/Price(17). */
@Composable
internal fun PriceText(price: Int?, unit: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val c = Ds.colors
    if (price == null) {
        Text("가격 문의", style = if (large) DsType.price else DsType.labelBold, color = c.textSub, modifier = modifier)
        return
    }
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(formatWon(price), style = if (large) DsType.price else DsType.labelBold, color = c.text)
        Text("/$unit", style = DsType.caption, color = c.textSub, modifier = Modifier.padding(bottom = if (large) 3.dp else 1.dp))
    }
}

/** 홈 인기 공간 캐러셀 카드(space-card, 사진 156). */
@Composable
internal fun SpaceCardSmall(space: Space, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.width(156.dp).dsClickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SpacePhoto(space.thumbnailUrl, Modifier.size(156.dp)) {
            space.highlights.firstOrNull()?.let { Pill(it, PillTone.Raised, Modifier.align(Alignment.TopStart).padding(8.dp)) }
            FavButton(favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${space.region.label} · ${space.activities.first().shortLabel()}", style = DsType.captionStrong, color = Ds.colors.textSub)
            Text(space.name, style = DsType.captionStrong, color = Ds.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            RatingRow(space.rating, space.reviewCount)
            PriceText(space.pricePerUnit, space.priceUnit, Modifier.padding(top = 4.dp))
        }
    }
}

/** 홈 '우리 동네 공간' 큰 카드(space-card-lg, 사진 200). */
@Composable
internal fun SpaceCardLarge(space: Space, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().dsClickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SpacePhoto(space.thumbnailUrl, Modifier.fillMaxWidth().height(200.dp), corner = 16.dp) {
            Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                space.highlights.forEach { Pill(it, PillTone.Raised) }
            }
            if (space.photoCount > 1) Pill("1 / ${space.photoCount}", PillTone.Shade, Modifier.align(Alignment.BottomEnd).padding(12.dp))
            FavButton(favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp), iconSize = 28.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${space.activities.first().shortLabel()} · ${space.region.label}", style = DsType.captionStrong, color = Ds.colors.textSub, modifier = Modifier.weight(1f))
                RatingRow(space.rating, space.reviewCount)
            }
            Text(space.name, style = DsType.subhead, color = Ds.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${space.areaM2}㎡${space.capacitySuffix}", style = DsType.caption, color = Ds.colors.textSub)
            PriceText(space.pricePerUnit, space.priceUnit, Modifier.align(Alignment.End).padding(top = 2.dp), large = true)
        }
    }
}

/**
 * 공간 탐색 목록 카드(USR-01). 사진은 화면에 들어올 때만 받으므로 받기 전 자리(color/surface)를 먼저 그린다.
 */
@Composable
internal fun SpaceListCard(space: Space, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth().dsClickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SpacePhoto(space.thumbnailUrl, Modifier.fillMaxWidth().height(204.dp), corner = DsRadius.card) {
            if (space.availableToday) {
                // 사진 위에서도 읽히도록 흰 알약에 올린다.
                Pill("오늘 예약 가능", PillTone.Raised, Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 14.dp))
            }
            FavButton(favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text("${space.region.label} · ${space.areaM2}㎡${space.capacitySuffix}", style = DsType.caption, color = c.textSub)
        Text(space.name, style = DsType.headingL, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        RatingRow(space.rating, space.reviewCount)
        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val price = space.pricePerUnit
            if (price == null) {
                Text("가격 문의", style = DsType.price, color = c.textSub)
            } else {
                Text(formatWon(price), style = DsType.price, color = c.text)
                Text("/ ${space.priceUnit}", style = DsType.caption, color = c.textSub, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}

/** v3/Skeleton · SpaceCard: 사진 자리 + 글 3줄. 목록 첫 로딩과 다음 페이지 로딩에 쓴다. */
@Composable
internal fun SkeletonSpaceCard(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DsSkeleton(Modifier.fillMaxWidth().height(180.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.width(120.dp).height(12.dp))
        DsSkeleton(Modifier.width(240.dp).height(12.dp))
        DsSkeleton(Modifier.width(90.dp).height(12.dp))
    }
}

// ── 검색·필터 ───────────────────────────────────────────────

/** 공간명·활동 목적 검색창(search). 누르면 [onClick], 입력은 탐색 화면이 맡는다. */
@Composable
internal fun SearchPill(placeholder: String, modifier: Modifier = Modifier, height: Dp = 48.dp, radius: Dp = 24.dp, onClick: () -> Unit) {
    Row(
        modifier.height(height).clip(RoundedCornerShape(radius)).background(Ds.colors.surface)
            .dsClickable(onClick = onClick, onClickLabel = "검색").padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DsIcon(UiR.drawable.ic_search, tint = Ds.colors.text, size = 20.dp)
        Text(placeholder, style = DsType.label, color = Ds.colors.textSub, maxLines = 1)
    }
}

/** 동그란 회색 아이콘 버튼(지도·목록·내 위치). 48 터치 영역. */
@Composable
internal fun RoundIconButton(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, raised: Boolean = false) {
    val c = Ds.colors
    Box(
        modifier.size(48.dp).clip(CircleShape).background(if (raised) c.surfaceRaised else c.surface)
            .dsClickable(onClick = onClick).semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) { DsIcon(icon, tint = c.text, size = 22.dp) }
}

/** '필터 n' 버튼(filter-btn): 테두리 알약 + 필터 아이콘. */
@Composable
internal fun FilterButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "필터") {
    val c = Ds.colors
    Row(
        modifier.height(40.dp).clip(CircleShape).border(1.5.dp, c.text, CircleShape).dsClickable(onClick = onClick)
            .padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DsIcon(UiR.drawable.ic_filter, tint = c.text, size = 18.dp)
        Text(if (count > 0) "$label $count" else label, style = DsType.label, color = c.text)
    }
}

/** 고른 조건 칩(검정 바탕 + ×). 누르면 그 조건을 뺀다. */
@Composable
internal fun RemovableChip(label: String, onRemove: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(c.text).dsClickable(onClick = onRemove, onClickLabel = "$label 조건 빼기")
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = DsType.label, color = c.bg)
        DsIcon(UiR.drawable.ic_close, tint = c.bg, size = 16.dp)
    }
}

/** 섹션 제목 행(v3/SectionHead): 제목 + 오른쪽 작은 링크(전체보기 ›). 링크 터치 영역 48. */
@Composable
internal fun SectionHead(title: String, modifier: Modifier = Modifier, action: String? = null, @DrawableRes actionIcon: Int = UiR.drawable.ic_right_14, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = DsType.heading, color = Ds.colors.text, modifier = Modifier.weight(1f))
        if (action != null) {
            Row(Modifier.heightIn(min = 48.dp).dsClickable(onClick = onAction), verticalAlignment = Alignment.CenterVertically) {
                Text(action, style = DsType.captionStrong, color = Ds.colors.textSub)
                DsIcon(actionIcon, tint = Ds.colors.textSub, size = 14.dp)
            }
        }
    }
}

// ── 신청·상세 공통 ──────────────────────────────────────────

/** 회색 면 표(key-value). 라벨은 caption, 값은 오른쪽 정렬. [strong]은 금액처럼 크게. */
@Composable
internal fun KeyValueRow(label: String, value: String, strong: Boolean = false, valueColor: Color = Ds.colors.text) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.padding(end = 12.dp))
        Text(
            value,
            style = if (strong) DsType.headingL else DsType.bodyStrong,
            color = valueColor,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/** 회색 안내(note): ⓘ + 글. */
@Composable
internal fun InfoNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.surface).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DsIcon(UiR.drawable.ic_info, tint = Ds.colors.textSub, size = 16.dp, modifier = Modifier.padding(top = 1.dp))
        Text(text, style = DsType.caption, color = Ds.colors.textSub)
    }
}

/** 신청 단계 진행 막대(progress): '날짜와 인원 1/3' + 주황 트랙. */
@Composable
internal fun StepProgress(label: String, step: Int, total: Int = 3) {
    val c = Ds.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$total 단계 중 $step 단계, $label" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row {
            Text(label, style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
            Text("$step/$total", style = DsType.captionBold, color = c.pointText)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.surface)) {
            Box(Modifier.fillMaxWidth(step / total.toFloat()).height(4.dp).clip(CircleShape).background(c.point))
        }
    }
}

/** 상태 배지(신청 완료 · 검토 중 등). 주황·빨강·회색 세 가지. */
internal enum class BadgeTone { Point, Danger, Neutral }

@Composable
internal fun StatusBadge(text: String, tone: BadgeTone) {
    val c = Ds.colors
    val (bg, fg) = when (tone) {
        BadgeTone.Point -> c.pointTint to c.pointText
        BadgeTone.Danger -> c.surface to c.danger
        BadgeTone.Neutral -> c.surface to c.text
    }
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = DsType.captionBold, color = fg)
    }
}

/** 검색·목록 화면에서 쓰는 날짜 · 인원 선택 바. 미선택 시 '날짜 선택' / '인원 선택'을 보여 준다. */
@Composable
internal fun ExploreDatePeopleBar(
    dateRange: Pair<java.time.LocalDate, java.time.LocalDate>?,
    headcount: Int?,
    onTapDate: () -> Unit,
    onClearDate: () -> Unit,
    onTapPeople: () -> Unit,
    onClearPeople: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.bg)
            .border(1.dp, c.line, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .dsClickable(onClick = onTapDate, onClickLabel = dateRange?.let { "이용 날짜 ${formatHomeRange(it.first, it.second)}" } ?: "이용 날짜 선택")
                    .padding(start = 12.dp, end = if (dateRange == null) 12.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsIcon(UiR.drawable.ic_calendar, tint = if (dateRange != null) c.point else c.textSub, size = 16.dp)
                Text(
                    dateRange?.let { formatHomeRange(it.first, it.second) } ?: "날짜 선택",
                    style = DsType.captionStrong,
                    color = if (dateRange != null) c.text else c.textSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (dateRange != null) {
                Box(
                    Modifier
                        .size(width = 32.dp, height = 48.dp)
                        .dsClickable(onClick = onClearDate, onClickLabel = "이용 날짜 초기화"),
                    contentAlignment = Alignment.Center,
                ) {
                    DsIcon(UiR.drawable.ic_close, tint = c.textSub, size = 14.dp)
                }
            }
        }
        Box(Modifier.width(1.dp).height(20.dp).background(c.line))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .dsClickable(onClick = onTapPeople, onClickLabel = headcount?.let { "이용 인원 ${it}명" } ?: "이용 인원 선택")
                    .padding(start = 12.dp, end = if (headcount == null) 12.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsIcon(UiR.drawable.ic_person, tint = if (headcount != null) c.point else c.textSub, size = 16.dp)
                Text(
                    headcount?.let { "${it}명" } ?: "인원 선택",
                    style = DsType.captionStrong,
                    color = if (headcount != null) c.text else c.textSub,
                    maxLines = 1,
                )
            }
            if (headcount != null) {
                Box(
                    Modifier
                        .size(width = 32.dp, height = 48.dp)
                        .dsClickable(onClick = onClearPeople, onClickLabel = "이용 인원 초기화"),
                    contentAlignment = Alignment.Center,
                ) {
                    DsIcon(UiR.drawable.ic_close, tint = c.textSub, size = 14.dp)
                }
            }
        }
    }
}

/** 활동 분류의 짧은 이름(카드 메타): '팝업 판매' → '팝업'. */
internal fun com.dasisiheung.android.core.data.explore.ActivityType.shortLabel() = label.substringBefore(' ')
