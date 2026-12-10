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

package com.frerox.toolz.data.whisper

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.launch

/**
 * Manages Whisper in-process push notifications.
 *
 * Posts a system notification when a new message arrives and the app is in the background.
 * Notifications are grouped by sender conversation (one notification per chat thread).
 */
@Singleton
class WhisperNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mutePrefs: WhisperMutePreferences,
    private val hiddenChatsStore: WhisperHiddenChatsStore,
    private val settingsRepository: com.frerox.toolz.data.settings.SettingsRepository,
) {
    companion object {
        const val CHANNEL_ID = "whisper_messages"
        // V2-FIX M-M?: dedicated low-importance channel for group summaries — silencing the
        // ambient summary must not mute per-message notifications (and vice versa).
        // Channel names/descriptions resolve from string resources at runtime so they
        // follow the device locale (see createChannel()).
        const val SUMMARY_CHANNEL_ID = "whisper_message_summary"
        const val SECONDARY_CHANNEL_ID = "whisper_secondary_accounts"
        private const val TAG = "WhisperNotifMgr"
        private const val GROUP_KEY = "com.frerox.toolz.WHISPER_MESSAGES"
        private const val REQUEST_CODE_BASE = 9000
        private const val SUMMARY_NOTIF_ID = 8999
        private const val FIRST_MESSAGE_NOTIF_ID = 1000
        // Keep this band small enough that REQUEST_CODE_BASE + id never approaches
        // Int.MAX_VALUE. V2-FIX M-H?: friend-request ids moved OUT of the old 2_100_000_000+
        // range into a dedicated band directly ABOVE this one — see FRIEND_REQUEST_* below.
        private const val LAST_MESSAGE_NOTIF_ID = 1_000_000

        /**
         * V2-FIX M-H?: dedicated ID band for friend-request notifications so they can never
         * collide with per-sender conversation ids ([FIRST_MESSAGE_NOTIF_ID],
         * [LAST_MESSAGE_NOTIF_ID)). Range: 2_000_000 .. 2_099_999 — disjoint from the
         * conversation band and from SUMMARY_NOTIF_ID.
         */
        private const val FRIEND_REQUEST_NOTIF_ID_BASE = 2_000_000
        private const val FRIEND_REQUEST_NOTIF_ID_SPAN = 100_000

        /**
         * Phase-2 groups: dedicated ID band for group invite + event notifications.
         * Range: 3_000_000 .. 3_099_999 — disjoint from every band above.
         */
        private const val GROUP_NOTIF_ID_BASE = 3_000_000
        private const val GROUP_NOTIF_ID_SPAN = 100_000

        /** Dedicated ID band for secondary connected accounts. */
        private const val SECONDARY_NOTIF_ID_BASE = 4_000_000
        private const val SECONDARY_NOTIF_ID_SPAN = 100_000
        private const val AMBIENT_BATCH_THRESHOLD = 3
    }

    private val notifManager = NotificationManagerCompat.from(context)
    // Master Whisper toggle (Settings → Notifications → Whisper, enabled by default).
    // Cached from DataStore so the synchronous show*() path never blocks.
    @Volatile private var whisperNotificationsEnabled = true
    private val managerScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())
    // Stable per-sender notification IDs: hashCode() collisions silently overwrote one
    // conversation's notification with another's. Allocation is persisted so IDs survive
    // process death and remain unique until the (practically unreachable) band exhausts.
    private val idPrefs = context.getSharedPreferences("whisper_notif_ids", Context.MODE_PRIVATE)
    private val notifiedPrefs = context.getSharedPreferences("whisper_notified_msg_ids", Context.MODE_PRIVATE)
    private val senderNotifIds = HashMap<String, Int>()
    private var nextMessageId = FIRST_MESSAGE_NOTIF_ID
    @Volatile private var isInForeground = false
    @Volatile var currentChatId: String? = null
    /** Active signed-in account id so notification taps can switch back to the right account. */
    @Volatile var activeAccountId: String? = null
    /** Poster whose Daily Up ring is on screen right now (viewer open). */
    @Volatile var currentDailyUpOwnerId: String? = null
    @Volatile var isViewingFriendRequests: Boolean = false
    // Dedupe: same messageId from FCM + realtime must not double-notify within TTL.
    private val recentlyNotifiedMessageIds = ConcurrentHashMap<String, Long>()
    private val lastBlankNotifyAt = ConcurrentHashMap<String, Long>()
    // Friend requests arrive through TWO lanes (FCM wake ping without a
    // friendship id + realtime Postgres row with one) and the realtime lane may
    // re-emit on reconnect/poll-seed. Dedupe by BOTH sender and friendship id
    // so either lane can suppress the other.
    private val recentlyNotifiedFriendRequests = ConcurrentHashMap<String, Long>()
    // Daily Up cards share the message id band and group key but are not
    // "new messages": the summary must not count them as message children, or
    // it lingers as "Whisper / New message" after the last message is gone.
    private val dailyUpNotifIds: MutableSet<Int> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val pendingAmbientByAccount = ConcurrentHashMap<String, MutableSet<String>>()
    private val NOTIF_DEDUPE_TTL_MS = 24 * 60 * 60_000L
    private val MAX_RECENT_NOTIF_IDS = 2_048
    private val FRIEND_REQUEST_DEDUPE_TTL_MS = 3 * 60_000L
    private val MAX_RECENT_FRIEND_REQUEST_KEYS = 256

    init {
        createChannel()
        observeAppLifecycle()
        managerScope.launch {
            try {
                // Whisper respects both its own toggle and the global master switch.
                kotlinx.coroutines.flow.combine(
                    settingsRepository.whisperNotificationsEnabled,
                    settingsRepository.notificationsEnabled
                ) { whisper, global -> whisper && global }.collect { enabled ->
                    whisperNotificationsEnabled = enabled
                    if (!enabled) {
                        // Clear any lingering Whisper notifications when disabled.
                        runCatching {
                            notifManager.activeNotifications
                                .filter { it.notification.group == GROUP_KEY || it.id == SUMMARY_NOTIF_ID }
                                .forEach { notifManager.cancel(it.id) }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        synchronized(senderNotifIds) {
            for ((key, value) in idPrefs.all) {
                if (key.startsWith("id_") && value is Int) {
                    senderNotifIds[key.removePrefix("id_")] = value
                    // Rebuild after a process restart so a persisted Daily Up
                    // card is not mistaken for a message child.
                    if (key.startsWith("id_dailyup:")) dailyUpNotifIds += value
                }
            }
            nextMessageId = idPrefs.getInt("next", FIRST_MESSAGE_NOTIF_ID)
            if (nextMessageId >= LAST_MESSAGE_NOTIF_ID) {
                // Band exhausted after ~1M senders — recycle cleanly.
                // M-9 FIX (reviewwhisper.md): dismiss OUR active notifications first so
                // stale IDs can never be cancelled/mismatched after the reset.
                runCatching {
                    notifManager.activeNotifications
                        .filter { it.notification.group == GROUP_KEY || it.id == SUMMARY_NOTIF_ID }
                        .forEach { notifManager.cancel(it.id) }
                }
                senderNotifIds.clear()
                dailyUpNotifIds.clear()
                nextMessageId = FIRST_MESSAGE_NOTIF_ID
            }
        }
        // Hydrate persisted notified-message IDs so app restarts / monitor reconnects
        // never re-fire ghost notifications for already-delivered messages.
        val nowMs = System.currentTimeMillis()
        val staleKeys = mutableListOf<String>()
        for ((key, value) in notifiedPrefs.all) {
            val ts = value as? Long ?: continue
            if (nowMs - ts <= NOTIF_DEDUPE_TTL_MS) {
                recentlyNotifiedMessageIds[key] = ts
            } else {
                staleKeys += key
            }
        }
        if (staleKeys.isNotEmpty()) {
            notifiedPrefs.edit().apply {
                staleKeys.forEach { remove(it) }
            }.apply()
        }
    }

    /**
     * Dismisses the shade card for one poster's Daily Up.
     *
     * AutoCancel only fires when the card itself is tapped. Opening the ring
     * from the hub or the stories bar leaves the card behind forever (it used
     * to sit there until the next post from that person replaced it), so the
     * viewer cancels it as soon as that poster's ring is on screen.
     */
    fun cancelDailyUpNotification(posterId: String) {
        if (posterId.isBlank()) return
        // Lookup only: cancelling a ring that never had a push must not burn a
        // sender-id slot (senderNotifId allocates on miss).
        val id = synchronized(senderNotifIds) { senderNotifIds["dailyup:$posterId"] } ?: return
        dailyUpNotifIds -= id
        runCatching { notifManager.cancel(id) }
        maybeCancelGroupSummary()
    }

    private fun createChannel() {
        val channelGroupId = "whisper_channel_group"
        notifManager.createNotificationChannelGroup(
            NotificationChannelGroup(channelGroupId, "Whisper")
        )
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.st_Whisper_Notification_ChannelName),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.st_Whisper_Notification_ChannelDesc)
            group = channelGroupId
            enableVibration(true)
        }
        notifManager.createNotificationChannel(channel)
        // V2-FIX M-M?: low-importance channel hosting ONLY the group summary notification.
        val summaryChannel = NotificationChannel(
            SUMMARY_CHANNEL_ID,
            context.getString(R.string.st_Whisper_Notification_ChannelSummaryName),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.st_Whisper_Notification_ChannelSummaryDesc)
            group = channelGroupId
        }
        notifManager.createNotificationChannel(summaryChannel)
        val secondaryChannel = NotificationChannel(
            SECONDARY_CHANNEL_ID,
            context.getString(R.string.st_Whisper_Secondary_ChannelName),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.st_Whisper_Secondary_ChannelDesc)
            group = channelGroupId
        }
        notifManager.createNotificationChannel(secondaryChannel)
    }

    private fun observeAppLifecycle() {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        mainHandler.post {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) { isInForeground = true }
                override fun onStop(owner: LifecycleOwner) { isInForeground = false }
            })
        }
    }

    /**
     * Shows a message notification for [senderId].
     * Suppressed if user is in that active chat, muted, hidden, read, or duplicate.
     */
    fun showMessageNotification(
        senderId: String,
        senderName: String,
        messageId: String? = null,
        isRead: Boolean = false,
    ) {
        // Master Whisper toggle (enabled by default) — hides all Whisper message pings.
        if (!whisperNotificationsEnabled) return
        // Never notify for read messages (ghost after mark-as-read).
        if (isRead) return
        // Dedupe same messageId from FCM + realtime within TTL.
        if (!messageId.isNullOrBlank() && !shouldNotifyForMessage(messageId)) return
        // Blank messageId bypassed dedup and double-posted via FCM + realtime.
        // Coalesce per-sender within a short window instead.
        if (messageId.isNullOrBlank()) {
            val now = System.currentTimeMillis()
            val last = lastBlankNotifyAt[senderId] ?: 0L
            if (now - last < 3000L) return
            lastBlankNotifyAt[senderId] = now
        }
        // Skip if muted or hidden (hidden chats should not ping).
        if (mutePrefs.isMuted(senderId)) {
            // V2-FIX M-M?: sender names/ids never appear in release logs (privacy).
            if (com.frerox.toolz.BuildConfig.DEBUG) {
                Log.d(TAG, "User $senderName ($senderId) is muted — skipping notification")
            }
            return
        }
        // Fix: hidden (delete-chat / archive) must NOT suppress notifications —
        // it caused asymmetric delivery: userA who had archived the chat never got
        // pinged when userB replied, while userB (not archived) did. Archived chats
        // still ping and the hub unhides on next loadConversationsInternal (toUnhide).
        // Keep isHidden check out of the notification path.

        // Skip notification if the app is in foreground AND the user is already in that specific chat
        if (isInForeground && currentChatId == senderId) {
            // V2-FIX M-M?: same release-log hygiene as above — no ids in release.
            if (com.frerox.toolz.BuildConfig.DEBUG) {
                Log.d(TAG, "User in chat with $senderName ($senderId) — skipping notification")
            }
            return
        }

        val notifId = senderNotifId(senderId)

        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_CHAT",
            identity = "chat:$senderId",
        ) {
            putExtra("otherUserId", senderId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + notifId,
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_Notif_NewMessage))
            // Never copy decrypted content to the lock screen or notification history.
            .setContentText(context.getString(R.string.st_Whisper_Notif_OpenToRead))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        // V2-FIX M-M?: the group summary posts on its own low-importance channel so it can
        // be silenced independently of the per-message notifications.
        val summaryNotification = NotificationCompat.Builder(context, SUMMARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_Notification_SummaryTitle))
            .setContentText(context.getString(R.string.st_Whisper_Notif_SummaryText))
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        try {
            notifManager.notify(notifId, notification)
            notifManager.notify(SUMMARY_NOTIF_ID, summaryNotification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error posting notification" + ": ${e.javaClass.simpleName}")
        }
    }

    /** Friend request notification — stable sender id avoids display-name collisions. V2-FIX M-H?: id lives in the dedicated FRIEND_REQUEST_* band, disjoint from conversation ids. */
    fun showFriendRequestNotification(
        fromId: String,
        fromName: String,
        friendshipId: String? = null,
    ) {
        if (!whisperNotificationsEnabled) return
        // Mark both lanes BEFORE the visibility early-return: a request seen live
        // on the friends surface must not be re-posted by a wake ping arriving a
        // moment later, once the user has navigated away.
        if (!shouldNotifyForFriendRequest(fromId, friendshipId)) return
        if (isInForeground && isViewingFriendRequests) return
        val notifId = friendRequestNotifId(fromId)
        // Tapping the notification opens MainActivity and surfaces the request list
        val intent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_FRIEND_REQUESTS",
            identity = "friend:$fromId",
        ) {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_friend_requests", true)
        }
        // Keep friend-request PendingIntent requestCode below BASE+1000 so it never collides
        // with per-sender message PendingIntents (which use BASE + senderNotifId >= BASE+1000).
        // Using notifId % 900 keeps it in 0..899 range.
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_Notif_FriendRequest))
            .setContentText(fromName)
            // Sender names and requests stay off the lock screen like message notifications.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error posting notification" + ": ${e.javaClass.simpleName}")
        }
    }

    /**
     * Account-deletion wipe: dismiss every Whisper notification, forget the
     * per-sender id allocation and drop both dedupe maps. A following account
     * must never inherit notification ids or suppression windows from the
     * deleted identity.
     */
    fun clearAllWhisperNotifications() {
        runCatching {
            notifManager.activeNotifications
                .filter { it.id == SUMMARY_NOTIF_ID || it.notification.group == GROUP_KEY }
                .forEach { notifManager.cancel(it.id) }
            notifManager.cancel(SUMMARY_NOTIF_ID)
        }
        recentlyNotifiedMessageIds.clear()
        lastBlankNotifyAt.clear()
        recentlyNotifiedFriendRequests.clear()
        dailyUpNotifIds.clear()
        synchronized(senderNotifIds) {
            senderNotifIds.clear()
            nextMessageId = FIRST_MESSAGE_NOTIF_ID
            idPrefs.edit().clear().apply()
        }
    }

    /** Dismiss notification when user opens chat */
    fun cancelMessageNotification(senderId: String) {
        notifManager.cancel(senderNotifId(senderId))
        // V2-FIX M-M?: drop the group summary once its last child is gone.
        maybeCancelGroupSummary()
    }

    /**
     * V2-FIX M-M?: the group summary used to outlive every child — a lone "Whisper / New
     * encrypted messages" notification stayed in the shade until tapped. After any
     * message-band child is cancelled, query the ACTIVE notification list and cancel the
     * summary when no child remains (friend requests and group events post in
     * their own bands, and Daily Up cards are tracked in [dailyUpNotifIds], so
     * none of them count as message children).
     */
    private fun maybeCancelGroupSummary() {
        try {
            val hasActiveChild = notifManager.activeNotifications.any { sbn ->
                sbn.id != SUMMARY_NOTIF_ID &&
                    sbn.id in FIRST_MESSAGE_NOTIF_ID until LAST_MESSAGE_NOTIF_ID &&
                    sbn.id !in dailyUpNotifIds &&
                    sbn.notification.group == GROUP_KEY
            }
            if (!hasActiveChild) notifManager.cancel(SUMMARY_NOTIF_ID)
        } catch (_: Exception) {
            // activeNotifications is best-effort (some OEM builds misbehave); worst case
            // the summary lingers until the next cancel pass.
        }
    }

    /** Dedupe same messageId from FCM + realtime within TTL (persisted across restarts). */
    private fun shouldNotifyForMessage(messageId: String): Boolean {
        if (messageId.isBlank()) return true
        val now = System.currentTimeMillis()
        val prev = recentlyNotifiedMessageIds.putIfAbsent(messageId, now)
        if (recentlyNotifiedMessageIds.size > MAX_RECENT_NOTIF_IDS) {
            val removedKeys = mutableListOf<String>()
            recentlyNotifiedMessageIds.entries.removeIf { (k, ts) ->
                val expired = now - ts > NOTIF_DEDUPE_TTL_MS
                if (expired) removedKeys += k
                expired
            }
            if (recentlyNotifiedMessageIds.size > MAX_RECENT_NOTIF_IDS) {
                val byAge = recentlyNotifiedMessageIds.entries.sortedBy { it.value }
                byAge.take(byAge.size / 3).forEach {
                    recentlyNotifiedMessageIds.remove(it.key)
                    removedKeys += it.key
                }
            }
            if (removedKeys.isNotEmpty()) {
                notifiedPrefs.edit().apply {
                    removedKeys.forEach { remove(it) }
                }.apply()
            }
        }
        if (prev == null) {
            notifiedPrefs.edit().putLong(messageId, now).apply()
            return true
        }
        if (now - prev <= NOTIF_DEDUPE_TTL_MS) return false
        recentlyNotifiedMessageIds[messageId] = now
        notifiedPrefs.edit().putLong(messageId, now).apply()
        return true
    }

    /**
     * Cross-lane friend-request dedupe. The FCM wake ping has no friendship id;
     * the realtime row does. Marking/checking BOTH keys means whichever lane
     * lands first suppresses the other, while a genuinely re-sent request after
     * the TTL still pings.
     */
    private fun shouldNotifyForFriendRequest(fromId: String, friendshipId: String?): Boolean =
        synchronized(recentlyNotifiedFriendRequests) {
            val now = System.currentTimeMillis()
            val keys = buildList {
                add("sender:$fromId")
                if (!friendshipId.isNullOrBlank()) add("friendship:$friendshipId")
            }
            val duplicate = keys.any { key ->
                val seenAt = recentlyNotifiedFriendRequests[key] ?: return@any false
                now - seenAt <= FRIEND_REQUEST_DEDUPE_TTL_MS
            }
            if (duplicate) return@synchronized false
            keys.forEach { recentlyNotifiedFriendRequests[it] = now }
            if (recentlyNotifiedFriendRequests.size > MAX_RECENT_FRIEND_REQUEST_KEYS) {
                recentlyNotifiedFriendRequests.entries.removeIf { (_, ts) ->
                    now - ts > FRIEND_REQUEST_DEDUPE_TTL_MS
                }
                if (recentlyNotifiedFriendRequests.size > MAX_RECENT_FRIEND_REQUEST_KEYS) {
                    recentlyNotifiedFriendRequests.entries
                        .sortedBy { it.value }
                        .take(recentlyNotifiedFriendRequests.size / 3)
                        .forEach { recentlyNotifiedFriendRequests.remove(it.key) }
                }
            }
            true
        }

    /**
     * Builds every Whisper notification Intent, with a unique `data` URI.
     *
     * PendingIntents are matched by (requestCode, [Intent.filterEquals]) — and
     * filterEquals deliberately IGNORES extras. Group event notifications share
     * the `com.frerox.toolz.OPEN_WHISPER_GROUP` action and use
     * `REQUEST_CODE_BASE + (notifId % 900)`, so two
     * events whose ids happened to be 900 apart were treated as the SAME
     * PendingIntent: FLAG_UPDATE_CURRENT then overwrote the extras and tapping the
     * older notification opened the wrong group. A unique data URI makes
     * filterEquals distinguish each notification. This cannot affect routing: the
     * Whisper custom actions are handled explicitly in MainActivity before/besides
     * resolveExternalNavigationRoute, which only inspects `data` for ACTION_VIEW.
     */
    private fun whisperNotificationIntent(
        action: String,
        identity: String,
        targetAccountId: String? = activeAccountId,
        configure: Intent.() -> Unit = {},
    ): Intent = Intent(context, MainActivity::class.java).apply {
        this.action = action
        data = android.net.Uri.Builder()
            .scheme("toolz-whisper")
            .authority("notification")
            .appendPath(action.substringAfterLast('.'))
            .appendPath(identity)
            .build()
        if (!targetAccountId.isNullOrBlank()) {
            putExtra("targetAccountId", targetAccountId)
        }
        configure()
    }

    /** Stable id for a friend-request notification inside its dedicated band. */
    private fun friendRequestNotifId(fromId: String): Int =
        FRIEND_REQUEST_NOTIF_ID_BASE + ((fromId.hashCode() and 0x7FFFFFFF) % FRIEND_REQUEST_NOTIF_ID_SPAN)

    /** Stable id for a group notification inside [GROUP_NOTIF_ID_BASE, +SPAN). */
    private fun groupNotifId(key: String): Int =
        GROUP_NOTIF_ID_BASE + ((key.hashCode() and 0x7FFFFFFF) % GROUP_NOTIF_ID_SPAN)

    /**
     * Phase-2 groups: persistent-invite ping. No mute check (the invitee is not
     * a member yet and cannot have muted the group); master toggle still applies.
     * Tapping opens the Whisper hub where the invite card lives.
     */
    fun showGroupInviteNotification(groupId: String, groupName: String, inviterName: String) {
        if (!whisperNotificationsEnabled) return
        if (!groupsEnabled()) return
        if (groupId.isBlank()) return
        val notifId = groupNotifId("invite:$groupId:$inviterName")
        val intent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_GROUP_INVITES",
            identity = "invite:$groupId:$inviterName",
        ) {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_Groups_InviteNotifTitle, inviterName))
            .setContentText(context.getString(R.string.st_Whisper_Groups_InviteNotifText, groupName))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error posting notification" + ": ${e.javaClass.simpleName}")
        }
    }

    /**
     * Retracts a withdrawn invite ping (cancel/decline/join consumed the row).
     * Same stable id as [showGroupInviteNotification]; silent when absent.
     */
    fun cancelGroupInviteNotification(groupId: String, inviterName: String) {
        if (!groupsEnabled()) return
        if (groupId.isBlank()) return
        runCatching { notifManager.cancel(groupNotifId("invite:$groupId:$inviterName")) }
    }

    /**
     * Daily Ups wake ping (content-free by server contract): poster ID + NAME
     * and story ID only. Dedupes per story (one ping per (story, friend)), so
     * a fetch-triggered re-fanout can never double-post. Muting a friend
     * silences their ups too (v1 semantic: one mute switch per person).
     */
    fun showDailyUpNotification(posterId: String, posterName: String, storyId: String) {
        if (!whisperNotificationsEnabled) return
        if (!WhisperDailyUpsConfig.ENABLED) return
        if (storyId.isBlank() || posterId.isBlank()) return
        if (!shouldNotifyForMessage(storyId)) return
        if (mutePrefs.isMuted(posterId)) return
        // Same-poster open-ring suppression, mirroring currentChatId for chats:
        // a push landing while the user is literally looking at that poster's
        // ring must not post a card they will immediately cancel.
        if (isInForeground && currentDailyUpOwnerId == posterId) return
        val notifId = senderNotifId("dailyup:$posterId")
        dailyUpNotifIds += notifId
        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_DAILY_UPS",
            identity = "dailyup:$posterId",
        ) {
            // Open THIS poster's ring, not the generic hub. The route validates
            // the id and falls back to the hub if the story expired meanwhile.
            putExtra("ownerId", posterId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_DailyUp_NotifTitle))
            .setContentText(context.getString(R.string.st_Whisper_DailyUp_NotifText, posterName))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error posting notification" + ": ${e.javaClass.simpleName}")
        }
    }

    /**
     * Phase-2 groups: join/leave/decline event ping for owners/admins/members.
     * Honors the per-group toggle (checked by the caller), the group mute, the
     * open-chat suppression, and FCM+realtime dedupe via [dedupeKey] (event id).
     * Tapping opens the group chat.
     */
    fun showGroupEventNotification(
        groupId: String,
        title: String,
        text: String,
        dedupeKey: String,
    ) {
        if (!whisperNotificationsEnabled) return
        if (!groupsEnabled()) return
        if (groupId.isBlank() || !shouldNotifyForMessage(dedupeKey)) return
        if (mutePrefs.isMuted("group:$groupId")) return
        if (isInForeground && currentChatId == "group:$groupId") return
        val notifId = groupNotifId("event:$groupId:$dedupeKey")
        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_GROUP",
            identity = "event:$groupId:$dedupeKey",
        ) {
            putExtra("groupId", groupId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif).setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR).setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(title)
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission not granted: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error posting notification" + ": ${e.javaClass.simpleName}")
        }
    }

    private fun senderNotifId(senderId: String): Int = synchronized(senderNotifIds) {
        senderNotifIds[senderId]?.let { return it }
        val id = nextMessageId++
        if (nextMessageId >= LAST_MESSAGE_NOTIF_ID) {
            // Practically unreachable; recycle the band rather than overflow into
            // the friend-request range or negative IDs (which crash notify()).
            idPrefs.edit().clear().apply()
            senderNotifIds.clear()
            nextMessageId = FIRST_MESSAGE_NOTIF_ID
        }
        idPrefs.edit().putInt("id_$senderId", id).putInt("next", nextMessageId).apply()
        senderNotifIds[senderId] = id
        id
    }

    /** Live notification when someone reacts to your Daily Up. */
    fun showDailyUpReactionNotification(
        storyId: String,
        reactorId: String,
        reactorName: String,
        emoji: String,
    ) {
        if (!whisperNotificationsEnabled || !WhisperDailyUpsConfig.ENABLED) return
        if (storyId.isBlank() || reactorId.isBlank()) return
        if (!shouldNotifyForMessage("du_react:$storyId:$reactorId:$emoji")) return
        if (mutePrefs.isMuted(reactorId)) return
        val notifId = senderNotifId("dailyup_react:$storyId:$reactorId")
        dailyUpNotifIds += notifId
        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_DAILY_UPS",
            identity = "dailyup_react:$storyId",
        ) {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif)
            .setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR)
            .setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_DailyUp_ReactNotifTitle))
            .setContentText(context.getString(R.string.st_Whisper_DailyUp_ReactNotifText, reactorName, emoji))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        }
    }

    /** Live notification when a friend request you sent is accepted. */
    fun showFriendAcceptedNotification(
        friendId: String,
        friendName: String,
        friendshipId: String,
    ) {
        if (!whisperNotificationsEnabled) return
        if (friendId.isBlank() || friendshipId.isBlank()) return
        if (!shouldNotifyForMessage("friend_accept:$friendshipId")) return
        val notifId = FRIEND_REQUEST_NOTIF_ID_BASE +
            (("accept:$friendshipId".hashCode() and 0x7FFFFFFF) % FRIEND_REQUEST_NOTIF_ID_SPAN)
        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_HUB",
            identity = "friend_accept:$friendId",
        ) {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif)
            .setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR)
            .setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_FriendAccepted_NotifTitle))
            .setContentText(context.getString(R.string.st_Whisper_FriendAccepted_NotifText, friendName))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        }
    }

    /**
     * Posts an important notification (message / friend request) for a connected
     * secondary account with lower priority and `"<DisplayName> : ..."` prefix.
     */
    fun showSecondaryImportantNotification(
        accountId: String,
        accountDisplayName: String,
        text: String,
        dedupeKey: String,
        action: String = "com.frerox.toolz.OPEN_WHISPER_HUB",
        configureIntent: Intent.() -> Unit = {},
    ) {
        if (!whisperNotificationsEnabled) return
        if (accountId.isBlank() || dedupeKey.isBlank()) return
        if (!shouldNotifyForMessage("sec:$accountId:$dedupeKey")) return
        val notifId = SECONDARY_NOTIF_ID_BASE +
            (("$accountId:$dedupeKey".hashCode() and 0x7FFFFFFF) % SECONDARY_NOTIF_ID_SPAN)
        val deepLinkIntent = whisperNotificationIntent(
            action = action,
            identity = "sec:$accountId:$dedupeKey",
            targetAccountId = accountId,
        ) {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            configureIntent()
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val formatted = context.getString(R.string.st_Whisper_Secondary_Prefix, accountDisplayName, text)
        val notification = NotificationCompat.Builder(context, SECONDARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif)
            .setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR)
            .setContentTitle(accountDisplayName)
            .setContentText(formatted)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        }
    }

    /**
     * Collects non-important notifications for a secondary account and posts a
     * single batched summary once at least [AMBIENT_BATCH_THRESHOLD] accumulate.
     */
    fun recordSecondaryAmbientNotification(
        accountId: String,
        accountDisplayName: String,
        dedupeKey: String,
    ) {
        if (!whisperNotificationsEnabled) return
        if (accountId.isBlank() || dedupeKey.isBlank()) return
        val bucket = pendingAmbientByAccount.computeIfAbsent(accountId) {
            java.util.concurrent.ConcurrentHashMap.newKeySet()
        }
        if (!bucket.add(dedupeKey)) return
        val count = bucket.size
        if (count < AMBIENT_BATCH_THRESHOLD) return
        val notifId = SECONDARY_NOTIF_ID_BASE +
            (("ambient:$accountId".hashCode() and 0x7FFFFFFF) % SECONDARY_NOTIF_ID_SPAN)
        val deepLinkIntent = whisperNotificationIntent(
            action = "com.frerox.toolz.OPEN_WHISPER_HUB",
            identity = "sec_ambient:$accountId",
            targetAccountId = accountId,
        ) {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BASE + (notifId % 900),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val summaryText = context.getString(
            R.string.st_Whisper_Secondary_PendingNotif,
            accountDisplayName,
            count,
        )
        val notification = NotificationCompat.Builder(context, SUMMARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif)
            .setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR)
            .setContentTitle(accountDisplayName)
            .setContentText(summaryText)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            notifManager.notify(notifId, notification)
            postWhisperGroupSummary()
        }
    }

    private fun postWhisperGroupSummary() {
        val summaryNotification = NotificationCompat.Builder(context, SUMMARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_whisper_notif)
            .setColor(com.frerox.toolz.util.NotificationHelper.ACCENT_COLOR)
            .setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(context))
            .setContentTitle(context.getString(R.string.st_Whisper_Notification_SummaryTitle))
            .setContentText(context.getString(R.string.st_Whisper_Notif_SummaryText))
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { notifManager.notify(SUMMARY_NOTIF_ID, summaryNotification) }
    }

    /** Clears collected secondary ambient notifications when switching to [accountId]. */
    fun clearSecondaryAccountNotifications(accountId: String) {
        if (accountId.isBlank()) return
        pendingAmbientByAccount.remove(accountId)
        val notifId = SECONDARY_NOTIF_ID_BASE +
            (("ambient:$accountId".hashCode() and 0x7FFFFFFF) % SECONDARY_NOTIF_ID_SPAN)
        runCatching { notifManager.cancel(notifId) }
    }
}
