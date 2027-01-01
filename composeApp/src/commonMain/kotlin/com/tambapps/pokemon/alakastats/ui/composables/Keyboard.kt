package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.keyboard_hide
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.input.ImeAction
import com.tambapps.pokemon.alakastats.DeviceType
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.platform

/**
 * For a screen with text fields: pads the content with the scaffold padding and keeps it above the
 * virtual keyboard (which would otherwise hide the bottom of the screen, its buttons included), and a
 * tap outside a text field closes the keyboard (a tap on a button stays the button's)
 */
@Composable
fun Modifier.keyboardAwarePadding(scaffoldPadding: PaddingValues): Modifier = this
    .padding(scaffoldPadding)
    // so that imePadding doesn't add the bottom inset the scaffold padding already has
    .consumeWindowInsets(scaffoldPadding)
    .imePadding()
    .hideKeyboardOnTap()

/** A tap outside a text field closes the keyboard (a tap on a button stays the button's) */
@Composable
fun Modifier.hideKeyboardOnTap(): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }
}

/**
 * What keeps the keyboard open when the app is scrolled: the [HideKeyboardButton]s shown, whose screens are written on,
 * their text read again while writing
 */
internal class KeyboardKeepers {
    private var count = 0
    val isEmpty get() = count == 0

    fun add() { count++ }
    fun remove() { count-- }
}

internal val LocalKeyboardKeepers = staticCompositionLocalOf { KeyboardKeepers() }

/** [hideKeyboardOnTouch] for the whole app, except the scroll on the screens with a [HideKeyboardButton] */
@Composable
fun Modifier.hideKeyboardOnAppTouch(): Modifier {
    val keepers = LocalKeyboardKeepers.current
    return hideKeyboardOnTouch { keepers.isEmpty }
}

/**
 * Scrolling the content with a finger, or tapping outside a text field, closes the keyboard, iOS having no button for
 * that. The app's root has it for all the screens, but not for the dialogs, which are apart
 *
 * @param closesOnScroll whether a scroll closes it, not only a tap
 */
@Composable
fun Modifier.hideKeyboardOnTouch(closesOnScroll: () -> Boolean = { true }): Modifier {
    val focusManager = LocalFocusManager.current
    val currentClosesOnScroll by rememberUpdatedState(closesOnScroll)
    val drag = remember { FingerDrag() }
    val scrollConnection = remember(focusManager, drag) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // the source isn't enough: the scroll showing the field focused, as the keyboard opens, is a
                // UserInput one too, and closing the keyboard then would prevent from typing
                if (available.y != 0f && source == NestedScrollSource.UserInput && drag.isVertical && currentClosesOnScroll()) {
                    focusManager.clearFocus()
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(scrollConnection)
        .pointerInput(drag) {
            awaitEachGesture {
                // seen before the content, which consumes it to scroll
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type != PointerType.Touch) return@awaitEachGesture
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val finger = event.changes.firstOrNull { it.id == down.id }
                        if (finger != null && abs(finger.position.y - down.position.y) > viewConfiguration.touchSlop) {
                            drag.isVertical = true
                        }
                    } while (event.changes.any { it.pressed })
                } finally {
                    drag.isVertical = false
                }
            }
        }
        .pointerInput(focusManager) {
            awaitEachGesture {
                // what the content didn't take: neither a button, nor a text field
                val down = awaitFirstDown()
                if (down.type == PointerType.Touch && waitForUpOrCancellation() != null) focusManager.clearFocus()
            }
        }
}

/** Whether a finger is being dragged vertically */
private class FingerDrag {
    var isVertical = false
}

/** For a search field, whose search is done while typing: the return key, a magnifier, closes the keyboard */
val searchKeyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)

@Composable
fun searchKeyboardActions(): KeyboardActions {
    val focusManager = LocalFocusManager.current
    return remember(focusManager) { KeyboardActions(onSearch = { focusManager.clearFocus() }) }
}

/** For a single line field: the return key closes the keyboard */
val doneKeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)

/**
 * For the single line field of a dialog: the return key does the dialog's action when it can, else it closes
 * the keyboard
 */
fun doneKeyboardActions(canConfirm: Boolean, onConfirm: () -> Unit) = KeyboardActions(onDone = {
    if (canConfirm) onConfirm() else defaultKeyboardAction(ImeAction.Done)
})

/**
 * Closes the keyboard, shown on iOS only while the keyboard is open: some iOS keyboards have no key to
 * close them, a multiline field's return key making a new line. Android has its back button for that.
 *
 * For the screens written on: while it's there, on any platform, scrolling doesn't close the keyboard, for the text to
 * be read again while writing
 *
 * @param floating whether it's drawn over the content, which then needs a filled button to stay readable
 */
@Composable
fun HideKeyboardButton(modifier: Modifier = Modifier, floating: Boolean = false) {
    val keepers = LocalKeyboardKeepers.current
    DisposableEffect(keepers) {
        keepers.add()
        onDispose { keepers.remove() }
    }
    // not for the iPad app on a Mac, typed on with the Mac's keyboard
    if (platform.type != PlatformType.Ios || platform.deviceType == DeviceType.Desktop ||
        WindowInsets.ime.getBottom(LocalDensity.current) == 0) return
    val focusManager = LocalFocusManager.current
    // a keyboard with a down arrow, as the iOS keyboards draw it
    val icon = @Composable {
        Icon(
            painterResource(Res.drawable.keyboard_hide),
            contentDescription = "Hide Keyboard",
            modifier = Modifier.size(32.dp)
        )
    }
    // always a round filled button, like the iOS keyboards' one, whether drawn over the content or not. Bigger
    // than the default one, to be easy to hit with the thumb
    FilledTonalIconButton(
        onClick = { focusManager.clearFocus() },
        modifier = modifier.size(56.dp),
        content = icon
    )
}

/**
 * For a box drawn over the content, whose bottom isn't the window's (e.g. a tab bar is below it): pads its
 * bottom so that what is aligned to it sits just above the keyboard, imePadding leaving the gap of what is
 * below the box
 */
@Composable
fun Modifier.bottomAboveKeyboard(gap: Dp = 8.dp): Modifier {
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val windowHeight = LocalWindowInfo.current.containerSize.height
    var heightBelow by remember { mutableIntStateOf(0) }
    // measured before the padding, which doesn't change the box's own bounds
    return onGloballyPositioned { heightBelow = windowHeight - it.boundsInWindow().bottom.roundToInt() }
        .padding(bottom = with(density) { (imeBottom - heightBelow).coerceAtLeast(0).toDp() } + gap)
}
