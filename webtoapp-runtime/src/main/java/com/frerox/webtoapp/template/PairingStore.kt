/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.content.Context

object PairingStore {
    private const val PREFS = "toolz_remote_pairing"
    private const val KEY_PAIRED = "is_paired"
    private const val KEY_PAIRED_PKG = "paired_pkg"
    private const val KEY_PAIRED_AT = "paired_at"

    fun isPaired(context: Context, callingPackage: String?): Boolean {
        if (callingPackage.isNullOrBlank()) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_PAIRED, false) &&
            prefs.getString(KEY_PAIRED_PKG, null) == callingPackage
    }

    fun isAnyPaired(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PAIRED, false)
    }

    fun approve(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_PAIRED, true)
            .putString(KEY_PAIRED_PKG, packageName)
            .putLong(KEY_PAIRED_AT, System.currentTimeMillis())
            .apply()
    }

    fun revoke(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .clear()
            .apply()
    }
}
