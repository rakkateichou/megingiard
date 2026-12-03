package com.stormpanda.megingiard.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.preferencesOf
import com.stormpanda.megingiard.keyboard.KbLayout
import com.stormpanda.megingiard.keyboard.KbLayoutSwitchKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

private const val TAG = "KeyboardSettingsTest"

@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardSettingsTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var tempFile: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        tempFile = File.createTempFile("keyboard_settings_test", ".preferences_pb")
        tempFile.deleteOnExit()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempFile.delete()
    }

    @Test
    fun testKeyboardTouchpadSettingDefaultAndUpdates() =
        runTest(testDispatcher) {
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val testDataStore =
                PreferenceDataStoreFactory.create(
                    produceFile = { tempFile },
                    scope = testScope,
                )

            KeyboardSettings.init(testDataStore, testScope)

            // 1. Verify default value is true
            assertTrue(KeyboardSettings.kbTouchpadEnabled.value)

            // 2. Set to false and verify it updates in flow
            KeyboardSettings.setKbTouchpadEnabled(false)
            testScheduler.advanceUntilIdle()
            assertFalse(KeyboardSettings.kbTouchpadEnabled.value)

            // 3. Verify it is persisted in the DataStore
            val prefs = testDataStore.data.first()
            assertTrue(prefs[KEY_KB_TOUCHPAD_ENABLED] == false)

            // 4. Set back to true and verify it is updated and persisted
            KeyboardSettings.setKbTouchpadEnabled(true)
            testScheduler.advanceUntilIdle()
            assertTrue(KeyboardSettings.kbTouchpadEnabled.value)

            val updatedPrefs = testDataStore.data.first()
            assertTrue(updatedPrefs[KEY_KB_TOUCHPAD_ENABLED] == true)
        }

    @Test
    fun testKeyboardAutoOpenOnFocusSetting() =
        runTest(testDispatcher) {
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val testDataStore =
                PreferenceDataStoreFactory.create(
                    produceFile = { tempFile },
                    scope = testScope,
                )

            KeyboardSettings.init(testDataStore, testScope)

            // 1. Verify default value: auto-open is true by default
            assertTrue(KeyboardSettings.kbAutoOpenOnFocus.value)

            // 2. Disable auto-open and verify persistence
            KeyboardSettings.setKbAutoOpenOnFocus(false)
            testScheduler.advanceUntilIdle()
            assertFalse(KeyboardSettings.kbAutoOpenOnFocus.value)

            val prefs = testDataStore.data.first()
            assertTrue(prefs[KEY_KB_AUTO_OPEN_ON_FOCUS] == false)

            // 3. Reset
            KeyboardSettings.setKbAutoOpenOnFocus(true)
            testScheduler.advanceUntilIdle()
            assertTrue(KeyboardSettings.kbAutoOpenOnFocus.value)
        }

    @Test
    fun testKeyboardAutoHideOnFocusLossSetting() =
        runTest(testDispatcher) {
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val testDataStore =
                PreferenceDataStoreFactory.create(
                    produceFile = { tempFile },
                    scope = testScope,
                )

            KeyboardSettings.init(testDataStore, testScope)

            // 1. Verify default value: auto-hide is true by default
            assertTrue(KeyboardSettings.kbAutoHideOnFocusLoss.value)

            // 2. Disable auto-hide and verify persistence
            KeyboardSettings.setKbAutoHideOnFocusLoss(false)
            testScheduler.advanceUntilIdle()
            assertFalse(KeyboardSettings.kbAutoHideOnFocusLoss.value)

            val prefs = testDataStore.data.first()
            assertTrue(prefs[KEY_KB_AUTO_HIDE_ON_FOCUS_LOSS] == false)

            // 3. Reset
            KeyboardSettings.setKbAutoHideOnFocusLoss(true)
            testScheduler.advanceUntilIdle()
            assertTrue(KeyboardSettings.kbAutoHideOnFocusLoss.value)
        }

    @Test
    fun testLatinLayoutFollowsLatinChoicesOnly() =
        runTest(testDispatcher) {
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val testDataStore =
                PreferenceDataStoreFactory.create(
                    produceFile = { tempFile },
                    scope = testScope,
                )
            KeyboardSettings.resetForTesting()
            KeyboardSettings.init(testDataStore, testScope)

            KeyboardSettings.setKbLayout(KbLayout.QWERTY)
            KeyboardSettings.setKbLayout(KbLayout.JCUKEN)
            testScheduler.advanceUntilIdle()
            assertEquals(KbLayout.JCUKEN, KeyboardSettings.kbLayout.value)
            assertEquals(KbLayout.QWERTY, KeyboardSettings.kbLatinLayout.value)

            val prefs = testDataStore.data.first()
            assertEquals(KbLayout.JCUKEN.name, prefs[KEY_KB_LAYOUT])
            assertEquals(KbLayout.QWERTY.name, prefs[KEY_KB_LATIN_LAYOUT])
        }

    @Test
    fun testLatinLayoutLoadsFromOlderSettings() {
        KeyboardSettings.resetForTesting()
        // Saved before the switch button existed: only kb_layout, and it is Latin.
        KeyboardSettings.loadFrom(preferencesOf(KEY_KB_LAYOUT to KbLayout.AZERTY.name))
        assertEquals(KbLayout.AZERTY, KeyboardSettings.kbLatinLayout.value)

        // ЙЦУКЕН with no saved Latin layout keeps the default.
        KeyboardSettings.resetForTesting()
        KeyboardSettings.loadFrom(preferencesOf(KEY_KB_LAYOUT to KbLayout.JCUKEN.name))
        assertEquals(KbLayout.QWERTZ, KeyboardSettings.kbLatinLayout.value)

        // A saved Latin layout wins, and an unknown switch key name is ignored.
        KeyboardSettings.resetForTesting()
        KeyboardSettings.loadFrom(
            preferencesOf(
                KEY_KB_LAYOUT to KbLayout.JCUKEN.name,
                KEY_KB_LATIN_LAYOUT to KbLayout.QWERTY.name,
                KEY_KB_LAYOUT_SWITCH_KEY to "BACKSLASH", // an option that no longer exists
            ),
        )
        assertEquals(KbLayout.QWERTY, KeyboardSettings.kbLatinLayout.value)
        assertEquals(KbLayoutSwitchKey.NONE, KeyboardSettings.kbLayoutSwitchKey.value)
        KeyboardSettings.resetForTesting()
    }

    @Test
    fun testLayoutSwitchKeySetting() =
        runTest(testDispatcher) {
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val testDataStore =
                PreferenceDataStoreFactory.create(
                    produceFile = { tempFile },
                    scope = testScope,
                )
            KeyboardSettings.resetForTesting()
            KeyboardSettings.init(testDataStore, testScope)
            assertEquals(KbLayoutSwitchKey.NONE, KeyboardSettings.kbLayoutSwitchKey.value)

            KeyboardSettings.setKbLayoutSwitchKey(KbLayoutSwitchKey.ALT_SHIFT)
            testScheduler.advanceUntilIdle()
            assertEquals(KbLayoutSwitchKey.ALT_SHIFT, KeyboardSettings.kbLayoutSwitchKey.value)
            assertEquals(KbLayoutSwitchKey.ALT_SHIFT.name, testDataStore.data.first()[KEY_KB_LAYOUT_SWITCH_KEY])

            KeyboardSettings.resetForTesting()
            KeyboardSettings.loadFrom(testDataStore.data.first())
            assertEquals(KbLayoutSwitchKey.ALT_SHIFT, KeyboardSettings.kbLayoutSwitchKey.value)
            KeyboardSettings.resetForTesting()
        }
}
