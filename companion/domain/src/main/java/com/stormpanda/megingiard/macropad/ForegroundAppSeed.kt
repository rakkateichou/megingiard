package com.stormpanda.megingiard.macropad

import kotlinx.coroutines.delay

/**
 * Tells [AutoSwitchCoordinator] which app is already on the primary screen when Megingiard's accessibility service
 * connects. Window-state events only report changes, so after Megingiard (re)started, an app or game that was already
 * running stayed unknown, and its profile wasn't picked, until it was launched again.
 */
object ForegroundAppSeed {
    /** One window as the accessibility service lists it (topmost first). */
    data class Window(
        val packageName: String?,
        val isApplication: Boolean,
        val displayId: Int,
    )

    /** The package of the topmost app window on [primaryDisplay], other than [ownPackage]'s. */
    fun primaryPackage(
        windows: List<Window>,
        ownPackage: String,
        primaryDisplay: Int,
    ): String? =
        windows
            .asSequence()
            .filter { it.isApplication && it.displayId == primaryDisplay }
            .mapNotNull { it.packageName?.trim() }
            .firstOrNull { it.isNotEmpty() && it != ownPackage }

    /**
     * Reports the app [findForeground] finds to [AutoSwitchCoordinator]. The windows can take a moment to show up
     * after the service connects, so it tries up to [attempts] times, [intervalMs] apart. It stops early when a
     * window-state event has already told the coordinator. Returns the package it reported, or null.
     */
    suspend fun run(
        attempts: Int,
        intervalMs: Long,
        findForeground: () -> String?,
    ): String? {
        repeat(attempts) { attempt ->
            if (AutoSwitchCoordinator.foregroundApp.value != null) return null
            val foreground = findForeground()
            if (foreground != null) {
                AutoSwitchCoordinator.onPackageChanged(foreground)
                return foreground
            }
            if (attempt < attempts - 1) delay(intervalMs)
        }
        return null
    }
}
