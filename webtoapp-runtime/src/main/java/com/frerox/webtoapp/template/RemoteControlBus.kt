/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

sealed interface RemoteCommand {
    data object Reload : RemoteCommand
    data class Navigate(val url: String) : RemoteCommand
    data object ClearCache : RemoteCommand
    data object ClearCookies : RemoteCommand
    data class InjectJs(val script: String) : RemoteCommand
    data class InjectCss(val css: String) : RemoteCommand
    data class UpdateFlags(
        val pullToRefresh: Boolean? = null,
        val zoomEnabled: Boolean? = null,
        val jsEnabled: Boolean? = null,
    ) : RemoteCommand
}

object RemoteControlBus {
    @Volatile var isRunning: Boolean = false
    @Volatile var currentUrl: String = ""
    @Volatile var pageTitle: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(RemoteCommand) -> Unit>()

    fun register(listener: (RemoteCommand) -> Unit) {
        listeners.add(listener)
    }

    fun unregister(listener: (RemoteCommand) -> Unit) {
        listeners.remove(listener)
    }

    fun dispatch(command: RemoteCommand) {
        mainHandler.post {
            listeners.forEach { it(command) }
        }
    }
}
