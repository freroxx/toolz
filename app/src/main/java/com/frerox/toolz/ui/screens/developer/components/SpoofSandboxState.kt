/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * Composable-side access to the spoof sandbox, for screens that need to
 * relax UI affordances (permission prompts, onboarding, setup nags) while
 * a tool's sandbox is active. ViewModels are preferred for data — this is
 * only for tiny screen-level decisions.
 */

package com.frerox.toolz.ui.screens.developer.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.ui.navigation.Screen
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.frerox.toolz.ui.components.ExpressiveSurface

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SpoofGateEntryPoint {
    fun spoofGate(): SpoofGate
}

/**
 * DEV-SANDBOX: true while [tool]'s sandbox is active (master ON + tool flag ON).
 * Defaults to false for the first frame, then updates reactively — screens use
 * it to skip permission placeholders and setup flows the sandbox renders moot.
 */
@Composable
fun rememberSandboxActive(tool: DevToolId): Boolean {
    val context = LocalContext.current
    val gate = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            SpoofGateEntryPoint::class.java,
        ).spoofGate()
    }
    return gate.active(tool)
        .collectAsStateWithLifecycle(initialValue = false)
        .value
}

/**
 * Global in-tool sandbox banner. Rendered above the navigation host content
 * on any screen whose route belongs to a sandboxed tool: a slim pill at the
 * top centre names the tool and jumps to the Developer Mode console. Hidden
 * on the dashboard (tiles carry the star), the console itself, and settings.
 */
@Composable
fun SandboxRouteBanner(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: return
    if (route == Screen.Dashboard.route || route == Screen.DeveloperMode.route) return
    val tool = routeToDevTool(route) ?: return
    if (!rememberSandboxActive(tool)) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        ExpressiveSurface(
            onClick = {
                try {
                    navController.navigate(Screen.DeveloperMode.route) { launchSingleTop = true }
                } catch (_: Exception) { }
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Sandbox · ${tool.title} · fixture data",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Console",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
