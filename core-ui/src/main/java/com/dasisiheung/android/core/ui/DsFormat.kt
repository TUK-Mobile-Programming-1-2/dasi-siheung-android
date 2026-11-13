package com.dasisiheung.android.core.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.NumberFormat
import java.util.Locale

/*
 * 여러 기능 모듈이 같이 쓰는 입력 표기. 처음에는 03 탐색·신청(ExploreFormat.kt)에 있었는데,
 * 04 커뮤니티 글쓰기 가격 입력도 같은 모양이라 core-ui로 옮겼다.
 */

private val won = NumberFormat.getIntegerInstance(Locale.KOREA)

/**
 * 금액 입력의 천 단위 콤마(03 희망 대관료·04 거래 가격 공통, Figma 구현 메모: KeyboardType.Number + VisualTransformation).
 * 값에는 숫자만 담고, 보이는 글자에만 콤마와 '원'을 붙인다.
 */
object WonVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val out = won.format(digits.toLongOrNull() ?: 0) + "원"
        // 원래 i번째 숫자 뒤의 위치 → 콤마가 끼어든 뒤의 위치.
        val map = IntArray(digits.length + 1)
        var d = 0
        for ((idx, ch) in out.withIndex()) {
            if (ch.isDigit()) { d++; map[d] = idx + 1 }
        }
        return TransformedText(
            AnnotatedString(out),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = map[offset.coerceIn(0, digits.length)]
                override fun transformedToOriginal(offset: Int): Int {
                    var count = 0
                    for (i in 0 until offset.coerceAtMost(out.length)) if (out[i].isDigit()) count++
                    return count.coerceAtMost(digits.length)
                }
            },
        )
    }
}
