package com.ptut.expense.design

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class MonogramAvatarTest {

    @Test
    fun yoursIsNavyAndAFriendsIsTheToneOfTheirName() = runComposeUiTest {
        setContent {
            PtutTheme {
                Column {
                    MonogramAvatar("Aye", "Y", 40.dp, Modifier.testTag(MINE), isMe = true)
                    MonogramAvatar("Aye", "A", 40.dp, Modifier.testTag(THEIRS))
                }
            }
        }

        assertNear(Sky.primary, ground(MINE), "yours")
        assertNear(monogramTones[monogramToneFor("Aye")].ground, ground(THEIRS), "a friend's")
    }

    /** The name stands beside it, so a screen reader would say "A, Aye". */
    @Test
    fun theLetterIsNotReadAloud() = runComposeUiTest {
        setContent { PtutTheme { MonogramAvatar("Aye", "A", 40.dp) } }

        onAllNodesWithText("A").assertCountEquals(0)
    }

    /** Inside the circle, above the letter. */
    private fun ComposeUiTest.ground(tag: String): Color {
        val pixels = onNodeWithTag(tag).captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 8]
    }
}

private const val MINE = "mine"
private const val THEIRS = "theirs"
