package com.stormpanda.megingiard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Invariant tests for the three keyboard layouts.
 *
 * Verifies the rules from AGENTS.md §9.8:
 * - All keycodes that target the kernel uinput device must be in 1..255
 *   (the trackpoint sentinel uses 0; modifier keys still inject and must be > 0).
 *
 * Plus structural invariants:
 * - Every layout has 4 rows.
 * - Key IDs are unique within a layout.
 * - All non-trackpoint keys have linuxKeycode in 0..255.
 */
class KeyboardLayoutTest {
    private val defaultLayouts = KbLayout.entries.associate { it.name to keyboardLayoutFor(it) }

    private val layouts =
        KbLayout.entries
            .flatMap { layout ->
                KeyboardMode.entries.map { mode -> "${layout.name}_$mode" to keyboardLayoutFor(layout, mode) }
            }.toMap()

    @Test
    fun `every default layout has four rows`() {
        for ((name, layout) in defaultLayouts) {
            assertEquals("$name row count", 4, layout.size)
        }
    }

    @Test
    fun `every full layout has six rows and correct row weights`() {
        val fullLayouts = KbLayout.entries.associate { it.name to keyboardLayoutFor(it, KeyboardMode.FULL) }
        for ((name, layout) in fullLayouts) {
            assertEquals("$name full row count", 6, layout.size)
            for (rowIndex in layout.indices) {
                val row = layout[rowIndex]
                val totalWeight = row.sumOf { it.widthWeight.toDouble() }
                assertEquals("$name full layout row $rowIndex total weight", 15.0, totalWeight, 0.01)
            }
        }
    }

    @Test
    fun `key ids are unique within each layout`() {
        for ((name, layout) in layouts) {
            val allIds = layout.flatten().map { it.id }
            val duplicates =
                allIds
                    .groupingBy { it }
                    .eachCount()
                    .filter { it.value > 1 }
                    .keys
            assertTrue("$name has duplicate ids: $duplicates", duplicates.isEmpty())
        }
    }

    @Test
    fun `all keycodes are within 0 to 255 range`() {
        for ((name, layout) in layouts) {
            for (key in layout.flatten()) {
                assertTrue(
                    "$name key '${key.id}' has out-of-range keycode ${key.linuxKeycode}",
                    key.linuxKeycode in 0..255,
                )
            }
        }
    }

    @Test
    fun `all width weights are positive`() {
        for ((name, layout) in layouts) {
            for (key in layout.flatten()) {
                assertTrue(
                    "$name key '${key.id}' has non-positive width weight ${key.widthWeight}",
                    key.widthWeight > 0f,
                )
            }
        }
    }

    @Test
    fun `findKeyInLayout returns matching key when present`() {
        val layout = qwertzLayout()
        val first = layout.flatten().first { it.type == KeyType.NORMAL }
        val found = findKeyInLayout(layout, first.id)
        assertNotNull(found)
        assertEquals(first.id, found!!.id)
        assertEquals(first.linuxKeycode, found.linuxKeycode)
    }

    @Test
    fun `findKeyInLayout returns null for unknown id`() {
        assertNull(findKeyInLayout(qwertzLayout(), "this-id-does-not-exist"))
    }

    @Test
    fun `every layout contains at least one MODIFIER key`() {
        // The symbols and numeric pages have no Shift; the letters and full pages must.
        val pagesWithShift = listOf(KeyboardMode.LETTERS, KeyboardMode.FULL)
        for ((name, layout) in layouts.filterKeys { name -> pagesWithShift.any { name.endsWith("_$it") } }) {
            val modifiers = layout.flatten().filter { it.type == KeyType.MODIFIER }
            assertTrue("$name has no MODIFIER keys", modifiers.isNotEmpty())
        }
    }

    @Test
    fun `symbols layouts contain ABC switcher key`() {
        val sym1 = qwertzLayout(KeyboardMode.SYMBOLS_1)
        assertNotNull("Symbols 1 has ABC switcher key", findKeyInLayout(sym1, "mode_switch_abc"))
    }

    @Test
    fun `findKeyInLayout filters switcher keys correctly across modes`() {
        val letters = qwertzLayout(KeyboardMode.LETTERS)
        val symbols = qwertzLayout(KeyboardMode.SYMBOLS_1)

        // mode_switch (?123) exists in letters mode but not symbols mode
        assertNotNull(findKeyInLayout(letters, "mode_switch"))
        assertNull(findKeyInLayout(symbols, "mode_switch"))

        // mode_switch_abc (ABC) exists in symbols mode but not letters mode
        assertNotNull(findKeyInLayout(symbols, "mode_switch_abc"))
        assertNull(findKeyInLayout(letters, "mode_switch_abc"))
    }

    @Test
    fun `numeric layout contains expected keys and row count`() {
        val numLayout = qwertzLayout(KeyboardMode.NUMERIC)
        assertEquals("Numeric layout has 4 rows", 4, numLayout.size)
        val expectedKeys = listOf("mode_switch_abc", "mode_switch", "plus", "minus", "asterisk", "slash") + (0..9).map { "num_$it" }
        for (id in expectedKeys) {
            assertNotNull("Numeric has $id", findKeyInLayout(numLayout, id))
        }
    }

    @Test
    fun `KeyboardLayoutState holds correct mode and grid`() {
        val grid = qwertzLayout(KeyboardMode.LETTERS)
        val state = KeyboardLayoutState(KeyboardMode.LETTERS, grid)
        assertEquals(KeyboardMode.LETTERS, state.mode)
        assertEquals(grid, state.grid)
    }

    @Test
    fun `getPopupOptions generates expected options list`() {
        val eKey = KeyDef("e", "e", 18, superscript = "3")
        assertEquals(listOf("3"), getPopupOptions(eKey))
        assertTrue(getPopupOptions(KeyDef("f", "f", 33)).isEmpty())
        assertEquals(listOf("!"), getPopupOptions(KeyDef("1", "1", 2, shiftLabel = "!")))
        assertEquals(
            listOf("(", "[", "{", "<"),
            getPopupOptions(KeyDef("j", "j", 36, superscript = "(", popupOptions = listOf("(", "[", "{", "<"))),
        )
        assertEquals(
            listOf("[", "{", "<"),
            getPopupOptions(KeyDef("lparen", "(", 10, popupOptions = listOf("[", "{", "<"))),
        )
    }

    @Test
    fun `getSuperscriptDisplayLabel returns correct combined superscript strings`() {
        assertEquals(
            "( [ { <",
            getSuperscriptDisplayLabel(KeyDef("j", "j", 36, superscript = "(", popupOptions = listOf("(", "[", "{", "<"))),
        )
        assertEquals("[ { <", getSuperscriptDisplayLabel(KeyDef("lparen", "(", 10, popupOptions = listOf("[", "{", "<"))))
        assertEquals("3", getSuperscriptDisplayLabel(KeyDef("e", "e", 18, superscript = "3")))
    }

    @Test
    fun `all ergonomic popup options resolve via the layout's charToKeyMapping`() {
        val ergoModes = listOf(KeyboardMode.LETTERS, KeyboardMode.SYMBOLS_1, KeyboardMode.NUMERIC)
        for (layout in KbLayout.entries) {
            for (mode in ergoModes) {
                for (key in keyboardLayoutFor(layout, mode).flatten()) {
                    for (shiftOrCaps in listOf(false, true)) {
                        for (opt in getPopupOptions(key, shiftOrCaps)) {
                            if (key.shiftLabel == opt) continue
                            val mapping = opt.singleOrNull()?.let(layout::charToKeyMapping)
                            assertNotNull("$layout $mode: no key for popup option '$opt' on key '${key.id}'", mapping)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `layouts keep their persisted names and show the Cyrillic name for JCUKEN`() {
        assertEquals(listOf("QWERTZ", "QWERTY", "AZERTY", "JCUKEN"), KbLayout.entries.map { it.name })
        assertEquals("ЙЦУКЕН", KbLayout.JCUKEN.displayName)
        assertEquals("QWERTY", KbLayout.QWERTY.displayName)
    }

    @Test
    fun `JCUKEN offers every Russian letter in ergonomic and full mode`() {
        val alphabet = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
        val full = keyboardLayoutFor(KbLayout.JCUKEN, KeyboardMode.FULL).flatten().map { it.label }
        val ergo = keyboardLayoutFor(KbLayout.JCUKEN).flatten()
        val ergoLetters = ergo.map { it.label } + ergo.flatMap { getPopupOptions(it) }
        for (letter in alphabet.map { it.toString() }) {
            assertEquals("full layout has '$letter' once", 1, full.count { it == letter })
            assertTrue("ergonomic layout offers '$letter'", letter in ergoLetters)
        }
    }

    @Test
    fun `every JCUKEN key types its label on the Russian layout`() {
        for (mode in KeyboardMode.entries) {
            for (key in keyboardLayoutFor(KbLayout.JCUKEN, mode).flatten()) {
                if (key.type != KeyType.NORMAL || key.linuxKeycode == 0 || !key.isCharacterKey) continue
                if (key.linuxKeycode == LinuxKeycodes.KEY_SPACE) continue // "␣" / blank labels
                val char = key.label.singleOrNull() ?: continue
                val expected = LinuxKeycodes.russianCharToKeyMapping(char)
                assertNotNull("$mode '${key.id}': '$char' is not on the Russian layout", expected)
                assertEquals("$mode '${key.id}' keycode", expected!!.keycode, key.linuxKeycode)
                assertEquals(
                    "$mode '${key.id}' needs Shift",
                    expected.shift,
                    LinuxKeycodes.KEY_LEFTSHIFT in key.autoModifiers,
                )
                val shiftLabel = key.shiftLabel ?: continue
                val shifted = LinuxKeycodes.russianCharToKeyMapping(shiftLabel.single())
                assertNotNull("$mode '${key.id}': Shift label '$shiftLabel' is not on the Russian layout", shifted)
                assertEquals("$mode '${key.id}' Shift label keycode", key.linuxKeycode, shifted!!.keycode)
                assertTrue("$mode '${key.id}' Shift label needs Shift", shifted.shift)
            }
        }
    }

    @Test
    fun `russianCharToKeyMapping follows the Russian layout and rejects characters it cannot type`() {
        val ru = LinuxKeycodes::russianCharToKeyMapping
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_Q, "Й", shift = false), ru('й'))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_Q, "Й", shift = true), ru('Й'))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_GRAVE, "Ё", shift = true), ru('Ё'))
        assertEquals(LinuxKeycodes.KEY_RIGHTBRACE, ru('ъ')?.keycode)
        assertEquals(LinuxKeycodes.KEY_APOSTROPHE, ru('э')?.keycode)
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_SLASH, ".", shift = false), ru('.'))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_SLASH, ",", shift = true), ru(','))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_3, "№", shift = true), ru('№'))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_2, "\"", shift = true), ru('"'))
        assertEquals(LinuxKeycodes.KeyMapping(LinuxKeycodes.KEY_BACKSLASH, "/", shift = true), ru('/'))
        assertEquals(LinuxKeycodes.charToKeyMapping('7'), ru('7'))
        assertEquals(LinuxKeycodes.charToKeyMapping('\\'), ru('\\'))
        for (char in "qQ@#$^&[]{}<>'`~|") {
            assertNull("'$char' is not on the Russian layout", ru(char))
        }
        assertNull(KbLayout.JCUKEN.charToKeyMapping('@'))
        assertEquals(LinuxKeycodes.charToKeyMapping('@'), KbLayout.QWERTY.charToKeyMapping('@'))
    }

    @Test
    fun `layout switch goes to ЙЦУКЕН from Latin and back to the last Latin layout`() {
        for (latin in listOf(KbLayout.QWERTY, KbLayout.QWERTZ, KbLayout.AZERTY)) {
            assertTrue(latin.isLatin)
            assertEquals(KbLayout.JCUKEN, latin.switchTarget(latinLayout = KbLayout.QWERTZ))
            assertEquals(latin, KbLayout.JCUKEN.switchTarget(latinLayout = latin))
        }
        assertFalse(KbLayout.JCUKEN.isLatin)
        assertEquals(KbLayout.QWERTY, KbLayout.JCUKEN.switchTarget(latinLayout = KbLayout.JCUKEN))
    }

    @Test
    fun `every layout has a two-letter language tag`() {
        assertEquals("EN", KbLayout.QWERTY.languageTag)
        assertEquals("DE", KbLayout.QWERTZ.languageTag)
        assertEquals("FR", KbLayout.AZERTY.languageTag)
        assertEquals("RU", KbLayout.JCUKEN.languageTag)
        assertEquals(KbLayout.entries.size, KbLayout.entries.map { it.languageTag }.toSet().size)
    }

    @Test
    fun `layout switch keys press in order and release in reverse`() {
        assertEquals(emptyList<Pair<Int, Boolean>>(), KbLayoutSwitchKey.NONE.keyEvents())
        assertEquals(
            listOf(LinuxKeycodes.KEY_BACKSLASH to true, LinuxKeycodes.KEY_BACKSLASH to false),
            KbLayoutSwitchKey.BACKSLASH.keyEvents(),
        )
        assertEquals(
            listOf(
                LinuxKeycodes.KEY_LEFTCTRL to true,
                LinuxKeycodes.KEY_SPACE to true,
                LinuxKeycodes.KEY_SPACE to false,
                LinuxKeycodes.KEY_LEFTCTRL to false,
            ),
            KbLayoutSwitchKey.CTRL_SPACE.keyEvents(),
        )
        assertEquals(
            listOf(
                LinuxKeycodes.KEY_LEFTALT to true,
                LinuxKeycodes.KEY_LEFTSHIFT to true,
                LinuxKeycodes.KEY_LEFTSHIFT to false,
                LinuxKeycodes.KEY_LEFTALT to false,
            ),
            KbLayoutSwitchKey.ALT_SHIFT.keyEvents(),
        )
        for (key in KbLayoutSwitchKey.entries) {
            assertEquals(key != KbLayoutSwitchKey.NONE, key.displayName.isNotEmpty())
        }
    }

    @Test
    fun `popup options follow Shift for letters only`() {
        val key = KeyDef("е", "е", LinuxKeycodes.KEY_T, popupOptions = listOf("ё", "5"))
        assertEquals(listOf("ё", "5"), getPopupOptions(key, isShiftOrCapsActive = false))
        assertEquals(listOf("Ё", "5"), getPopupOptions(key, isShiftOrCapsActive = true))
        val digit = KeyDef("q", "q", LinuxKeycodes.KEY_Q, superscript = "1")
        assertEquals(listOf("1"), getPopupOptions(digit, isShiftOrCapsActive = true))
    }

    @Test
    fun `resolveDisplayLabel returns normal, shift, caps, and altGr labels`() {
        val letterKey = KeyDef("q", "q", LinuxKeycodes.KEY_Q, altGrLabel = "@")
        assertEquals("q", letterKey.resolveDisplayLabel(isShiftActive = false, isCapsActive = false, isAltGrActive = false))
        assertEquals("Q", letterKey.resolveDisplayLabel(isShiftActive = true, isCapsActive = false, isAltGrActive = false))
        assertEquals("Q", letterKey.resolveDisplayLabel(isShiftActive = false, isCapsActive = true, isAltGrActive = false))
        assertEquals("@", letterKey.resolveDisplayLabel(isShiftActive = false, isCapsActive = false, isAltGrActive = true))
        assertEquals("@", letterKey.resolveDisplayLabel(isShiftActive = true, isCapsActive = false, isAltGrActive = true))

        val digitKey = KeyDef("1", "1", LinuxKeycodes.KEY_1, shiftLabel = "!")
        assertEquals("1", digitKey.resolveDisplayLabel(isShiftActive = false, isCapsActive = false, isAltGrActive = false))
        assertEquals("!", digitKey.resolveDisplayLabel(isShiftActive = true, isCapsActive = false, isAltGrActive = false))
    }
}
