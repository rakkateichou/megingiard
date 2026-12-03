package com.stormpanda.megingiard.macropad

import com.stormpanda.megingiard.AppStateManager
import com.stormpanda.megingiard.CompanionViewMode
import com.stormpanda.megingiard.catalog.SystemRoleClassifier
import com.stormpanda.megingiard.session.EmulatorDetectionFunnel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * [ForegroundAppSeed]: when Megingiard's accessibility service connects while a game is already in front, that
 * game's profile is picked without waiting for it to be launched again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundAppSeedTest {
    private lateinit var defaultProfile: PadProfile
    private lateinit var gameProfile: PadProfile

    private fun profile(
        name: String,
        packageName: String?,
    ): PadProfile {
        val layoutId = UUID.randomUUID().toString()
        return PadProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            layouts = listOf(PadLayout(id = layoutId, name = "Default")),
            activeLayoutId = layoutId,
            association = packageName?.let { ProfileAssociation(packageName = it) },
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        AutoSwitchCoordinator.resetForTesting()
        SystemRoleClassifier.setLaunchersForTesting(setOf("com.android.launcher3"))
        AppStateManager.setCompanionViewMode(CompanionViewMode.AUTO)
        defaultProfile = profile("Default", packageName = null)
        gameProfile = profile("Game", packageName = "app.gamenative")
        MacroPadState.loadFrom(listOf(defaultProfile, gameProfile), defaultProfile.id)
    }

    @After
    fun tearDown() {
        AutoSwitchCoordinator.resetForTesting()
        EmulatorDetectionFunnel.resetForTesting()
        AppStateManager.setCompanionViewMode(CompanionViewMode.AUTO)
        Dispatchers.resetMain()
    }

    @Test
    fun `an app already in front picks its profile`() =
        runTest {
            val seeded = ForegroundAppSeed.run(attempts = 10, intervalMs = 500) { "app.gamenative" }

            assertEquals("app.gamenative", seeded)
            assertEquals("app.gamenative", AutoSwitchCoordinator.foregroundApp.value)
            assertEquals(gameProfile.id, MacroPadState.activeProfileId.value)
        }

    @Test
    fun `waits for windows that show up after connecting`() =
        runTest {
            var calls = 0
            val seeded =
                ForegroundAppSeed.run(attempts = 10, intervalMs = 500) {
                    calls++
                    if (calls < 3) null else "app.gamenative"
                }

            assertEquals("app.gamenative", seeded)
            assertEquals(3, calls)
            assertEquals(1000L, currentTime)
            assertEquals(gameProfile.id, MacroPadState.activeProfileId.value)
        }

    @Test
    fun `a window-state event that came first wins`() =
        runTest {
            AutoSwitchCoordinator.onPackageChanged("com.android.chrome")
            var calls = 0
            val seeded =
                ForegroundAppSeed.run(attempts = 10, intervalMs = 500) {
                    calls++
                    "app.gamenative"
                }

            assertNull(seeded)
            assertEquals(0, calls)
            assertEquals("com.android.chrome", AutoSwitchCoordinator.foregroundApp.value)
            assertEquals(defaultProfile.id, MacroPadState.activeProfileId.value)
        }

    @Test
    fun `gives up when no app window shows up`() =
        runTest {
            var calls = 0
            val seeded =
                ForegroundAppSeed.run(attempts = 4, intervalMs = 500) {
                    calls++
                    null
                }

            assertNull(seeded)
            assertEquals(4, calls)
            assertEquals(1500L, currentTime)
            assertNull(AutoSwitchCoordinator.foregroundApp.value)
            assertEquals(defaultProfile.id, MacroPadState.activeProfileId.value)
        }

    @Test
    fun `primaryPackage takes the topmost app window on the primary display, not Megingiard's own`() {
        val windows =
            listOf(
                ForegroundAppSeed.Window("com.android.systemui", isApplication = false, displayId = 0),
                ForegroundAppSeed.Window("com.stormpanda.megingiard", isApplication = true, displayId = 0),
                ForegroundAppSeed.Window("rip.moth.cocoonshell", isApplication = true, displayId = 4),
                ForegroundAppSeed.Window(null, isApplication = true, displayId = 0),
                ForegroundAppSeed.Window(" ", isApplication = true, displayId = 0),
                ForegroundAppSeed.Window("app.gamenative", isApplication = true, displayId = 0),
                ForegroundAppSeed.Window("com.android.chrome", isApplication = true, displayId = 0),
            )

        assertEquals(
            "app.gamenative",
            ForegroundAppSeed.primaryPackage(windows, ownPackage = "com.stormpanda.megingiard", primaryDisplay = 0),
        )
        assertNull(
            ForegroundAppSeed.primaryPackage(windows.take(3), ownPackage = "com.stormpanda.megingiard", primaryDisplay = 0),
        )
    }
}
