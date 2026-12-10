package io.github.pablocousep.reelog

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeLaunchSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ReelogActivity>()

    @Test
    fun opensNativeSignInWithoutLegacyImportOnboarding() {
        composeRule.onNodeWithText("Bienvenido de nuevo").assertIsDisplayed()
        composeRule.onNodeWithText("Correo electrónico").assertIsDisplayed()
        composeRule.onNodeWithText("Continuar con Google").assertIsDisplayed()
        composeRule.onNodeWithText("¿Vienes de alguna app?").assertDoesNotExist()
    }
}
