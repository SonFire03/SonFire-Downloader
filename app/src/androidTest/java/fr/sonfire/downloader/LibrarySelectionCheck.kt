package fr.sonfire.downloader

import android.app.Instrumentation
import android.app.KeyguardManager
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.ui.LibraryScreen

/** Read-only UI check: fixtures are passed to Compose, never inserted into the real store. */
internal object LibrarySelectionCheck {
    fun run(test: Instrumentation) {
        val context = test.targetContext
        check(!context.getSystemService(KeyguardManager::class.java).isDeviceLocked) { "PHONE_LOCKED" }
        val activity = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        try {
            val serviceInfo = test.uiAutomation.serviceInfo
            serviceInfo.flags = serviceInfo.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            test.uiAutomation.serviceInfo = serviceInfo
            val tasks = (1..2).map { index ->
                DownloadTask("selection-fixture-$index", "https://example.org/fixture-$index", "Test sélection $index",
                    "image/png", TaskState.COMPLETED, contentUri = "content://sonfire.invalid.fixture/$index")
            }
            test.runOnMainSync {
                activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val vm = ViewModelProvider(activity)[MainViewModel::class.java]
                activity.setContent {
                    MaterialTheme { Surface(Modifier.fillMaxSize()) { LibraryScreen(tasks, vm) } }
                }
            }
            fun nodes(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> {
                if (node == null) return emptyList()
                return listOf(node) + (0 until node.childCount).flatMap { nodes(node.getChild(it)) }
            }
            var phase = "start"
            fun all() = nodes(test.uiAutomation.rootInActiveWindow)
            fun checkboxes() = all().filter { it.className?.toString() == "android.widget.CheckBox" }
            fun await(label: String): AccessibilityNodeInfo {
                repeat(100) {
                    test.waitForIdleSync()
                    val visible = all()
                    visible.firstOrNull { it.text?.toString() == label }?.let { return it }
                    // MainActivity may request notifications after installation. Keep them denied;
                    // this check neither needs nor grants a new permission.
                    if (test.uiAutomation.rootInActiveWindow?.packageName?.toString() == "com.google.android.permissioncontroller") {
                        visible.firstOrNull { it.viewIdResourceName?.endsWith(":id/permission_deny_button") == true }
                            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    Thread.sleep(100)
                }
                error("Missing UI: $label (phase=$phase; package=${test.uiAutomation.rootInActiveWindow?.packageName}; focus=${activity.hasWindowFocus()})")
            }
            fun text(id: Int) = context.getString(id)
            fun click(node: AccessibilityNodeInfo) {
                var target: AccessibilityNodeInfo? = node
                while (target != null && !target.isClickable) target = target.parent
                check(target != null && target.isEnabled) { "Disabled/missing click target: ${node.text}" }
                if (!target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    val bounds = Rect().also { target.getBoundsInScreen(it) }
                    check(!bounds.isEmpty) { "Empty target bounds: ${node.text}" }
                    val time = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        try { check(test.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
                    }
                }
                test.waitForIdleSync()
            }
            phase = "enter selection"
            click(await(text(R.string.library_select)))
            await(context.getString(R.string.ui_selected_count, 0))
            click(await(text(R.string.library_select_visible)))
            await(context.getString(R.string.ui_selected_count, 2))
            click(await(text(R.string.library_delete_selected)))
            await(context.getString(R.string.library_delete_title, 2))
            phase = "confirmation checkbox"
            val checkbox = checkboxes().first()
            check(!checkbox.isChecked && checkbox.isEnabled) { "Default deletion checkbox: checked=${checkbox.isChecked}, enabled=${checkbox.isEnabled}" }
            click(checkbox)
            await(text(R.string.library_delete_irreversible))
            click(await(text(R.string.cancel)))
            await(context.getString(R.string.ui_selected_count, 2))
            // Scroll the grid until the fixture checkboxes are visible, then toggle one.
            repeat(8) {
                if (checkboxes().isEmpty()) {
                    all().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    test.waitForIdleSync()
                }
            }
            phase = "deselect one fixture"
            click(checkboxes().first { it.isChecked })
            await(context.getString(R.string.ui_selected_count, 1))
            click(await(text(R.string.cancel)))
            repeat(30) {
                if (all().any { it.text?.toString() == context.getString(R.string.ui_selected_count, 1) }) {
                    test.waitForIdleSync(); Thread.sleep(100)
                }
            }
            check(all().none { it.text?.toString() == context.getString(R.string.ui_selected_count, 1) }) { "Selection did not close" }
            // Long press the fixture card: selection must start without opening the file.
            phase = "long press fixture"
            val card = all().firstOrNull { it.isLongClickable && nodes(it).any { child -> child.text?.toString()?.startsWith("Test sélection ") == true } }
            check(card?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) == true) { "Long press refused" }
            await(context.getString(R.string.ui_selected_count, 1))
            click(await(text(R.string.cancel)))
        } finally {
            test.runOnMainSync { activity.finish() }
        }
    }
}
