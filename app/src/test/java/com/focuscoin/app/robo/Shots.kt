package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage

/** Reusable screenshot capture: writes `qa/shots/<name>.png`, resized to [WIDTH_PX] wide. */
object Shots {
    const val WIDTH_PX = 400
    private const val SOURCE_WIDTH_PX = 1080

    /** Run configuration for a Pixel 6 sized screen: 1080x2400 at 420 dpi. */
    const val PIXEL_6 = "w411dp-h914dp-normal-long-notround-any-port-notnight-420dpi-keyshidden-nonav"

    fun capture(rule: ComposeContentTestRule, name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(
            filePath = "../qa/shots/$name.png",
            roborazziOptions = RoborazziOptions(
                taskType = RoborazziTaskType.Record,
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = WIDTH_PX.toDouble() / SOURCE_WIDTH_PX),
            ),
        )
    }
}
