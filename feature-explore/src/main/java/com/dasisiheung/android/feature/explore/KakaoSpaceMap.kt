package com.dasisiheung.android.feature.explore

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.graphics.createBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.R as UiR
import com.dasisiheung.android.core.ui.dsClickable
import com.kakao.vectormap.GestureType
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.KakaoMapSdk
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraAnimation
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle

data class MapCameraTarget(val latitude: Double, val longitude: Double, val zoomLevel: Int)

internal fun regionCameraTarget(region: Region?): MapCameraTarget = when (region) {
    null -> MapCameraTarget(latitude = 37.3517, longitude = 126.7250, zoomLevel = 12)
    Region.BAEGOT -> MapCameraTarget(latitude = 37.3685, longitude = 126.7270, zoomLevel = 14)
    Region.JEONGWANG -> MapCameraTarget(latitude = 37.3485, longitude = 126.7410, zoomLevel = 14)
    Region.GEOBUKSEOM -> MapCameraTarget(latitude = 37.3235, longitude = 126.6850, zoomLevel = 14)
}

internal fun priceMarkerText(space: Space): String {
    val price = space.pricePerUnit?.takeIf { it > 0 } ?: return "요금 문의"
    return if (price >= 10_000) {
        val man = price / 10_000.0
        if (man % 1.0 == 0.0) "${man.toInt()}만원" else "${"%.1f".format(man)}만원"
    } else {
        "%,d원".format(price)
    }
}

@Composable
internal fun KakaoSpaceMap(
    spaces: List<Space>,
    selectedId: String?,
    cameraTarget: MapCameraTarget,
    cameraTrigger: Int,
    userLocation: Pair<Double, Double>?,
    onSelect: (String) -> Unit,
    onFallbackList: () -> Unit,
    onUserCameraMove: (Double, Double) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    if (LocalInspectionMode.current) {
        PreviewMapCanvas(spaces, selectedId, onSelect, modifier)
        return
    }

    val sdkReady = remember { runCatching { KakaoMapSdk.isInitialized() }.getOrDefault(false) }
    var mapError by remember { mutableStateOf(false) }
    if (!sdkReady || mapError) {
        MapUnavailableFallback(
            hasKey = sdkReady,
            onFallbackList = onFallbackList,
            modifier = modifier,
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnCameraMove by rememberUpdatedState(onUserCameraMove)
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }

    val mapView = remember(context) {
        runCatching {
            MapView(context).also { view ->
                view.start(
                    object : MapLifeCycleCallback() {
                        override fun onMapDestroy() {}
                        override fun onMapError(error: Exception) {
                            Log.w("KakaoSpaceMap", "map error: ${error.javaClass.simpleName}")
                            mapError = true
                        }
                    },
                    object : KakaoMapReadyCallback() {
                        override fun onMapReady(map: KakaoMap) {
                            map.setOnLabelClickListener { _, _, label ->
                                val id = label.tag as? String ?: return@setOnLabelClickListener false
                                latestOnSelect(id)
                                true
                            }
                            map.setOnCameraMoveEndListener { _, position, gestureType ->
                                if (gestureType != GestureType.Unknown) {
                                    latestOnCameraMove(position.position.latitude, position.position.longitude)
                                }
                            }
                            kakaoMap = map
                        }

                        override fun getPosition(): LatLng =
                            LatLng.from(cameraTarget.latitude, cameraTarget.longitude)
                    },
                )
            }
        }.onFailure { t ->
            Log.w("KakaoSpaceMap", "MapView init failed", t)
            mapError = true
        }.getOrNull()
    }

    if (mapView == null || mapError) {
        MapUnavailableFallback(hasKey = sdkReady, onFallbackList = onFallbackList, modifier = modifier)
        return
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { mapView.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { mapView.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            kakaoMap = null
            runCatching { mapView.finish() }
        }
    }

    LaunchedEffect(kakaoMap, cameraTrigger) {
        val map = kakaoMap ?: return@LaunchedEffect
        val update = CameraUpdateFactory.newCenterPosition(
            LatLng.from(cameraTarget.latitude, cameraTarget.longitude),
            cameraTarget.zoomLevel,
        )
        if (cameraTrigger == 0) {
            map.moveCamera(update)
        } else {
            map.moveCamera(update, CameraAnimation.from(300))
        }
    }

    val c = Ds.colors
    val selectedBg = c.point.toArgb()
    val selectedFg = c.onPoint.toArgb()
    val normalBg = c.surfaceRaised.toArgb()
    val normalBorder = c.line.toArgb()
    val normalFg = c.text.toArgb()
    val density = LocalDensity.current.density

    LaunchedEffect(kakaoMap, spaces, selectedId, userLocation, selectedBg, normalBg) {
        val map = kakaoMap ?: return@LaunchedEffect
        val layer = map.labelManager?.layer ?: return@LaunchedEffect
        layer.removeAll()
        spaces.filter { it.hasValidCoordinates }.forEach { space ->
            val selected = space.id == selectedId
            val bitmap = createPillMarkerBitmap(
                text = priceMarkerText(space),
                backgroundColor = if (selected) selectedBg else normalBg,
                borderColor = if (selected) selectedBg else normalBorder,
                textColor = if (selected) selectedFg else normalFg,
                selected = selected,
                density = density,
            )
            val style = LabelStyle.from(bitmap)
                .setAnchorPoint(0.5f, 1.0f)
                .setApplyDpScale(false)
            layer.addLabel(
                LabelOptions.from("space_${space.id}", LatLng.from(space.latitude, space.longitude))
                    .setStyles(style)
                    .setClickable(true)
                    .setTag(space.id)
                    .setRank(if (selected) 20L else 10L),
            )
        }
        if (userLocation != null) {
            val dotBitmap = createUserDotBitmap(density = density)
            val dotStyle = LabelStyle.from(dotBitmap)
                .setAnchorPoint(0.5f, 0.5f)
                .setApplyDpScale(false)
            layer.addLabel(
                LabelOptions.from("user_location", LatLng.from(userLocation.first, userLocation.second))
                    .setStyles(dotStyle)
                    .setClickable(false)
                    .setRank(30L),
            )
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.semantics { contentDescription = "시흥시 공간 지도. 마커 ${spaces.size}개" },
    )
}

@Composable
private fun MapUnavailableFallback(
    hasKey: Boolean,
    onFallbackList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ds.colors
    Box(
        modifier.background(c.surface).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DsIcon(UiR.drawable.ic_map, tint = c.textSub, size = 36.dp)
            Text(
                "지도를 표시할 수 없어요",
                style = DsType.heading,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            Text(
                if (hasKey) {
                    "카카오맵을 불러오지 못했어요.\n목록 보기에서 공간을 살펴보실 수 있어요."
                } else {
                    "카카오맵 앱 키 설정이 필요해요.\n목록 보기에서 공간을 살펴보실 수 있어요."
                },
                style = DsType.body,
                color = c.textSub,
                textAlign = TextAlign.Center,
            )
            DsButton("목록으로 보기", onFallbackList)
        }
    }
}

@Composable
private fun PreviewMapCanvas(
    spaces: List<Space>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ds.colors
    BoxWithConstraints(
        modifier
            .background(c.surface)
            .semantics { contentDescription = "공간 지도. 마커 ${spaces.size}개" },
    ) {
        Box(Modifier.offset(y = maxHeight * 0.23f).fillMaxWidth().height(10.dp).background(c.bg))
        Box(Modifier.offset(y = maxHeight * 0.62f).fillMaxWidth().height(6.dp).background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.11f).width(6.dp).fillMaxSize().background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.42f).width(10.dp).fillMaxSize().background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.72f).width(6.dp).fillMaxSize().background(c.bg))
        spaces.distinctBy { it.id }.forEach { s ->
            val selected = s.id == selectedId
            Box(
                Modifier
                    .offset(x = maxWidth * s.mapX - 40.dp, y = maxHeight * s.mapY)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (selected) c.point else c.surfaceRaised)
                    .dsClickable(onClick = { onSelect(s.id) })
                    .semantics { this.selected = selected }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
            ) {
                Text(
                    priceMarkerText(s),
                    style = DsType.captionStrong,
                    color = if (selected) c.onPoint else c.text,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun createPillMarkerBitmap(
    text: String,
    backgroundColor: Int,
    borderColor: Int,
    textColor: Int,
    selected: Boolean,
    density: Float,
): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = (if (selected) 12.5f else 11.5f) * density
        typeface = Typeface.DEFAULT_BOLD
    }
    val horizontalPad = 11f * density
    val verticalPad = 6.5f * density
    val pointerW = 10f * density
    val pointerH = 6f * density
    val shadowPad = 3f * density
    val strokeWidth = (if (selected) 1.5f else 1.2f) * density
    val textWidth = textPaint.measureText(text)
    val fm = textPaint.fontMetrics
    val textHeight = fm.descent - fm.ascent
    val capsuleW = textWidth + horizontalPad * 2
    val capsuleH = textHeight + verticalPad * 2
    val width = (capsuleW + shadowPad * 2 + strokeWidth * 2).toInt().coerceAtLeast(1)
    val height = (capsuleH + pointerH + shadowPad * 2 + strokeWidth * 2).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    val rect = RectF(
        shadowPad + strokeWidth,
        shadowPad + strokeWidth,
        shadowPad + strokeWidth + capsuleW,
        shadowPad + strokeWidth + capsuleH,
    )
    val radius = rect.height() / 2f
    val bodyPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
    val tipX = rect.centerX()
    val tipY = rect.bottom + pointerH
    val pointerPath = Path().apply {
        moveTo(tipX - pointerW / 2f, rect.bottom - 1.5f * density)
        lineTo(tipX + pointerW / 2f, rect.bottom - 1.5f * density)
        lineTo(tipX, tipY)
        close()
    }
    val pinPath = Path(bodyPath).apply { op(pointerPath, Path.Op.UNION) }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = backgroundColor
        style = Paint.Style.FILL
        setShadowLayer(2.5f * density, 0f, 1.5f * density, 0x38000000)
    }
    canvas.drawPath(pinPath, bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (selected) 0xFFFFFFFF.toInt() else borderColor
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
    }
    canvas.drawPath(pinPath, borderPaint)

    val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
    canvas.drawText(text, rect.left + horizontalPad, baseline, textPaint)
    return bitmap
}

private fun createUserDotBitmap(density: Float): Bitmap {
    val size = (28f * density).toInt().coerceAtLeast(12)
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x332563EB
        style = Paint.Style.FILL
    }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2563EB.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.48f, haloPaint)
    canvas.drawCircle(cx, cy, size * 0.27f, ringPaint)
    canvas.drawCircle(cx, cy, size * 0.19f, dotPaint)
    return bitmap
}
