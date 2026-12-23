package dev.gaferneira.notificapp.e2e

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/**
 * Bounded-wait helpers over UI Automator. Nothing here sleeps for a fixed time: every wait polls an
 * observable condition and fails with a descriptive [AssertionError] when [DEFAULT_TIMEOUT_MS] elapses.
 */
internal class E2eUi(val device: UiDevice, val targetContext: Context) {

    fun str(@StringRes id: Int, vararg args: Any): String = targetContext.getString(id, *args)

    /** Exact-text selector from a string resource. */
    fun text(@StringRes id: Int, vararg args: Any): BySelector = By.text(str(id, *args))

    /** Pattern for a format string with one `%d` placeholder, e.g. "Save (%1$d selected)". */
    fun numberPattern(@StringRes id: Int): Pattern {
        val sentinel = 987_654_321
        val (prefix, suffix) = str(id, sentinel).split(sentinel.toString(), limit = 2)
        return Pattern.compile("${Pattern.quote(prefix)}\\d+${Pattern.quote(suffix)}")
    }

    fun find(selector: BySelector, timeoutMs: Long = DEFAULT_TIMEOUT_MS): UiObject2? = device.wait(Until.findObject(selector), timeoutMs) ?: run {
        dropCachedNodes()
        device.findObject(selector)
    }

    /**
     * The accessibility client can keep serving nodes of a screen that already changed: visible controls are then
     * never found, or are found stale on every retry. Clearing its cache makes the next lookup read the real screen.
     */
    private fun dropCachedNodes() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
    }

    fun require(selector: BySelector, description: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): UiObject2 = find(selector, timeoutMs)
        ?: throw AssertionError("Timed out after ${timeoutMs}ms waiting for $description")

    /** Re-runs [block] when a node it holds was recycled by a recomposition mid-way (stale), up to a few times. */
    fun <T> retryOnStale(block: () -> T): T {
        repeat(MAX_CLICK_ATTEMPTS * 2) {
            try {
                return block()
            } catch (_: StaleObjectException) {
                dropCachedNodes()
                device.waitForIdle()
            }
        }
        return block()
    }

    /** Types [value] into the field found by [target], looking it up again if the screen redrew in between. */
    fun type(value: String, target: () -> UiObject2) = retryOnStale { target().text = value }

    fun has(selector: BySelector): Boolean = device.hasObject(selector)

    /** Like [has], reading the real screen: a click may have worked while the cache still serves the previous one. */
    private fun hasUncached(selector: BySelector): Boolean {
        dropCachedNodes()
        return device.hasObject(selector)
    }

    /** Finds and clicks; a node recycled by a recomposition between find and click (stale) is simply re-found. */
    fun click(selector: BySelector, description: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS) {
        repeat(MAX_CLICK_ATTEMPTS - 1) {
            try {
                require(selector, description, timeoutMs).click()
                return
            } catch (_: StaleObjectException) {
                dropCachedNodes()
                device.waitForIdle()
            }
        }
        require(selector, description, timeoutMs).click()
    }

    /**
     * Clicks the object found by [target] until [expected] shows up, re-finding it before each of up to
     * [MAX_CLICK_ATTEMPTS] clicks (a click can be swallowed by a scroll that is still settling or by focus changes).
     */
    fun clickUntil(target: () -> UiObject2, expected: BySelector, description: String) {
        repeat(MAX_CLICK_ATTEMPTS) { attempt ->
            try {
                retryOnStale { target().click() } // re-looks the node up if the screen redrew between find and click
            } catch (e: AssertionError) {
                // A slow earlier click can still land, which takes the target off the screen.
                if (attempt > 0 && device.hasObject(expected)) return
                throw e
            }
            if (device.wait(Until.hasObject(expected), CLICK_RESULT_TIMEOUT_MS) || hasUncached(expected)) return
        }
        throw AssertionError("Clicking did not produce $description after $MAX_CLICK_ATTEMPTS attempts")
    }

    /**
     * Presses Back until [current] gives way to [expected]. A keyboard that is still closing from the screen before
     * takes the first Back. It only presses again while [current] shows, so it never goes back too far.
     */
    fun backUntil(current: BySelector, expected: BySelector, description: String) {
        repeat(MAX_CLICK_ATTEMPTS) { attempt ->
            if (attempt == 0 || hasUncached(current)) device.pressBack()
            if (device.wait(Until.hasObject(expected), CLICK_RESULT_TIMEOUT_MS) || hasUncached(expected)) return
        }
        throw AssertionError("Back did not produce $description after $MAX_CLICK_ATTEMPTS attempts")
    }

    /** Waits until the object found by [selector] keeps the same position across two reads (e.g. a sheet finished sliding in). */
    fun waitUntilStill(selector: BySelector, description: String) {
        fun bounds() = retryOnStale { require(selector, description).visibleBounds }
        var previous = bounds()
        poll("$description to stop moving") {
            SystemClock.sleep(STILL_INTERVAL_MS)
            val current = bounds()
            (current == previous).also { previous = current }
        }
    }

    /** Waits until the first of [selectors] shows up; returns its index. */
    fun waitForAny(description: String, vararg selectors: BySelector, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Int {
        var found = -1
        poll(description, timeoutMs) {
            found = selectors.indexOfFirst { device.hasObject(it) }
            found >= 0
        }
        return found
    }

    fun waitGone(selector: BySelector, description: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS) {
        if (device.wait(Until.gone(selector), timeoutMs)) return
        dropCachedNodes()
        if (device.hasObject(selector)) {
            throw AssertionError("Timed out after ${timeoutMs}ms waiting for $description to disappear")
        }
    }

    /** Polls [condition] every [POLL_INTERVAL_MS] until it holds or [timeoutMs] elapses. */
    fun poll(description: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS, condition: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMs * NANOS_PER_MS
        while (!condition()) {
            if (System.nanoTime() > deadline) {
                dropCachedNodes()
                if (condition()) return
                throw AssertionError("Timed out after ${timeoutMs}ms waiting for $description")
            }
            device.waitForIdle(POLL_INTERVAL_MS)
        }
    }

    /**
     * Finds [selector], swiping the screen upwards (bounded) when it is off-screen. A match whose centre lies in
     * the bottom [bottomInsetPx] (e.g. behind the navigation bar) does not count as visible.
     */
    fun scrollTo(
        selector: BySelector,
        description: String,
        bottomInsetPx: Int = 0,
        maxSwipes: Int = MAX_SWIPES,
    ): UiObject2 {
        repeat(maxSwipes + 1) { attempt ->
            val match = retryOnStale { device.findObjects(selector).firstOrNull { visibleAboveInset(it, bottomInsetPx) } }
            if (match != null) return match
            if (attempt < maxSwipes) swipeUp()
        }
        throw AssertionError("Could not find $description after $maxSwipes swipes")
    }

    /**
     * Like [scrollTo] but returns null when [selector] is not found. Stops as soon as a swipe leaves the screen's
     * text unchanged (end of the list), so long lists are fully covered and short ones return quickly.
     */
    fun scrollToOrNull(selector: BySelector, maxSwipes: Int = MAX_LIST_SWIPES): UiObject2? {
        var previous = visibleTexts()
        var swipes = 0
        var match = retryOnStale { device.findObjects(selector).firstOrNull() }
        while (match == null && swipes < maxSwipes) {
            swipeUp()
            swipes++
            val current = visibleTexts()
            if (current == previous) break
            previous = current
            match = retryOnStale { device.findObjects(selector).firstOrNull() }
        }
        return match
    }

    /** Texts on screen; a node recycled mid-read is skipped (only used to detect that a swipe changed nothing). */
    fun visibleTexts(): List<String> = device.findObjects(By.text(Pattern.compile(".+"))).mapNotNull { runCatching { it.text }.getOrNull() }

    /** The bottom-most match, used for labels that appear both in a title and in the bottom navigation. */
    fun bottomMost(selector: BySelector, description: String): UiObject2 {
        require(selector, description)
        return retryOnStale {
            device.findObjects(selector).maxByOrNull { it.visibleBounds.top }
                ?: throw AssertionError("No $description on screen")
        }
    }

    /**
     * Visible EditTexts ordered top to bottom. Empty Compose text fields expose neither their label nor a text
     * node, so fields that may be empty are addressed by position instead of by label.
     */
    fun editTexts(): List<UiObject2> = retryOnStale {
        device.findObjects(By.clazz("android.widget.EditText")).sortedBy { it.visibleBounds.top }
    }

    /**
     * The text field sitting directly above [belowLabel] (the field's following section header), scrolling the
     * content back down first when the field is off-screen.
     */
    fun fieldAbove(belowLabel: BySelector, description: String): UiObject2 {
        repeat(MAX_SWIPES) {
            val label = device.findObject(belowLabel)
            val field = label?.let { l -> editTexts().lastOrNull { it.visibleBounds.bottom <= l.visibleBounds.top + LABEL_TOLERANCE_PX } }
            if (field != null) return field
            swipeDown()
        }
        throw AssertionError("Could not find $description")
    }

    private fun visibleAboveInset(obj: UiObject2, bottomInsetPx: Int): Boolean = obj.visibleCenter.y < device.displayHeight - bottomInsetPx

    /** Swipes the content back down until a swipe changes nothing (top of the list), bounded by [MAX_LIST_SWIPES]. */
    fun scrollToTop() {
        var previous = visibleTexts()
        repeat(MAX_LIST_SWIPES) {
            swipeDown()
            val current = visibleTexts()
            if (current == previous) return
            previous = current
        }
    }

    private fun swipeDown() {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * SWIPE_TO).toInt(), x, (device.displayHeight * SWIPE_FROM).toInt(), SWIPE_STEPS)
        device.waitForIdle()
    }

    private fun swipeUp() {
        val x = device.displayWidth / 2
        device.swipe(x, (device.displayHeight * SWIPE_FROM).toInt(), x, (device.displayHeight * SWIPE_TO).toInt(), SWIPE_STEPS)
        device.waitForIdle()
        dropCachedNodes() // a scrolled list can otherwise keep being read as it was before the swipe
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
        private const val STILL_INTERVAL_MS = 150L

        /** Capturing a posted notification goes through the platform listener binder; allow more time. */
        const val CAPTURE_TIMEOUT_MS = 20_000L
        private const val LABEL_TOLERANCE_PX = 20
        private const val MAX_CLICK_ATTEMPTS = 3
        private const val CLICK_RESULT_TIMEOUT_MS = 3_000L
        private const val POLL_INTERVAL_MS = 250L
        private const val NANOS_PER_MS = 1_000_000L
        private const val MAX_SWIPES = 8
        private const val MAX_LIST_SWIPES = 30
        private const val SWIPE_FROM = 0.75
        private const val SWIPE_TO = 0.35
        private const val SWIPE_STEPS = 20
    }
}
