package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Size
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * 사진 크게 보기. 검은 화면에 사진을 원본 크기로 불러 화면에 맞춰 보여 준다.
 * 여러 장이면 좌우로 넘기고, 두 손가락으로 벌리거나 두 번 탭하면 확대한다(확대 중에는 사진을 끌어 옮긴다).
 * 뒤로가기나 ×로 닫는다.
 */
@Composable
internal fun PhotoViewerDialog(photos: List<String>, startIndex: Int, title: String, onDismiss: () -> Unit) {
    if (photos.isEmpty()) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
        // 사진이 확대된 동안에는 옆으로 끌어도 페이지가 넘어가지 않고 사진이 움직인다.
        var zoomed by remember { mutableStateOf(false) }
        LaunchedEffect(pager.currentPage) { zoomed = false }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                ZoomableImage(
                    url = photos[page],
                    description = "$title 사진 ${page + 1}/${photos.size}",
                    onZoomChange = { if (pager.currentPage == page) zoomed = it },
                )
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .dsClickable(onClick = onDismiss, onClickLabel = "사진 닫기"),
                    contentAlignment = Alignment.Center,
                ) { DsIcon(UiR.drawable.ic_close, tint = Color.White, size = 22.dp) }
                if (photos.size > 1) {
                    Text(
                        "${pager.currentPage + 1} / ${photos.size}",
                        style = DsType.captionBold,
                        color = Color.White,
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Text(
                if (photos.size > 1) "옆으로 넘겨 다른 사진을 볼 수 있어요" else "두 번 탭하거나 두 손가락으로 벌려 확대해요",
                style = DsType.caption,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
    }
}

/** 사진 한 장. 두 손가락 확대·축소, 두 번 탭 확대, 확대 중 끌어 옮기기. 사진은 원본 크기로 불러온다. */
@Composable
private fun ZoomableImage(url: String, description: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var failed by remember(url) { mutableStateOf(false) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    fun setScale(s: Float) {
        scale = s.coerceIn(1f, MAX_ZOOM)
        offset = if (scale <= 1f) Offset.Zero else clamp(offset, scale)
        onZoomChange(scale > 1f)
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { setScale(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM) })
            }
            .pointerInput(Unit) {
                // 두 손가락이거나 이미 확대된 상태일 때만 제스처를 가져간다. 그 밖에는 페이저가 옆으로 넘긴다.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.size > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val next = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                            scale = next
                            offset = if (next <= 1f) Offset.Zero else clamp(offset + pan, next)
                            onZoomChange(next > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed && !it.changedToUp() })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Text("사진을 불러오지 못했어요", style = DsType.body, color = Color.White.copy(alpha = 0.8f))
        } else {
            val context = LocalPlatformContext.current
            val request = remember(url) { ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).build() }
            AsyncImage(
                model = request,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().semantics { contentDescription = description }.graphicsLayer(
                    scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y,
                ),
            )
        }
    }
}
