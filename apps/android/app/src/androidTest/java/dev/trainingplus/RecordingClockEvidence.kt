package dev.trainingplus

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

internal fun captureRecordingClockEvidence(name: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val expectedPackage = instrumentation.targetContext.packageName
    val deadline = SystemClock.uptimeMillis() + 5000
    var activePackage = instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString()
    while (activePackage != expectedPackage && SystemClock.uptimeMillis() < deadline) {
        SystemClock.sleep(50)
        activePackage = instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString()
    }
    val folder = File(requireNotNull(instrumentation.targetContext.getExternalFilesDir(null)), "recording-clock-evidence")
    check(folder.isDirectory || folder.mkdirs()) { "Cannot create screenshot output: $folder" }
    val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
    try {
        val filename = if (activePackage == expectedPackage) "$name.png" else "obstructed-$name.png"
        File(folder, filename).outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Cannot save screenshot: $name" }
        }
    } finally {
        bitmap.recycle()
    }
    check(activePackage == expectedPackage) { "Screenshot obstructed by another window: $activePackage" }
}
