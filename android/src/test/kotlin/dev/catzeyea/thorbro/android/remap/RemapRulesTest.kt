package dev.catzeyea.thorbro.android.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which action a button gets, controller-specific over all, and the saved text form. */
class RemapRulesTest {

    // Values of android.view.KeyEvent constants, written out like in ControllerNavigationTest.
    private val buttonZ = 101 // KEYCODE_BUTTON_Z
    private val buttonA = 96 // KEYCODE_BUTTON_A
    private val unknown = 0 // KEYCODE_UNKNOWN


    private val capture = RemapSource.of(buttonZ, 309)
    private val unnamed = RemapSource.of(unknown, 314)

    @Test
    fun `a binding for one controller wins over one for all`() {
        val list = listOf(
            RemapBinding(RemapBinding.ALL, capture, RemapAction.Home),
            RemapBinding("pro", capture, RemapAction.Back),
        )
        assertEquals(RemapAction.Back, RemapRules.resolve(list, "pro", capture))
        assertEquals(RemapAction.Home, RemapRules.resolve(list, "other", capture))
    }

    @Test
    fun `an unmapped button resolves to nothing`() {
        assertNull(RemapRules.resolve(listOf(RemapBinding("pro", capture, RemapAction.Back)), "pro", RemapSource.of(buttonA, 304)))
    }

    @Test
    fun `navigation buttons are not remapped while ThorBro has the focus`() {
        // D-pad up, down, left, right, center, then A, B, Y.
        for (keyCode in listOf(19, 20, 21, 22, 23, buttonA, 97, 100)) {
            val source = RemapSource.of(keyCode, 0)
            val list = listOf(RemapBinding(RemapBinding.ALL, source, RemapAction.Nothing))
            assertNull(RemapRules.resolvePress(list, "pro", source, thorBroFocused = true))
            assertEquals(RemapAction.Nothing, RemapRules.resolvePress(list, "pro", source, thorBroFocused = false))
        }
    }

    @Test
    fun `other buttons stay remapped in ThorBro`() {
        for (source in listOf(capture, unnamed)) {
            val list = listOf(RemapBinding("pro", source, RemapAction.Back))
            assertEquals(RemapAction.Back, RemapRules.resolvePress(list, "pro", source, thorBroFocused = true))
        }
    }

    @Test
    fun `setting a button again replaces its binding`() {
        val first = RemapRules.with(emptyList(), RemapBinding("pro", capture, RemapAction.Back))
        val second = RemapRules.with(first, RemapBinding("pro", capture, RemapAction.Screenshot))
        assertEquals(listOf(RemapBinding("pro", capture, RemapAction.Screenshot)), second)
        assertEquals(emptyList<RemapBinding>(), RemapRules.without(second, "pro", capture))
    }

    @Test
    fun `unnamed buttons are told apart by scan code only`() {
        assertEquals(RemapSource(buttonZ, 0), capture.copy(scanCode = 0))
        assertEquals(RemapSource(unknown, 314), unnamed)
        assertEquals(RemapSource(buttonZ, 0), RemapSource.decode(capture.encode()))
        assertEquals(unnamed, RemapSource.decode(unnamed.encode()))
    }

    @Test
    fun `bindings survive saving and loading, broken lines are skipped`() {
        val list = listOf(RemapBinding("pro", capture, RemapAction.Back), RemapBinding(RemapBinding.ALL, unnamed, RemapAction.Nothing))
        assertEquals(list, RemapRules.decode(RemapRules.encode(list)))
        assertEquals(list, RemapRules.decode(RemapRules.encode(list) + "\ngarbage\n\tk1\tback\nx\tk1\tunknown_action"))
        assertEquals(emptyList<RemapBinding>(), RemapRules.decode(null))
    }
}
