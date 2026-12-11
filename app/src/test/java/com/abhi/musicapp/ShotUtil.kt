package com.abhi.musicapp

import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage

/**
 * Capture the composed content. Modal sheets (Material ModalBottomSheet) open in a window of their own, so when there
 * is more than one root the whole screen is captured, sheet window included.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeTestRule.captureShot(path: String) {
    if (onAllNodes(isRoot()).fetchSemanticsNodes().size > 1) captureScreenRoboImage(path)
    else onRoot().captureRoboImage(path)
}
