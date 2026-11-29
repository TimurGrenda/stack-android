package app.stacknotes

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import java.util.regex.Pattern
import kotlin.math.abs

/** Screenshots, shell input and system-dialog handling shared by the device tests. */
class DeviceHelpers {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    val context = instrumentation.targetContext

    /** Full-screen screenshot, saved for the CI artifact. takeScreenshot can come back empty while busy. */
    fun shot(name: String): Bitmap {
        device.waitForIdle()
        Thread.sleep(500)
        var bmp: Bitmap? = null
        for (attempt in 1..4) {
            bmp = instrumentation.uiAutomation.takeScreenshot()
            if (bmp != null) break
            Thread.sleep(700)
        }
        checkNotNull(bmp) { "no screenshot for $name" }
        TestStorage().openOutputFile("$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    fun shell(cmd: String) {
        instrumentation.uiAutomation.executeShellCommand(cmd).close()
        Thread.sleep(600)
    }

    /** A slow emulator can show "… isn't responding"; it covers the app and eats real touches. */
    fun dismissSystemDialogs() {
        repeat(5) {
            if (device.findObject(By.textContains("isn't responding")) == null) return
            device.findObject(By.text(Pattern.compile("(?i)wait")))?.click() ?: return
            Thread.sleep(1000)
        }
    }

    fun near(c: Int, rgb: Int) =
        abs(Color.red(c) - Color.red(rgb)) < 16 && abs(Color.green(c) - Color.green(rgb)) < 16 && abs(Color.blue(c) - Color.blue(rgb)) < 16
}

fun Rect.center() = Point(centerX(), centerY())
