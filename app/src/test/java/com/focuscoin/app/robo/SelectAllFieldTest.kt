package com.focuscoin.app.robo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule

import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import com.focuscoin.app.ui.coins.CoinName
import com.focuscoin.app.ui.components.FcSelectAllTextField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC 6.4 step 3: the name field is focused with the whole name selected (add-coin name step and rename dialog). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SelectAllFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private var name by mutableStateOf("Coin 4")

    private fun field(): SemanticsNodeInteraction = rule.onNode(hasSetTextAction())

    private fun selection(): TextRange? = field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.TextSelectionRange)

    private fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            FcSelectAllTextField(value = name, onValueChange = { name = it.take(CoinName.MAX_LENGTH) }, label = "Name")
        }
        rule.mainClock.advanceTimeBy(500)
    }

    @Test
    fun fieldIsFocusedWithWholeNameSelected() {
        show()
        field().assertIsFocused()
        assertEquals(TextRange(0, "Coin 4".length), selection())
    }

    @Test
    fun typingReplacesTheName() {
        show()
        field().performTextInput("Desk")
        rule.mainClock.advanceTimeBy(200)
        assertEquals("Desk", name)
    }

    @Test
    fun lengthLimitStillApplies() {
        show()
        field().performTextInput("x".repeat(40))
        rule.mainClock.advanceTimeBy(200)
        assertEquals(CoinName.MAX_LENGTH, name.length)
    }
}
