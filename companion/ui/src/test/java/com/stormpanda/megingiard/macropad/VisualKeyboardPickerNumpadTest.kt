package com.stormpanda.megingiard.macropad

import com.stormpanda.megingiard.keyboard.LinuxKeycodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualKeyboardPickerNumpadTest {
    @Test
    fun `numpad block offers every keypad key once`() {
        val codes = VKP_NUMPAD_KEYS.map { it.code }
        val expected =
            setOf(
                LinuxKeycodes.KEY_NUMLOCK,
                LinuxKeycodes.KEY_KPSLASH,
                LinuxKeycodes.KEY_KPASTERISK,
                LinuxKeycodes.KEY_KPMINUS,
                LinuxKeycodes.KEY_KPPLUS,
                LinuxKeycodes.KEY_KPENTER,
                LinuxKeycodes.KEY_KPDOT,
                LinuxKeycodes.KEY_KP0,
                LinuxKeycodes.KEY_KP1,
                LinuxKeycodes.KEY_KP2,
                LinuxKeycodes.KEY_KP3,
                LinuxKeycodes.KEY_KP4,
                LinuxKeycodes.KEY_KP5,
                LinuxKeycodes.KEY_KP6,
                LinuxKeycodes.KEY_KP7,
                LinuxKeycodes.KEY_KP8,
                LinuxKeycodes.KEY_KP9,
            )
        assertEquals(expected, codes.toSet())
        assertEquals("no keypad key is listed twice", codes.size, codes.toSet().size)
    }

    @Test
    fun `keypad keycodes match linux input-event-codes and fit the daemon's virtual keyboard`() {
        // megingiard_privd registers KEY_* 1..255 on its uinput keyboard.
        assertTrue(VKP_NUMPAD_KEYS.all { it.code in 1..255 })
        val digitCodes = listOf(82, 79, 80, 81, 75, 76, 77, 71, 72, 73)
        digitCodes.forEachIndexed { digit, code ->
            assertEquals("Num $digit", VKP_NUMPAD_KEYS.single { it.code == code }.actionLabel)
        }
        assertEquals(96, LinuxKeycodes.KEY_KPENTER)
        assertEquals(98, LinuxKeycodes.KEY_KPSLASH)
        assertEquals(55, LinuxKeycodes.KEY_KPASTERISK)
        assertEquals(74, LinuxKeycodes.KEY_KPMINUS)
        assertEquals(78, LinuxKeycodes.KEY_KPPLUS)
        assertEquals(83, LinuxKeycodes.KEY_KPDOT)
        assertEquals(69, LinuxKeycodes.KEY_NUMLOCK)
    }

    @Test
    fun `keypad keys store labels that tell them apart from the main block`() {
        val keypadKeys = VKP_NUMPAD_KEYS.filter { it.code != LinuxKeycodes.KEY_NUMLOCK }
        assertTrue(keypadKeys.all { it.actionLabel.startsWith("Num ") })
        val labels = VKP_NUMPAD_KEYS.map { it.actionLabel }
        assertEquals(labels.size, labels.toSet().size)
    }
}
