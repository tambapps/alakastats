package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import kotlin.test.Test

/** What closes the keyboard, open while a text field is focused */
@OptIn(ExperimentalTestApi::class)
class KeyboardTest {

    private fun ComposeUiTest.showSearch(isWrittenOn: Boolean = false) {
        setContent {
            Box(Modifier.fillMaxSize().hideKeyboardOnAppTouch()) {
                Column {
                    OutlinedTextField("", onValueChange = {}, modifier = Modifier.testTag("field"))
                    // in a browser, a button takes the focus when pressed, which it doesn't on a phone
                    Button(onClick = {}, modifier = Modifier.focusProperties { canFocus = false }) { Text("Button") }
                    Box(Modifier.fillMaxWidth().height(50.dp).testTag("empty"))
                    LazyColumn(Modifier.fillMaxWidth().height(200.dp).testTag("results")) {
                        items(50) { Text("Result $it", Modifier.height(40.dp)) }
                    }
                }
                if (isWrittenOn) HideKeyboardButton()
            }
        }
        onNodeWithTag("field").performTouchInput { click() }
        onNodeWithTag("field").assertIsFocused()
    }

    @Test
    fun scrollingWithAFingerClosesIt() = runComposeUiTest {
        showSearch()
        onNodeWithTag("results").performTouchInput { swipeUp() }
        onNodeWithTag("field").assertIsNotFocused()
    }

    @Test
    fun scrollingKeepsItOnAScreenWrittenOn() = runComposeUiTest {
        showSearch(isWrittenOn = true)
        onNodeWithTag("results").performTouchInput { swipeUp() }
        onNodeWithTag("field").assertIsFocused()
        onNodeWithTag("empty").performTouchInput { click() }
        onNodeWithTag("field").assertIsNotFocused()
    }

    @Test
    fun onlyATapOutsideAFieldOrAButtonClosesIt() = runComposeUiTest {
        showSearch()
        onNodeWithText("Button").performTouchInput { click() }
        onNodeWithTag("field").assertIsFocused()
        onNodeWithTag("empty").performTouchInput { click() }
        onNodeWithTag("field").assertIsNotFocused()
    }

    /** As the page does to keep the field in sight when the keyboard opens */
    @Test
    fun aScrollWithoutAFingerKeepsIt() = runComposeUiTest {
        val requester = BringIntoViewRequester()
        var isRequested by mutableStateOf(false)
        setContent {
            Box(Modifier.fillMaxWidth().height(300.dp).hideKeyboardOnAppTouch()) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField("", onValueChange = {}, modifier = Modifier.testTag("field"))
                    Box(Modifier.height(1000.dp))
                    Text("Bottom", Modifier.bringIntoViewRequester(requester))
                }
            }
            if (isRequested) LaunchedEffect(Unit) { requester.bringIntoView() }
        }
        onNodeWithTag("field").performTouchInput { click() }
        isRequested = true
        waitForIdle()
        onNodeWithText("Bottom").assertIsDisplayed()
        onNodeWithTag("field").assertIsFocused()
    }
}
