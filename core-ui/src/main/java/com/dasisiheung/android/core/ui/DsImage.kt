package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * 서버 사진을 불러와 그린다(Coil). 주소가 없거나 불러오지 못하면 회색 바탕에 사진 아이콘과 '이미지 없음'을 보인다.
 * 불러오는 동안은 같은 회색 바탕만 보여 '이미지 없음'이 잠깐 깜빡이지 않게 한다.
 * 칸이 작으면(너비 72dp 미만) 글자는 빼고 아이콘만 둔다. [content]는 사진 위에 얹는 알약·버튼 자리다.
 */
@Composable
fun DsImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    corner: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val c = Ds.colors
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(corner)).background(c.surface)) {
        if (url.isNullOrBlank() || failed) {
            // 칸 너비는 대체 화면에서만 필요하다. 정상 사진 경로에는 하위 구성을 만들지 않는다.
            BoxWithConstraints {
                val roomy = maxWidth >= 72.dp
                Column(
                    Modifier.fillMaxSize().clearAndSetSemantics {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                ) {
                    DsIcon(R.drawable.ic_image, tint = c.textSub, size = if (roomy) 28.dp else 20.dp)
                    if (roomy) Text("이미지 없음", style = DsType.caption, color = c.textSub)
                }
            }
        } else {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { failed = true },
            )
        }
        content()
    }
}
