/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.catalog

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.dashboard.ToolCategory
import com.frerox.toolz.ui.screens.dashboard.ToolItem

/**
 * Single source of truth for the Toolz dashboard tool registry.
 * Consumed by [com.frerox.toolz.ui.screens.dashboard.DashboardViewModel] and
 * exported to `docs/web-manifest.json` for `toolz-website`.
 */
object DefaultToolCatalog {

    data class CategorySpec(
        val id: String,
        val category: ToolCategory,
    )

    val categories: List<CategorySpec> = listOf(
        CategorySpec(
            id = "smart-flow",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_SmartFlow,
                listOf(
                    ToolItem(R.string.st_Tool_AiAssistant, Icons.Rounded.AutoAwesome, Screen.AiAssistant.createRoute(), R.string.st_Tool_AiAssistant_Desc, Color(0xFF8E24AA), requiresNetwork = true, webSlug = "ai-assistant"),
                    ToolItem(R.string.st_Tool_Whisper, Icons.AutoMirrored.Rounded.Chat, Screen.Whisper.route, R.string.st_Tool_Whisper_Desc, Color(0xFF00B0FF), isBeta = true, requiresNetwork = true, webSlug = "whisper"),
                    ToolItem(R.string.st_Tool_Search, Icons.Rounded.Search, Screen.Search.homeRoute, R.string.st_Tool_Search_Desc, Color(0xFF3F51B5), requiresNetwork = true, webSlug = "search"),
                    ToolItem(R.string.st_Tool_FocusFlow, Icons.Rounded.Toll, Screen.FocusFlow.route, R.string.st_Tool_FocusFlow_Desc, Color(0xFF1976D2), webSlug = "focus-flow"),
                    ToolItem(R.string.st_Tool_TodoList, Icons.Rounded.TaskAlt, Screen.Todo.route, R.string.st_Tool_TodoList_Desc, Color(0xFF43A047), webSlug = "todo-list"),
                    ToolItem(R.string.st_Tool_Notepad, Icons.Rounded.Description, Screen.Notepad.route, R.string.st_Tool_Notepad_Desc, Color(0xFFFDD835), webSlug = "notepad"),
                ),
            ),
        ),
        CategorySpec(
            id = "time-agenda",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_Time,
                listOf(
                    ToolItem(R.string.st_Tool_Calendar, Icons.Rounded.CalendarMonth, Screen.Calendar.route, R.string.st_Tool_Calendar_Desc, Color(0xFF1E88E5), webSlug = "calendar"),
                    ToolItem(R.string.st_Tool_Timer, Icons.Rounded.Timer, Screen.Timer.route, R.string.st_Tool_Timer_Desc, Color(0xFF43A047), webSlug = "timer"),
                    ToolItem(R.string.st_Tool_Stopwatch, Icons.Rounded.History, Screen.Stopwatch.route, R.string.st_Tool_Stopwatch_Desc, Color(0xFFFB8C00), webSlug = "stopwatch"),
                    ToolItem(R.string.st_Tool_Pomodoro, Icons.Rounded.AvTimer, Screen.Pomodoro.route, R.string.st_Tool_Pomodoro_Desc, Color(0xFFFF5252), webSlug = "pomodoro"),
                    ToolItem(R.string.st_Tool_WorldClock, Icons.Rounded.Public, Screen.WorldClock.route, R.string.st_Tool_WorldClock_Desc, Color(0xFF3949AB), webSlug = "world-clock"),
                ),
            ),
        ),
        CategorySpec(
            id = "media-audio",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_Media,
                listOf(
                    ToolItem(R.string.st_Tool_MusicPlayer, Icons.Rounded.MusicNote, Screen.MusicPlayer.createRoute(0), R.string.st_Tool_MusicPlayer_Desc, Color(0xFFD81B60), webSlug = "music-player"),
                    ToolItem(R.string.st_Tool_MediaDownloader, Icons.Rounded.CloudDownload, Screen.MediaDownloader.homeRoute, R.string.st_Tool_MediaDownloader_Desc, Color(0xFF00ACC1), requiresNetwork = true, webSlug = "media-downloader"),
                    ToolItem(R.string.st_Tool_VoiceRecorder, Icons.Rounded.Mic, Screen.VoiceRecorder.route, R.string.st_Tool_VoiceRecorder_Desc, Color(0xFFE53935), webSlug = "voice-recorder"),
                    ToolItem(R.string.st_Tool_FileConverter, Icons.Rounded.Transform, Screen.FileConverter.createRoute(), R.string.st_Tool_FileConverter_Desc, Color(0xFFFB8C00), webSlug = "file-converter"),
                    ToolItem(R.string.st_Tool_SoundMeter, Icons.Rounded.GraphicEq, Screen.SoundMeter.route, R.string.st_Tool_SoundMeter_Desc, Color(0xFF00B0FF), webSlug = "sound-meter"),
                    ToolItem(R.string.st_Tool_BackgroundRemover, Icons.Rounded.Portrait, Screen.BackgroundRemover.createRoute(), R.string.st_Tool_BackgroundRemover_Desc, Color(0xFF673AB7), webSlug = "background-remover"),
                    ToolItem(R.string.st_Tool_LivingFrames, Icons.Rounded.Image, Screen.LivingWidgets.route, R.string.st_Tool_LivingFrames_Desc, Color(0xFFEC407A), webSlug = "living-frames"),
                ),
            ),
        ),
        CategorySpec(
            id = "utilities-math",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_Utilities,
                listOf(
                    ToolItem(R.string.st_Tool_Calculator, Icons.Rounded.Calculate, Screen.Calculator.route, R.string.st_Tool_Calculator_Desc, Color(0xFF00ACC1), webSlug = "calculator"),
                    ToolItem(R.string.st_Tool_UnitConverter, Icons.Rounded.SyncAlt, Screen.UnitConverter.route, R.string.st_Tool_UnitConverter_Desc, Color(0xFF3949AB), webSlug = "unit-converter"),
                    ToolItem(R.string.st_Tool_Encrypter, Icons.Rounded.EnhancedEncryption, Screen.SmartEncrypter.createRoute(), R.string.st_Tool_Encrypter_Desc, Color(0xFF2E7D32), webSlug = "smart-encrypter"),
                    ToolItem(R.string.st_Tool_EquationSolver, Icons.Rounded.Functions, Screen.EquationSolver.route, R.string.st_Tool_EquationSolver_Desc, Color(0xFF5E35B1), webSlug = "equation-solver"),
                    ToolItem(R.string.st_Tool_PdfReader, Icons.Rounded.PictureAsPdf, Screen.PdfReader.route, R.string.st_Tool_PdfReader_Desc, Color(0xFFE53935), webSlug = "pdf-reader"),
                    ToolItem(R.string.st_Tool_TipCalc, Icons.AutoMirrored.Rounded.ReceiptLong, Screen.TipCalculator.route, R.string.st_Tool_TipCalc_Desc, Color(0xFFD81B60), webSlug = "tip-calculator"),
                    ToolItem(R.string.st_Tool_Clipboard, Icons.Rounded.ContentPaste, Screen.Clipboard.route, R.string.st_Tool_Clipboard_Desc, Color(0xFF546E7A), webSlug = "clipboard"),
                    ToolItem(R.string.st_Tool_Ruler, Icons.Rounded.Straighten, Screen.Ruler.route, R.string.st_Tool_Ruler_Desc, Color(0xFF6D4C41), webSlug = "ruler"),
                    ToolItem(R.string.st_Tool_WebToApp, Icons.Rounded.Language, Screen.WebToApp.route, R.string.st_Tool_WebToApp_Desc, Color(0xFF2563EB), requiresNetwork = true, webSlug = "web-to-app"),
                ),
            ),
        ),
        CategorySpec(
            id = "sensors-vision",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_Sensors,
                listOf(
                    ToolItem(R.string.st_Tool_Scanner, Icons.Rounded.QrCodeScanner, Screen.Scanner.createRoute(), R.string.st_Tool_Scanner_Desc, Color(0xFF546E7A), webSlug = "scanner"),
                    ToolItem(R.string.st_Tool_QrGenerator, Icons.Rounded.QrCode, Screen.QrGenerator.route, R.string.st_Tool_QrGenerator_Desc, Color(0xFF26A69A), webSlug = "qr-generator"),
                    ToolItem(R.string.st_Tool_Flashlight, Icons.Rounded.FlashlightOn, Screen.Flashlight.route, R.string.st_Tool_Flashlight_Desc, Color(0xFFFFD600), webSlug = "flashlight"),
                    ToolItem(R.string.st_Tool_ScreenLight, Icons.Rounded.Laptop, Screen.ScreenLight.route, R.string.st_Tool_ScreenLight_Desc, Color(0xFF81D4FA), webSlug = "screen-light"),
                    ToolItem(R.string.st_Tool_Magnifier, Icons.Rounded.ZoomIn, Screen.Magnifier.route, R.string.st_Tool_Magnifier_Desc, Color(0xFF00ACC1), webSlug = "magnifier"),
                    ToolItem(R.string.st_Tool_Compass, Icons.Rounded.Explore, Screen.Compass.route, R.string.st_Tool_Compass_Desc, Color(0xFF00897B), webSlug = "compass"),
                    ToolItem(R.string.st_Tool_BubbleLevel, Icons.Rounded.Architecture, Screen.BubbleLevel.route, R.string.st_Tool_BubbleLevel_Desc, Color(0xFF7CB342), webSlug = "bubble-level"),
                    ToolItem(R.string.st_Tool_LightMeter, Icons.Rounded.LightMode, Screen.LightMeter.route, R.string.st_Tool_LightMeter_Desc, Color(0xFFFBC02D), webSlug = "light-meter"),
                    ToolItem(R.string.st_Tool_Speedometer, Icons.Rounded.Speed, Screen.Speedometer.route, R.string.st_Tool_Speedometer_Desc, Color(0xFF1976D2), webSlug = "speedometer"),
                    ToolItem(R.string.st_Tool_Altimeter, Icons.Rounded.Terrain, Screen.Altimeter.route, R.string.st_Tool_Altimeter_Desc, Color(0xFF795548), webSlug = "altimeter"),
                    ToolItem(R.string.st_Tool_ColorPicker, Icons.Rounded.Palette, Screen.ColorPicker.route, R.string.st_Tool_ColorPicker_Desc, Color(0xFF6200EA), webSlug = "color-picker"),
                ),
            ),
        ),
        CategorySpec(
            id = "system-health",
            category = ToolCategory(
                R.string.st_Dashboard_Cat_System,
                listOf(
                    ToolItem(R.string.st_Tool_PasswordVault, Icons.Rounded.Security, Screen.PasswordVault.route, R.string.st_Tool_PasswordVault_Desc, Color(0xFF2E7D32), webSlug = "password-vault"),
                    ToolItem(R.string.st_Tool_NetworkTweaks, Icons.Rounded.NetworkCheck, Screen.WifiTweaks.route, R.string.st_Tool_NetworkTweaks_Desc, Color(0xFF1976D2), webSlug = "network-tweaks"),
                    ToolItem(R.string.st_Tool_RandomGen, Icons.Rounded.Key, Screen.PasswordGenerator.route, R.string.st_Tool_RandomGen_Desc, Color(0xFF455A64), webSlug = "password-generator"),
                    ToolItem(R.string.st_Tool_DeviceInfo, Icons.Rounded.PhoneAndroid, Screen.DeviceInfo.route, R.string.st_Tool_DeviceInfo_Desc, Color(0xFF757575), webSlug = "device-info"),
                    ToolItem(R.string.st_Tool_BatteryInfo, Icons.Rounded.BatteryChargingFull, Screen.BatteryInfo.route, R.string.st_Tool_BatteryInfo_Desc, Color(0xFF2E7D32), webSlug = "battery-info"),
                    ToolItem(R.string.st_Tool_FileCleaner, Icons.Rounded.CleaningServices, Screen.FileCleaner.route, R.string.st_Tool_FileCleaner_Desc, Color(0xFFD81B60), webSlug = "file-cleaner"),
                    ToolItem(R.string.st_Tool_StepCounter, Icons.AutoMirrored.Rounded.DirectionsRun, Screen.StepCounter.route, R.string.st_Tool_StepCounter_Desc, Color(0xFF43A047), webSlug = "step-counter"),
                    ToolItem(R.string.st_Tool_NotificationVault, Icons.Rounded.VerifiedUser, Screen.NotificationVault.route, R.string.st_Tool_NotificationVault_Desc, Color(0xFF3949AB), webSlug = "notification-vault"),
                    ToolItem(R.string.st_Tool_BmiCalc, Icons.Rounded.MonitorWeight, Screen.BmiCalculator.route, R.string.st_Tool_BmiCalc_Desc, Color(0xFF00ACC1), webSlug = "bmi-calculator"),
                    ToolItem(R.string.st_Tool_PeriodicTable, Icons.Rounded.Science, Screen.PeriodicTable.route, R.string.st_Tool_PeriodicTable_Desc, Color(0xFF5E35B1), webSlug = "periodic-table"),
                    ToolItem(R.string.st_Tool_Caffeinate, Icons.Rounded.Coffee, Screen.Caffeinate.route, R.string.st_Tool_Caffeinate_Desc, Color(0xFF6F4E37), webSlug = "caffeinate"),
                    ToolItem(R.string.st_Tool_FlipCoin, Icons.Rounded.Casino, Screen.FlipCoin.route, R.string.st_Tool_FlipCoin_Desc, Color(0xFFFB8C00), webSlug = "flip-coin"),
                    ToolItem(R.string.st_Tool_PurgeShot, Icons.Rounded.DeleteSweep, Screen.PurgeShot.route, R.string.st_Tool_PurgeShot_Desc, Color(0xFFEF6C00), webSlug = "purge-shot"),
                ),
            ),
        ),
    )

    fun getDashboardCategories(): List<ToolCategory> = categories.map { it.category }
}
