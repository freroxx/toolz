/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import android.content.Context
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.R
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * App-scoped Whisper realtime monitor.
 *
 * Field reports showed notifications stopping as soon as the Whisper hub screen
 * left the composition: the inbox and friend realtime channels were owned by
 * [com.frerox.toolz.ui.screens.whisper.WhisperViewModel], so closing the screen
 * cancelled the only collectors. This singleton owns exactly ONE subscription
 * per lane for the whole process lifetime:
 *
 *  • inbox messages (`subscribeToIncomingMessages`) → notification + shared flow
 *    for the hub conversation list;
 *  • friendship updates (`subscribeToFriendUpdates`) → friend-request
 *    notification + shared flow for the friends/hub list.
 *
 * The monitor is idempotent (`start()` can be called from Application and from
 * any screen) and stops its collectors on sign-out or when the Whisper sandbox
 * is enabled. Both repository flows already contain REST fallbacks, so a dead
 * websocket no longer silences notifications.
 */
@Singleton
class WhisperNotificationMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authManager: WhisperAuthManager,
    private val repository: WhisperRepository,
    private val notificationManager: WhisperNotificationManager,
    private val mutePrefs: WhisperMutePreferences,
    private val accountStore: WhisperAccountStore,
    private val okHttpClient: OkHttpClient,
    private val gate: SpoofGate,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private companion object {
        const val TAG = "WhisperNotifMonitor"
        const val MAX_JITTER_MS = 1_000L
        const val LOG_EVERY_N_ATTEMPTS = 4
        const val SECONDARY_POLL_MS = 45_000L
    }

    private val _messageEvents = MutableSharedFlow<WhisperMessage>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val messageEvents: SharedFlow<WhisperMessage> = _messageEvents.asSharedFlow()

    private val _friendshipEvents = MutableSharedFlow<WhisperFriendship>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val friendshipEvents: SharedFlow<WhisperFriendship> = _friendshipEvents.asSharedFlow()

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Idempotent; safe to call from every process entry point. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        appScope.launch(start = CoroutineStart.UNDISPATCHED) { observeSession() }
    }

    private suspend fun observeSession() {
        var currentUserId: String? = null
        var collectors: Job? = null

        combine(
            authManager.isAuthenticated,
            gate.active(DevToolId.WHISPER),
        ) { authenticated, sandboxed ->
            // A sandboxed Whisper has no Supabase session by design; never start
            // realtime collectors against the fake fixture account.
            if (authenticated == true && !sandboxed) authManager.currentUserId else null
        }
            .distinctUntilChanged()
            .collect { userId ->
                if (userId == null) {
                    notificationManager.activeAccountId = null
                    collectors?.cancel()
                    collectors = null
                    currentUserId = null
                    return@collect
                }
                if (userId == currentUserId && collectors?.isActive == true) return@collect
                collectors?.cancel()
                currentUserId = userId
                collectors = appScope.launch { collectFor(userId) }
            }
    }

    private suspend fun collectFor(userId: String) = coroutineScope {
        notificationManager.activeAccountId = userId
        notificationManager.clearSecondaryAccountNotifications(userId)
        // Structured concurrency: cancelling the session job (sign-out / account
        // switch / sandbox) cancels ALL lanes; neither can outlive the other.
        launch { collectMessages(userId) }
        launch { collectFriendships(userId) }
        launch { collectDailyUps(userId) }
        launch { collectGroupMessages(userId) }
        launch { collectSecondaryAccounts(userId) }
    }

    private suspend fun collectMessages(userId: String) {
        collectWithReconnect(
            userId = userId,
            lane = "messages",
            source = { repository.subscribeToIncomingMessages(userId) },
        ) { msg ->
            // Shared flow first: the hub may only be refreshing its list.
            _messageEvents.tryEmit(msg)

            // Same suppression contract as before, now independent of any
            // screen: read/deleted/own rows never notify.
            if (msg.isRead || msg.isDeletedForEveryone) return@collectWithReconnect
            if (msg.senderId == userId) return@collectWithReconnect
            if (mutePrefs.isMuted(msg.senderId)) return@collectWithReconnect

            notificationManager.showMessageNotification(
                senderId = msg.senderId,
                // Notification text is intentionally content-free, so the
                // sender id is enough for the privacy-safe body.
                senderName = msg.senderId,
                messageId = msg.id,
                isRead = msg.isRead,
            )
        }
    }

    private suspend fun collectFriendships(userId: String) {
        collectWithReconnect(
            userId = userId,
            lane = "friendships",
            source = { repository.subscribeToFriendUpdates() },
        ) { friendship ->
            _friendshipEvents.tryEmit(friendship)

            val incomingPending =
                friendship.userB == userId && friendship.status == "pending"
            val outgoingAccepted =
                friendship.userA == userId && friendship.status == "accepted"
            if (!incomingPending && !outgoingAccepted) return@collectWithReconnect
            val otherId = if (incomingPending) friendship.userA else friendship.userB
            if (mutePrefs.isMuted(otherId)) return@collectWithReconnect

            // The notification manager dedupes per sender/friendship id, so
            // FCM + realtime (and poll seeds) can never double-post.
            val senderName = repository.getProfile(otherId)
                .getOrNull()
                ?.effectiveName
                ?: context.getString(R.string.st_Whisper_SomeoneDefault)

            if (incomingPending) {
                notificationManager.showFriendRequestNotification(
                    fromId = friendship.userA,
                    fromName = senderName,
                    friendshipId = friendship.id,
                )
            } else {
                notificationManager.showFriendAcceptedNotification(
                    friendId = friendship.userB,
                    friendName = senderName,
                    friendshipId = friendship.id,
                )
            }
        }
    }

    private suspend fun collectDailyUps(userId: String) {
        collectWithReconnect(
            userId = userId,
            lane = "dailyups",
            source = { repository.subscribeToDailyUpEvents(userId) },
        ) { event ->
            when (event) {
                is DailyUpRealtimeEvent.NewStory -> {
                    if (mutePrefs.isMuted(event.posterId)) return@collectWithReconnect
                    val posterName = repository.getProfile(event.posterId)
                        .getOrNull()
                        ?.effectiveName
                        ?: context.getString(R.string.st_Whisper_SomeoneDefault)
                    notificationManager.showDailyUpNotification(
                        posterId = event.posterId,
                        posterName = posterName,
                        storyId = event.storyId,
                    )
                }
                is DailyUpRealtimeEvent.Reaction -> {
                    if (mutePrefs.isMuted(event.reactorId)) return@collectWithReconnect
                    val reactorName = repository.getProfile(event.reactorId)
                        .getOrNull()
                        ?.effectiveName
                        ?: context.getString(R.string.st_Whisper_SomeoneDefault)
                    notificationManager.showDailyUpReactionNotification(
                        storyId = event.storyId,
                        reactorId = event.reactorId,
                        reactorName = reactorName,
                        emoji = event.emoji,
                    )
                }
                is DailyUpRealtimeEvent.StoryRemoved -> Unit
            }
        }
    }

    private suspend fun collectSecondaryAccounts(activeUserId: String) {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val anonKey = BuildConfig.SUPABASE_ANON_KEY
        if (baseUrl.isBlank() || anonKey.isBlank()) return

        // Track baseline story ids and notified secondary items per account so
        // already-notified items never fire repeated ghost notifications.
        val seenStoryBaseline = HashMap<String, MutableSet<String>>()
        val seededSecondaryAccounts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val notifiedSecondaryKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        while (currentCoroutineContext().isActive) {
            val secondaries = accountStore.accounts.value
                .filter { it.userId != activeUserId && !it.needsReauth }
            for (account in secondaries) {
                if (!currentCoroutineContext().isActive) break
                pollSecondaryAccount(
                    account = account,
                    baseUrl = baseUrl,
                    anonKey = anonKey,
                    seenStoryBaseline = seenStoryBaseline,
                    seededSecondaryAccounts = seededSecondaryAccounts,
                    notifiedSecondaryKeys = notifiedSecondaryKeys,
                )
            }
            delay(SECONDARY_POLL_MS)
        }
    }

    private suspend fun pollSecondaryAccount(
        account: WhisperAccountStore.SavedAccount,
        baseUrl: String,
        anonKey: String,
        seenStoryBaseline: MutableMap<String, MutableSet<String>>,
        seededSecondaryAccounts: MutableSet<String>,
        notifiedSecondaryKeys: MutableSet<String>,
    ) = withContext(Dispatchers.IO) {
        var currentSession = accountStore.loadSession(account.userId) ?: return@withContext
        var token = currentSession.accessToken

        suspend fun queryArray(pathAndQuery: String): JSONArray? {
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/$pathAndQuery")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $token")
                .build()
            val resp = runCatching { okHttpClient.newCall(req).execute() }.getOrNull() ?: return null
            resp.use { r ->
                if (r.code == 401 && currentSession.refreshToken.isNotBlank()) {
                    val refreshed = refreshSecondaryToken(baseUrl, anonKey, currentSession.refreshToken)
                    if (refreshed != null) {
                        token = refreshed.first
                        val nextSession = currentSession.copy(
                            accessToken = refreshed.first,
                            refreshToken = refreshed.second ?: currentSession.refreshToken,
                        )
                        currentSession = nextSession
                        accountStore.saveAccount(
                            userId = account.userId,
                            username = account.username,
                            displayName = account.displayName,
                            avatarUrl = account.avatarUrl,
                            isTokenAccount = account.isTokenAccount,
                            session = nextSession,
                            touchActiveTime = false,
                        )
                        val retry = Request.Builder()
                            .url("$baseUrl/rest/v1/$pathAndQuery")
                            .header("apikey", anonKey)
                            .header("Authorization", "Bearer $token")
                            .build()
                        return runCatching {
                            okHttpClient.newCall(retry).execute().use { rr ->
                                if (rr.isSuccessful) JSONArray(rr.body?.string().orEmpty()) else null
                            }
                        }.getOrNull()
                    }
                    return null
                }
                if (!r.isSuccessful) return null
                return runCatching { JSONArray(r.body?.string().orEmpty()) }.getOrNull()
            }
        }

        val displayName = account.effectiveName
        val isFirstPoll = seededSecondaryAccounts.add(account.userId)

        // 1. Important: unread incoming 1:1 messages
        val unreadMsgs = queryArray(
            "messages?receiver_id=eq.${account.userId}&is_read=eq.false&select=id,sender_id&order=created_at.desc&limit=10",
        )
        if (unreadMsgs != null) {
            for (i in 0 until unreadMsgs.length()) {
                val obj = unreadMsgs.optJSONObject(i) ?: continue
                val msgId = obj.optString("id")
                val senderId = obj.optString("sender_id")
                if (msgId.isNotBlank() && senderId != account.userId && notifiedSecondaryKeys.add("msg:${account.userId}:$msgId")) {
                    if (isFirstPoll) continue
                    notificationManager.showSecondaryImportantNotification(
                        accountId = account.userId,
                        accountDisplayName = displayName,
                        text = context.getString(R.string.st_Whisper_Notif_NewMessage),
                        dedupeKey = "msg:$msgId",
                        action = if (senderId.isNotBlank()) "com.frerox.toolz.OPEN_WHISPER_CHAT" else "com.frerox.toolz.OPEN_WHISPER_HUB",
                        configureIntent = {
                            if (senderId.isNotBlank()) putExtra("otherUserId", senderId)
                        },
                    )
                }
            }
        }

        // 2. Important: pending incoming friend requests
        val pendingFr = queryArray(
            "friends?user_b=eq.${account.userId}&status=eq.pending&select=id,user_a&limit=10",
        )
        if (pendingFr != null) {
            for (i in 0 until pendingFr.length()) {
                val obj = pendingFr.optJSONObject(i) ?: continue
                val frId = obj.optString("id")
                if (frId.isNotBlank() && notifiedSecondaryKeys.add("fr:${account.userId}:$frId")) {
                    if (isFirstPoll) continue
                    notificationManager.showSecondaryImportantNotification(
                        accountId = account.userId,
                        accountDisplayName = displayName,
                        text = context.getString(R.string.st_Whisper_FriendRequestReceived),
                        dedupeKey = "fr:$frId",
                    )
                }
            }
        }

        // 3. Ambient (batched): new Daily Ups addressed to this secondary account
        val stories = queryArray(
            "whisper_story_recipients?recipient_id=eq.${account.userId}&select=story_id&order=created_at.desc&limit=10",
        )
        if (stories != null) {
            val isFirstSeed = account.userId !in seenStoryBaseline
            val baseline = seenStoryBaseline.getOrPut(account.userId) { mutableSetOf() }
            for (i in 0 until stories.length()) {
                val storyId = stories.optJSONObject(i)?.optString("story_id").orEmpty()
                if (storyId.isNotBlank() && baseline.add(storyId) && !isFirstSeed) {
                    notificationManager.recordSecondaryAmbientNotification(
                        accountId = account.userId,
                        accountDisplayName = displayName,
                        dedupeKey = "story:$storyId",
                    )
                }
            }
        }
    }

    private fun refreshSecondaryToken(
        baseUrl: String,
        anonKey: String,
        refreshToken: String,
    ): Pair<String, String?>? = runCatching {
        val body = JSONObject().put("refresh_token", refreshToken).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url("$baseUrl/auth/v1/token?grant_type=refresh_token")
            .header("apikey", anonKey)
            .post(body)
            .build()
        okHttpClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@runCatching null
            val obj = JSONObject(r.body?.string().orEmpty())
            val access = obj.optString("access_token")
            val refresh = obj.optString("refresh_token").takeIf { it.isNotBlank() }
            if (access.isNotBlank()) access to refresh else null
        }
    }.getOrNull()

    private suspend fun collectGroupMessages(userId: String) {
        if (!WhisperGroupsConfig.ENABLED) return
        collectWithReconnect(
            userId = userId,
            lane = "group_messages",
            source = { repository.subscribeToGroupMessageNotifications(userId) },
        ) { evt ->
            if (evt.senderId == userId || mutePrefs.isMuted(evt.senderId)) return@collectWithReconnect
            val groupName = repository.groupDao.group(evt.groupId)?.name
                ?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.st_Whisper_Groups_Title)
            notificationManager.showGroupEventNotification(
                groupId = evt.groupId,
                title = groupName,
                text = context.getString(R.string.st_Whisper_Notif_NewMessage),
                dedupeKey = "gmsg:${evt.messageId}",
            )
        }
    }

    /**
     * Reconnects ONE lane with exponential backoff. The previous `.retry` operator
     * retried forever every 3 s and, worse, an exception escaping this lane
     * cancelled its sibling via structured concurrency. Catching inside the lane
     * keeps the friend-request lane alive when the message socket is unhealthy
     * (and vice versa).
     */
    private suspend fun <T> collectWithReconnect(
        userId: String,
        lane: String,
        source: () -> Flow<T>,
        onItem: suspend (T) -> Unit,
    ) {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            try {
                source().collect { item ->
                    // A delivered item proves the lane is healthy: restart the
                    // backoff so the next transient drop retries immediately.
                    attempt = 0
                    onItem(item)
                }
                // A clean completion is unusual (realtime flows stay open); treat
                // it like a drop and reconnect with backoff.
                if (!stillCurrent(userId, null)) return
            } catch (c: CancellationException) {
                throw c
            } catch (cause: Throwable) {
                if (!stillCurrent(userId, cause)) return
            }

            val jitter = Random.nextLong(0L, MAX_JITTER_MS)
            val retryInMs = WhisperRealtimeBackoff.delayMs(attempt, jitter)
            if (attempt == 0 || attempt % LOG_EVERY_N_ATTEMPTS == 0) {
                android.util.Log.w(
                    TAG,
                    "Realtime lane '$lane' dropped — reconnecting in ${retryInMs}ms (attempt ${attempt + 1})",
                )
            }
            attempt++
            delay(retryInMs)
        }
    }

    private fun stillCurrent(userId: String, cause: Throwable?): Boolean =
        authManager.currentUserId == userId &&
            !gate.sandboxed(DevToolId.WHISPER) &&
            cause?.let {
                !WhisperErrorMapper.isSessionExpired(it) &&
                    !(it is io.github.jan.supabase.exceptions.RestException &&
                        it.statusCode in 401..403)
            } != false
}
