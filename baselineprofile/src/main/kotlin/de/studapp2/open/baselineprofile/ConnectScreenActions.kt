// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

private const val LIST_TIMEOUT_MS = 15_000L

private const val EDIT_TEXT = "android.widget.EditText"

/** Types into the address field of the connect screen, then scrolls it when it is long enough. */
internal fun MacrobenchmarkScope.useConnectScreen() {
    device.wait(Until.hasObject(By.clazz(EDIT_TEXT)), LIST_TIMEOUT_MS)
    device.findObject(By.clazz(EDIT_TEXT))?.let { search ->
        search.text = "studip.example.org"
        device.waitForIdle()
        search.text = ""
        device.waitForIdle()
    }
    val list = device.findObject(By.scrollable(true)) ?: return
    // Keep the gesture clear of the system navigation edges.
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}
