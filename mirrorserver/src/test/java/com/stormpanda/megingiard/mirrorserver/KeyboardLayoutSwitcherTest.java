package com.stormpanda.megingiard.mirrorserver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KeyboardLayoutSwitcherTest {
    private static final String PREFIX = "com.android.inputdevices/com.android.inputdevices.InputDeviceReceiver/";

    @Test
    public void findLayout_matchesTheLastPartOfTheDescriptorOnly() {
        String[] descriptors = {
            PREFIX + "keyboard_layout_english_us",
            PREFIX + "keyboard_layout_english_us_intl",
            PREFIX + "keyboard_layout_russian_mac",
            PREFIX + "keyboard_layout_russian",
        };
        assertEquals(PREFIX + "keyboard_layout_russian", KeyboardLayoutSwitcher.findLayout(descriptors, "keyboard_layout_russian"));
        assertEquals(PREFIX + "keyboard_layout_english_us", KeyboardLayoutSwitcher.findLayout(descriptors, "keyboard_layout_english_us"));
        assertNull(KeyboardLayoutSwitcher.findLayout(descriptors, "keyboard_layout_german"));
        assertNull(KeyboardLayoutSwitcher.findLayout(descriptors, "russian"));
        assertNull(KeyboardLayoutSwitcher.findLayout(new String[] {null}, "keyboard_layout_russian"));
    }

    @Test
    public void isLayoutName_acceptsOnlyLettersDigitsAndUnderscores() {
        assertTrue(KeyboardLayoutSwitcher.isLayoutName("keyboard_layout_russian"));
        assertTrue(KeyboardLayoutSwitcher.isLayoutName("Layout2"));
        assertFalse(KeyboardLayoutSwitcher.isLayoutName(""));
        assertFalse(KeyboardLayoutSwitcher.isLayoutName("a/b"));
        assertFalse(KeyboardLayoutSwitcher.isLayoutName("keyboard layout"));
    }

    @Test
    public void run_rejectsBadArgumentsBeforeTouchingAndroid() {
        assertEquals(KeyboardLayoutSwitcher.EXIT_USAGE, KeyboardLayoutSwitcher.run(new String[0]));
        assertEquals(KeyboardLayoutSwitcher.EXIT_USAGE, KeyboardLayoutSwitcher.run(new String[] {"Megingiard Virtual Keyboard"}));
        assertEquals(KeyboardLayoutSwitcher.EXIT_USAGE, KeyboardLayoutSwitcher.run(new String[] {"", "keyboard_layout_russian"}));
        assertEquals(
                KeyboardLayoutSwitcher.EXIT_USAGE,
                KeyboardLayoutSwitcher.run(new String[] {"Megingiard Virtual Keyboard", "../keyboard_layout_russian"}));
    }
}
