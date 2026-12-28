package com.focuscoin.app.robo

import android.view.accessibility.AccessibilityNodeInfo
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAccessibilityNodeInfo

/**
 * Robolectric's node shadow plus `findAccessibilityNodeInfosByViewId`, which the framework answers
 * through an accessibility connection that tests do not have. It returns the nodes under (and
 * including) the queried node whose view id matches, as the system would, and counts lookups so tests
 * can check when the address bar is (not) read.
 */
@Implements(AccessibilityNodeInfo::class)
class ShadowViewIdNodeInfo : ShadowAccessibilityNodeInfo() {
    @RealObject
    private lateinit var realNode: AccessibilityNodeInfo

    @Implementation
    protected fun findAccessibilityNodeInfosByViewId(viewId: String): List<AccessibilityNodeInfo> {
        lookups++
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun visit(node: AccessibilityNodeInfo) {
            if (node.viewIdResourceName == viewId) found += node
            for (i in 0 until node.childCount) node.getChild(i)?.let(::visit)
        }
        visit(realNode)
        return found
    }

    companion object {
        /** Number of view-id lookups since the last [resetLookups]. */
        @JvmStatic
        var lookups = 0
            private set

        fun resetLookups() {
            lookups = 0
        }
    }
}
