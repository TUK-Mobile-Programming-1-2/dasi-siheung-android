package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * 검색 바: 뒤로(검색 닫기) + 회색 알약 입력란 + 지우기(×). 열리면 키보드가 바로 올라온다.
 * 키보드의 검색 버튼을 누르면 [onSearch]가 불린다. 동네생활·채팅 목록 검색이 함께 쓴다.
 */
@Composable
fun DsSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = Ds.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.fillMaxWidth().background(c.bg).statusBarsPadding().padding(start = 4.dp, end = DsSpace.gutter, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIconButton(R.drawable.ic_back, contentDescription = "검색 닫기", onClick = onClose)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = DsType.label.copy(color = c.text),
            cursorBrush = SolidColor(c.point),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "검색어 입력" },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surface)
                        .padding(start = 16.dp, end = if (value.isNotEmpty()) 0.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DsIcon(R.drawable.ic_search, tint = c.text, size = 20.dp)
                    Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        if (value.isEmpty()) Text(placeholder, style = DsType.label, color = c.textSub, maxLines = 1)
                        inner()
                    }
                    if (value.isNotEmpty()) {
                        Box(
                            Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .dsClickable(onClick = { onValueChange("") }, onClickLabel = "검색어 지우기"),
                            contentAlignment = Alignment.Center,
                        ) { DsIcon(R.drawable.ic_close, tint = c.textSub, size = 18.dp) }
                    }
                }
            },
        )
    }
}
