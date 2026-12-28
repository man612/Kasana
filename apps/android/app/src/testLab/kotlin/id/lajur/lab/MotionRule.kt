package id.lajur.lab

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider

@OptIn(ExperimentalTestApi::class)
internal fun motionComposeRule() = createAndroidComposeRule<MainActivity>(
    effectContext = ApplicationProvider.getApplicationContext<RenderBookApplication>().motionClock
)
