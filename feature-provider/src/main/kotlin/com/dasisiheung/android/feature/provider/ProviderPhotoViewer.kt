package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.platform.LocalWindowInfo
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
import coil3.size.Precision
import coil3.size.Scale
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** Use the same public web-photo policy as provider cards/detail: resolve server paths, reject local/custom schemes and credentials. */
internal fun viewerPhotoUrl(raw: String?): String? = providerPhotoUrl(raw)

/** Twice the screen's long edge provides zoom detail with a fixed decoded bitmap bound, including extreme inputs. */
internal fun viewerDecodePx(screenLongEdgePx: Int): Int = (screenLongEdgePx.toLong() * 2).coerceIn(1024L, 4096L).toInt()

/** The specification used by the actual Coil request; no unbounded original-size path. */
internal data class ViewerPhotoSpec(val url: String, val decodePx: Int) {
    override fun toString() = "ViewerPhotoSpec(decodePx=$decodePx)"
}
internal fun viewerPhotoSpec(raw: String?, screenLongEdgePx: Int): ViewerPhotoSpec? =
    viewerPhotoUrl(raw)?.let { ViewerPhotoSpec(it, viewerDecodePx(screenLongEdgePx)) }

/** Next scale and offset for a pinch/pan step: scale stays in 1..[MAX_ZOOM], and the picture cannot be dragged past its own edge. */
internal fun zoomStep(scale: Float, offset: Offset, zoom: Float, pan: Offset, box: IntSize): Pair<Float, Offset> {
    val next = (scale * zoom).coerceIn(1f, MAX_ZOOM)
    if (next <= 1f) return 1f to Offset.Zero
    val maxX = box.width * (next - 1f) / 2f
    val maxY = box.height * (next - 1f) / 2f
    val moved = offset + pan
    return next to Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
}

/**
 * Full-screen photo viewer for 공간 상세 (same behaviour as the creator's: swipe between photos, pinch or double-tap to
 * zoom, drag while zoomed, back or × to close). feature-explore's viewer is internal to that module, so this is the
 * provider-side counterpart; see docs/orchestration/requests.md for moving one into core-ui.
 */
@Composable
internal fun ProviderPhotoViewer(photos: List<String>, startIndex: Int, title: String, onDismiss: () -> Unit) {
    @Suppress("NAME_SHADOWING") val photos = photos.mapNotNull(::viewerPhotoUrl)
    if (photos.isEmpty()) return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
        // While a photo is zoomed, horizontal drags move the photo instead of turning the page.
        var zoomed by remember { mutableStateOf(false) }
        LaunchedEffect(pager.currentPage) { zoomed = false }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                ZoomablePhoto(photos[page], "$title 사진 ${page + 1}/${photos.size}") { if (pager.currentPage == page) zoomed = it }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).dsClickable(onClick = onDismiss, onClickLabel = "사진 닫기")
                    .semantics { contentDescription = "사진 닫기" },
                    contentAlignment = Alignment.Center) { DsIcon(UiR.drawable.ic_close, tint = Color.White, size = 22.dp) }
                if (photos.size > 1) Text("${pager.currentPage + 1} / ${photos.size}", style = DsType.captionMedium, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 6.dp))
            }
            Text(if (photos.size > 1) "옆으로 넘겨 다른 사진을 볼 수 있어요" else "두 번 탭하거나 두 손가락으로 벌려 확대해요",
                style = DsType.caption, color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun ZoomablePhoto(url: String, description: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var failed by remember(url) { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    val (s, o) = zoomStep(scale, offset, if (scale > 1f) 1f / scale else DOUBLE_TAP_ZOOM / scale, Offset.Zero, box)
                    scale = s; offset = o; onZoomChange(s > 1f)
                })
            }
            .pointerInput(Unit) {
                // Only two fingers, or a photo already zoomed, take the gesture; otherwise the pager gets the swipe.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.size > 1 || scale > 1f) {
                            val (s, o) = zoomStep(scale, offset, event.calculateZoom(), event.calculatePan(), box)
                            scale = s; offset = o; onZoomChange(s > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed && !it.changedToUp() })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (failed) Text("사진을 불러오지 못했어요", style = DsType.body, color = Color.White.copy(alpha = 0.8f))
        else {
            val context = LocalPlatformContext.current
            val window = LocalWindowInfo.current.containerSize
            val longEdge = maxOf(window.width, window.height)
            val spec = remember(url, longEdge) { viewerPhotoSpec(url, longEdge) } ?: return@Box
            val request = remember(spec, context) { ImageRequest.Builder(context).data(spec.url)
                .size(Size(spec.decodePx, spec.decodePx)).scale(Scale.FIT).precision(Precision.EXACT).build() }
            AsyncImage(request, description, Modifier.fillMaxSize().semantics { contentDescription = description }
                // Read in the draw phase so a pinch/drag step redraws the layer without recomposing the image.
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                contentScale = ContentScale.Fit, onError = { failed = true })
        }
    }
}
