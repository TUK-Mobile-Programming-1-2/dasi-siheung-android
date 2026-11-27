package com.dasisiheung.android.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeCursorMoveTest {

    private class FakeHorizontalCursorEditable(
        var text: String,
        var selStart: Int = text.length,
        var selEnd: Int = text.length,
        var composing: Boolean = false,
        var returnNullBefore: Boolean = false,
        var returnNullAfter: Boolean = false,
        var active: Boolean = true,
    ) : HorizontalCursorEditable {
        var setSelectionCalls: Int = 0
        var finishComposingCalls: Int = 0

        override fun textBeforeCursor(maxChars: Int): CharSequence? {
            if (returnNullBefore) return null
            val min = minOf(selStart, selEnd)
            val from = (min - maxChars).coerceAtLeast(0)
            return text.substring(from, min)
        }

        override fun selectedText(): CharSequence? {
            val min = minOf(selStart, selEnd)
            val max = maxOf(selStart, selEnd)
            return if (min == max) null else text.substring(min, max)
        }

        override fun textAfterCursor(maxChars: Int): CharSequence? {
            if (returnNullAfter) return null
            val max = maxOf(selStart, selEnd)
            val to = (max + maxChars).coerceAtMost(text.length)
            return text.substring(max, to)
        }

        override fun moveCursorAtomically(offset: Int): Boolean {
            if (!active) return false
            finishComposingCalls++
            composing = false
            setSelectionCalls++
            selStart = offset
            selEnd = offset
            return true
        }
    }

    @Test fun nextOffsetMovesAcrossAsciiHangulAndSurrogateEmoji() {
        assertEquals(3, nextHorizontalCursorOffset("user", null, "@a.com", HorizontalCursorDirection.Left))
        assertEquals(5, nextHorizontalCursorOffset("user", null, "@a.com", HorizontalCursorDirection.Right))

        assertEquals(1, nextHorizontalCursorOffset("안녕", null, "하세요", HorizontalCursorDirection.Left))
        assertEquals(3, nextHorizontalCursorOffset("안녕", null, "하세요", HorizontalCursorDirection.Right))

        // Surrogate-pair emoji occupies 2 UTF-16 code units cleanly without splitting.
        val emoji = "\uD83D\uDE00"
        assertEquals(1, nextHorizontalCursorOffset("a$emoji", null, "b", HorizontalCursorDirection.Left))
        assertEquals(3, nextHorizontalCursorOffset("a", null, "${emoji}b", HorizontalCursorDirection.Right))
    }

    @Test fun nextOffsetCollapsesSelectionAndClampsBoundaries() {
        assertEquals(2, nextHorizontalCursorOffset("ab", "cde", "f", HorizontalCursorDirection.Left))
        assertEquals(5, nextHorizontalCursorOffset("ab", "cde", "f", HorizontalCursorDirection.Right))

        assertEquals(0, nextHorizontalCursorOffset("", null, "", HorizontalCursorDirection.Left))
        assertEquals(0, nextHorizontalCursorOffset("", null, "", HorizontalCursorDirection.Right))
        assertEquals(0, nextHorizontalCursorOffset("", null, "abc", HorizontalCursorDirection.Left))
        assertEquals(3, nextHorizontalCursorOffset("abc", null, "", HorizontalCursorDirection.Right))
    }

    @Test fun handlerHandlesRepeatedSamsungSpacebarLeftAndRightPairs() {
        val editable = FakeHorizontalCursorEditable("ab@c.kr", selStart = 4, selEnd = 4, composing = true)
        val handler = HorizontalCursorKeyHandler(editable)

        // Two left ticks (HoneyBoard sends ACTION_DOWN + ACTION_UP back-to-back per tick).
        assertTrue(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
        assertTrue(handler.handleKeyEvent(action = 1, keyCode = 21, hasModifier = false))
        assertFalse(editable.composing)
        assertEquals(1, editable.finishComposingCalls)
        assertEquals(3, editable.selStart)

        assertTrue(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
        assertTrue(handler.handleKeyEvent(action = 1, keyCode = 21, hasModifier = false))
        assertEquals(2, editable.selStart)

        // One right tick.
        assertTrue(handler.handleKeyEvent(action = 0, keyCode = 22, hasModifier = false))
        assertTrue(handler.handleKeyEvent(action = 1, keyCode = 22, hasModifier = false))
        assertEquals(3, editable.selStart)
        assertEquals(3, editable.setSelectionCalls)
    }

    @Test fun handlerConsumesBoundaryTicksWithoutRedundantSetSelection() {
        val atStart = FakeHorizontalCursorEditable("abc", selStart = 0, selEnd = 0)
        val startHandler = HorizontalCursorKeyHandler(atStart)
        assertTrue(startHandler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
        assertTrue(startHandler.handleKeyEvent(action = 1, keyCode = 21, hasModifier = false))
        assertEquals(0, atStart.setSelectionCalls)

        val atEnd = FakeHorizontalCursorEditable("abc", selStart = 3, selEnd = 3)
        val endHandler = HorizontalCursorKeyHandler(atEnd)
        assertTrue(endHandler.handleKeyEvent(action = 0, keyCode = 22, hasModifier = false))
        assertTrue(endHandler.handleKeyEvent(action = 1, keyCode = 22, hasModifier = false))
        assertEquals(0, atEnd.setSelectionCalls)
    }

    @Test fun handlerFallsBackForModifiersOtherKeysStrayUpAndInactiveConnection() {
        val editable = FakeHorizontalCursorEditable("abcdef", selStart = 3, selEnd = 3)
        val handler = HorizontalCursorKeyHandler(editable)

        // Non-horizontal keys & modified keys pass through.
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 19, hasModifier = false)) // DPAD_UP
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 67, hasModifier = false)) // DEL
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 66, hasModifier = false)) // ENTER
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = true)) // Shift+Left
        assertFalse(handler.handleKeyEvent(action = 1, keyCode = 21, hasModifier = false)) // Stray UP

        // Reset clears tracked DOWN keys.
        assertTrue(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
        handler.reset()
        assertFalse(handler.handleKeyEvent(action = 1, keyCode = 21, hasModifier = false))

        // Null before/after, oversized text, and inactive connection all fall back cleanly.
        editable.returnNullBefore = true
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
        editable.returnNullBefore = false

        editable.returnNullAfter = true
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 22, hasModifier = false))
        editable.returnNullAfter = false

        val huge = FakeHorizontalCursorEditable("a".repeat(MAX_IME_CURSOR_LOOKAROUND))
        assertFalse(HorizontalCursorKeyHandler(huge).handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))

        editable.active = false
        assertFalse(handler.handleKeyEvent(action = 0, keyCode = 21, hasModifier = false))
    }
}
