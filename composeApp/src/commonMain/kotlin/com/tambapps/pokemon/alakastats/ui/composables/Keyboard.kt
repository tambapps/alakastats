package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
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
 * close them, a multiline field's return key making a new line. Android has its back button for that
 *
 * @param floating whether it's drawn over the content, which then needs a filled button to stay readable
 */
@Composable
fun HideKeyboardButton(modifier: Modifier = Modifier, floating: Boolean = false) {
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
