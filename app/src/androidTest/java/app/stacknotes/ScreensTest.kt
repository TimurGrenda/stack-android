package app.stacknotes

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import app.stacknotes.data.StackRepository
import app.stacknotes.model.Kind
import app.stacknotes.widget.ProjectWidgetReceiver
import app.stacknotes.widget.TaskWidgetReceiver
import app.stacknotes.widget.Widgets
import java.util.regex.Pattern
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Screenshots of every view on a real Android system, and both widgets on the real home screen.
 * Navigation here goes through the Compose test APIs; real touch input is in [RealInputTest].
 */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val h = DeviceHelpers()
    private val repo = StackRepository.get(h.context)

    @Before fun freshStack() {
        h.dismissSystemDialogs()
        repo.restoreSamples()
        rule.waitForIdle()
    }

    private fun shot(name: String) { rule.waitForIdle(); h.shot(name) }

    @Test fun tourOfEveryView() {
        shot("10-desk")
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        shot("11-spread-out")
        rule.onNodeWithText("Gather up").performClick()
        rule.onNodeWithContentDescription("Open the done pile, 3 tasks").performClick()
        shot("12-done-pile")
        rule.onNodeWithText("Back to tasks").performClick()
        rule.onNodeWithText("Projects").performClick()
        shot("13-project-box")
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("How it works").performClick()
        shot("14-gesture-map")
    }

    @Test fun russianNotes() {
        repo.clearAll()
        listOf("Распечатать этикетку", "Ответить хозяйке про пятницу", "Повесить полку", "Купить дюбели для полки")
            .forEach { repo.add(Kind.TASKS, it, onTop = true) }
        repo.add(Kind.PROJECTS, "Написать маленький Форт", onTop = true)
        rule.waitForIdle()
        shot("30-russian-desk")
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        shot("31-russian-spread-out")
    }

    @Test fun widgetsOnTheHomeScreen() {
        val awm = AppWidgetManager.getInstance(h.context)
        assumeTrue("launcher can't pin widgets", awm.isRequestPinAppWidgetSupported)
        val add = By.text(Pattern.compile("(?i)(add automatically|add to home screen|add)"))
        for (receiver in listOf(TaskWidgetReceiver::class.java, ProjectWidgetReceiver::class.java)) {
            awm.requestPinAppWidget(ComponentName(h.context, receiver), null, null)
            val button = h.device.wait(Until.findObject(add), 8000)
            if (button == null) {
                h.shot("40-pin-dialog-not-found")
                assumeTrue("no Add button in the pin dialog", false)
            }
            button.click()
            Thread.sleep(1500)
        }
        h.device.pressHome()
        Thread.sleep(2500)
        h.shot("41-home-widgets")

        repo.clearAll()
        repo.add(Kind.TASKS, "Купить дюбели для полки", onTop = true)
        repo.add(Kind.PROJECTS, "Написать маленький Форт", onTop = true)
        Widgets.refresh(h.context)
        Thread.sleep(3000)
        h.shot("42-home-widgets-russian")
    }
}
