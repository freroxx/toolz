/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.service

import android.app.Notification
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.frerox.toolz.data.ai.AiSettingsManager
import com.frerox.toolz.data.ai.MessageContent
import com.frerox.toolz.data.ai.OpenAiMessage
import com.frerox.toolz.data.ai.OpenAiRequest
import com.frerox.toolz.data.ai.OpenAiService
import com.frerox.toolz.data.notifications.NotificationEntry
import com.frerox.toolz.data.notifications.NotificationRepository
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import javax.inject.Inject

private const val TAG = "NotificationVaultService"

@AndroidEntryPoint
class NotificationVaultService : NotificationListenerService() {

    @Inject lateinit var repository: NotificationRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var aiSettingsManager: AiSettingsManager
    @Inject lateinit var openAiService: OpenAiService

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
        serviceScope.launch {
            syncActiveInternal()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        if (instanceRef?.get() === this) instanceRef = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        serviceScope.launch {
            processStatusBarNotification(sbn, isInitialSync = false)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key ?: return
        serviceScope.launch {
            runCatching { repository.markRemovedByKey(key) }
        }
    }

    private suspend fun syncActiveInternal(): Int {
        val enabled = runCatching { settingsRepository.notificationVaultEnabled.first() }.getOrDefault(true)
        if (!enabled) return 0
        val active = try {
            activeNotifications ?: emptyArray()
        } catch (e: Exception) {
            Log.w(TAG, "Could not read activeNotifications: ${e.message}")
            emptyArray()
        }
        var captured = 0
        for (sbn in active) {
            if (processStatusBarNotification(sbn, isInitialSync = true)) {
                captured++
            }
        }
        return captured
    }

    private suspend fun processStatusBarNotification(
        sbn: StatusBarNotification,
        isInitialSync: Boolean,
    ): Boolean {
        val vaultEnabled = runCatching { settingsRepository.notificationVaultEnabled.first() }.getOrDefault(true)
        if (!vaultEnabled) return false

        val packageName = sbn.packageName ?: return false
        if (packageName == this.packageName) return false

        val hiddenApps = runCatching { settingsRepository.hiddenNotificationApps.first() }.getOrDefault(emptySet())
        if (hiddenApps.contains(packageName)) return false

        val isSystemApp = try {
            val ai = packageManager.getApplicationInfo(packageName, 0)
            (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }

        if (isSystemApp &&
            !packageName.contains("messaging") &&
            !packageName.contains("phone") &&
            !packageName.contains("contacts") &&
            !packageName.contains("dialer")
        ) {
            if (packageName == "com.android.systemui" ||
                packageName == "android" ||
                packageName == "com.android.vending" ||
                packageName.contains("system", ignoreCase = true) ||
                packageName.contains("overlay", ignoreCase = true)
            ) {
                return false
            }
        }

        if (sbn.isOngoing &&
            !packageName.contains("music") &&
            !packageName.contains("player") &&
            !packageName.contains("spotify")
        ) {
            return false
        }

        val notification = sbn.notification ?: return false
        val extras = notification.extras ?: Bundle.EMPTY

        val sysCategory = notification.category
        if (sysCategory == Notification.CATEGORY_PROGRESS ||
            sysCategory == Notification.CATEGORY_SERVICE ||
            sysCategory == Notification.CATEGORY_SYSTEM ||
            sysCategory == Notification.CATEGORY_TRANSPORT ||
            sysCategory == Notification.CATEGORY_NAVIGATION
        ) {
            return false
        }

        val title = (extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG))
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && it != rawText }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }

        val messagingFallback = if (rawText.isNullOrBlank() && bigText.isNullOrBlank()) {
            extractMessagingText(extras)
        } else {
            null
        }

        val text = rawText?.takeIf { it.isNotEmpty() } ?: messagingFallback
        if (title.isNullOrBlank() && text.isNullOrBlank() && bigText.isNullOrBlank()) return false

        val dedupeWindow = if (isInitialSync) 24 * 60 * 60 * 1000L else 3_000L
        val recent = runCatching {
            repository.findRecentDuplicate(
                packageName = packageName,
                title = title,
                text = text ?: bigText,
                windowMs = dedupeWindow,
            )
        }.getOrNull()
        if (recent != null) return false

        val appName = try {
            val ai = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            packageName
        }

        val channelName = resolveChannelName(sbn)

        val userMappings = runCatching { settingsRepository.appCategoryMappings.first() }.getOrDefault(emptyMap())
        var category = userMappings[packageName]
        if (category == null) {
            val guess = guessCategory(packageName, sysCategory)
            if (guess != "General") {
                category = guess
                runCatching { settingsRepository.setAppCategoryMapping(packageName, category) }
            } else {
                category = categorizeWithAi(packageName, appName)
                runCatching { settingsRepository.setAppCategoryMapping(packageName, category) }
            }
        }

        val isSpam = checkSpam(title, bigText ?: text)

        val entry = NotificationEntry(
            packageName = packageName,
            appName = appName,
            title = title,
            text = text,
            timestamp = if (isInitialSync && sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis(),
            category = category,
            isSpam = isSpam,
            subText = subText,
            bigText = bigText,
            channelName = channelName,
            notificationKey = sbn.key,
        )
        repository.insert(entry)
        return true
    }

    private fun resolveChannelName(sbn: StatusBarNotification): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            val ranking = Ranking()
            if (currentRanking?.getRanking(sbn.key, ranking) == true) {
                ranking.channel?.name?.toString()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractMessagingText(extras: Bundle): String? {
        return try {
            val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
            val lastBundle = messages.lastOrNull() as? Bundle ?: return null
            val msgText = lastBundle.getCharSequence("text")?.toString()?.trim()
            val sender = lastBundle.getCharSequence("sender")?.toString()?.trim()
            when {
                !sender.isNullOrBlank() && !msgText.isNullOrBlank() -> "$sender: $msgText"
                !msgText.isNullOrBlank() -> msgText
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun categorizeWithAi(packageName: String, appName: String): String {
        val groqKey = runCatching { aiSettingsManager.resolveApiKey("Groq").value }.getOrDefault("")
        if (groqKey.isBlank()) return "General"

        val models = listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b")
        for (modelName in models) {
            try {
                val prompt = "Identify the most fitting category for the Android app '$appName' ($packageName). " +
                    "Return ONLY one word from this exact list: Social, Finance, Work, Shopping, Entertainment, Productivity, News, Tools, Travel, Education. " +
                    "If you are unsure or it doesn't fit, return 'General'."

                val request = OpenAiRequest(
                    model = modelName,
                    messages = listOf(
                        OpenAiMessage("system", MessageContent.Text("You are an expert at Android app categorization. You reply with exactly one word.")),
                        OpenAiMessage("user", MessageContent.Text(prompt)),
                    ),
                    maxTokens = 12,
                )

                val response = openAiService.getChatCompletion(
                    url = "https://api.groq.com/openai/v1/chat/completions",
                    authHeader = "Bearer $groqKey",
                    request = request,
                )

                val cat = response.choices.firstOrNull()?.message?.content?.trim()?.removeSuffix(".") ?: "General"
                val valid = listOf(
                    "Social", "Finance", "Work", "Shopping", "Entertainment",
                    "Productivity", "News", "Tools", "Travel", "Education", "General",
                )
                return valid.firstOrNull { it.equals(cat, ignoreCase = true) } ?: "General"
            } catch (e: Exception) {
                Log.w(TAG, "AI categorization failed with $modelName: ${e.message}")
            }
        }
        return "General"
    }

    private fun guessCategory(packageName: String, systemCategory: String?): String {
        val p = packageName.lowercase()
        return when {
            p.contains("whatsapp") || p.contains("telegram") || p.contains("messenger") ||
                p.contains("instagram") || p.contains("facebook") || p.contains("twitter") ||
                p.contains("snapchat") || p.contains("discord") || p.contains("viber") ||
                p.contains("skype") || p.contains("tiktok") || p.contains("threads") ||
                p.contains("signal") -> "Social"

            p.contains("bank") || p.contains("pay") || p.contains("wallet") ||
                p.contains("crypto") || p.contains("finance") || p.contains("revolut") ||
                p.contains("paypal") || p.contains("binance") || p.contains("trading") ||
                p.contains("coinbase") || p.contains("metamask") -> "Finance"

            p.contains("mail") || p.contains("slack") || p.contains("teams") ||
                p.contains("office") || p.contains("outlook") || p.contains("gmail") ||
                p.contains("trello") || p.contains("asana") || p.contains("zoom") ||
                p.contains("linkedin") || p.contains("jira") || p.contains("confluence") -> "Work"

            p.contains("amazon") || p.contains("shop") || p.contains("store") ||
                p.contains("ebay") || p.contains("aliexpress") -> "Shopping"

            systemCategory == Notification.CATEGORY_MESSAGE ||
                systemCategory == Notification.CATEGORY_SOCIAL -> "Social"
            systemCategory == Notification.CATEGORY_EMAIL -> "Work"
            else -> "General"
        }
    }

    private fun checkSpam(title: String?, text: String?): Boolean {
        val spamKeywords = listOf(
            "promo", "sale", "discount", "offer", "lottery",
            "prize", "win ", "free", "cashback", "advertisement",
        )
        val combinedText = ((title ?: "") + " " + (text ?: "")).lowercase()
        return spamKeywords.any { combinedText.contains(it) }
    }

    override fun onDestroy() {
        _isConnected.value = false
        if (instanceRef?.get() === this) instanceRef = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var instanceRef: WeakReference<NotificationVaultService>? = null

        suspend fun syncActiveNotifications(): Int {
            val service = instanceRef?.get() ?: return 0
            return runCatching { service.syncActiveInternal() }.getOrDefault(0)
        }

        fun dismissActiveNotification(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val service = instanceRef?.get() ?: return false
            return try {
                service.cancelNotification(key)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
