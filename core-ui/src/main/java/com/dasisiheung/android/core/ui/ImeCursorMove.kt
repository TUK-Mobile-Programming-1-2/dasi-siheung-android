package com.dasisiheung.android.core.ui

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import java.text.BreakIterator

internal enum class HorizontalCursorDirection { Left, Right }

internal const val MAX_IME_CURSOR_LOOKAROUND = 100_000
internal const val AFTER_CURSOR_LOOKAROUND = 64

private const val KEY_ACTION_DOWN = 0
private const val KEY_ACTION_UP = 1
private const val KEY_CODE_DPAD_LEFT = 21
private const val KEY_CODE_DPAD_RIGHT = 22
private const val LEFT_KEY_BIT = 1
private const val RIGHT_KEY_BIT = 2

/**
 * Computes the next cursor offset in the [InputConnection] coordinate space for a horizontal
 * cursor-movement key press (`Left` / `Right`), collapsing any active selection to its corresponding
 * edge or stepping by one Unicode grapheme cluster via [BreakIterator].
 */
internal fun nextHorizontalCursorOffset(
    before: String,
    selected: String?,
    after: String,
    direction: HorizontalCursorDirection,
): Int {
    val start = before.length
    val selectedLen = selected?.length ?: 0
    if (selectedLen > 0) {
        return when (direction) {
            HorizontalCursorDirection.Left -> start
            HorizontalCursorDirection.Right -> start + selectedLen
        }
    }
    return when (direction) {
        HorizontalCursorDirection.Left -> {
            if (start == 0) {
                0
            } else {
                val it = BreakIterator.getCharacterInstance().apply { setText(before) }
                val prev = it.preceding(start)
                if (prev == BreakIterator.DONE) (start - 1).coerceAtLeast(0) else prev.coerceIn(0, start)
            }
        }
        HorizontalCursorDirection.Right -> {
            if (after.isEmpty()) {
                start
            } else {
                val it = BreakIterator.getCharacterInstance().apply { setText(after) }
                val step = it.following(0)
                val resolvedStep = if (step == BreakIterator.DONE) 1 else step.coerceIn(1, after.length)
                start + resolvedStep
            }
        }
    }
}

internal interface HorizontalCursorEditable {
    fun textBeforeCursor(maxChars: Int): CharSequence?
    fun selectedText(): CharSequence?
    fun textAfterCursor(maxChars: Int): CharSequence?
    fun moveCursorAtomically(offset: Int): Boolean
}

/**
 * Handles soft-keyboard horizontal cursor-move key events (such as Samsung Keyboard's spacebar
 * cursor control, which sends `ACTION_DOWN`/`ACTION_UP` pairs of `KEYCODE_DPAD_LEFT`/`RIGHT` via
 * `InputConnection.sendKeyEvent`) directly through atomic selection commands rather than async key
 * dispatch through the View tree.
 */
internal class HorizontalCursorKeyHandler(
    private val editable: HorizontalCursorEditable,
) {
    private var consumedDownMask: Int = 0

    fun reset() {
        consumedDownMask = 0
    }

    fun handleKeyEvent(action: Int, keyCode: Int, hasModifier: Boolean): Boolean {
        val direction = when (keyCode) {
            KEY_CODE_DPAD_LEFT -> HorizontalCursorDirection.Left
            KEY_CODE_DPAD_RIGHT -> HorizontalCursorDirection.Right
            else -> return false
        }
        val keyBit = if (direction == HorizontalCursorDirection.Left) LEFT_KEY_BIT else RIGHT_KEY_BIT
        if (action == KEY_ACTION_UP) {
            if ((consumedDownMask and keyBit) == 0) return false
            consumedDownMask = consumedDownMask and keyBit.inv()
            return true
        }
        if (action != KEY_ACTION_DOWN || hasModifier) return false

        val before = editable.textBeforeCursor(MAX_IME_CURSOR_LOOKAROUND)?.toString() ?: return false
        if (before.length >= MAX_IME_CURSOR_LOOKAROUND) return false

        val selected = editable.selectedText()?.toString()
        val hasSelection = !selected.isNullOrEmpty()
        val after = if (direction == HorizontalCursorDirection.Right && !hasSelection) {
            editable.textAfterCursor(AFTER_CURSOR_LOOKAROUND)?.toString() ?: return false
        } else {
            ""
        }

        val target = nextHorizontalCursorOffset(before, selected, after, direction)
        if (target != before.length || hasSelection) {
            if (!editable.moveCursorAtomically(target)) return false
        }
        consumedDownMask = consumedDownMask or keyBit
        return true
    }
}

internal class ImeHorizontalCursorInputConnection(
    target: InputConnection,
) : InputConnectionWrapper(target, false) {
    private val editable = object : HorizontalCursorEditable {
        // Avoid getExtractedText(): Compose's RecordingInputConnection mutates extractedTextMonitorMode on that call.
        override fun textBeforeCursor(maxChars: Int): CharSequence? = super@ImeHorizontalCursorInputConnection.getTextBeforeCursor(maxChars, 0)
        override fun selectedText(): CharSequence? = super@ImeHorizontalCursorInputConnection.getSelectedText(0)
        override fun textAfterCursor(maxChars: Int): CharSequence? = super@ImeHorizontalCursorInputConnection.getTextAfterCursor(maxChars, 0)
        override fun moveCursorAtomically(offset: Int): Boolean {
            if (!super@ImeHorizontalCursorInputConnection.beginBatchEdit()) return false
            try {
                super@ImeHorizontalCursorInputConnection.finishComposingText()
                super@ImeHorizontalCursorInputConnection.setSelection(offset, offset)
            } finally {
                super@ImeHorizontalCursorInputConnection.endBatchEdit()
            }
            return true
        }
    }
    private val handler = HorizontalCursorKeyHandler(editable)

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        val hasModifier = event.isShiftPressed || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
        return if (handler.handleKeyEvent(event.action, event.keyCode, hasModifier)) true else super.sendKeyEvent(event)
    }

    override fun closeConnection() {
        handler.reset()
        super.closeConnection()
    }
}

/** Singleton interceptor so recompositions in [DasiTheme] never recreate or restart the active IME session. */
internal val ImeCursorMoveInterceptor = PlatformTextInputInterceptor { request, nextHandler ->
    nextHandler.startInputMethod { outAttributes ->
        val delegate = request.createInputConnection(outAttributes)
        if (delegate is ImeHorizontalCursorInputConnection) delegate else ImeHorizontalCursorInputConnection(delegate)
    }
}
