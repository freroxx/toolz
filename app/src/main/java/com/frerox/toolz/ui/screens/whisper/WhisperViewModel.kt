/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0
 */
package com.frerox.toolz.ui.screens.whisper

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.R
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.whisper.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WhisperViewModel @Inject constructor(
    // V6-R2 (review): app context lets notification/error fallbacks localize instead of
    // leaking hardcoded English ("Someone", "Profile not loaded", …).
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val repository: WhisperRepository,
    private val authManager: WhisperAuthManager,
    private val notificationManager: WhisperNotificationManager,
    // App-scoped realtime/notification owner. The hub only observes its flows;
    // it never owns the inbox/friend subscribers itself (closing the screen
    // must not silence notifications).
    private val notificationMonitor: WhisperNotificationMonitor,
    private val mutePrefs: WhisperMutePreferences,
    private val hiddenChatsStore: WhisperHiddenChatsStore,
    private val settingsRepository: SettingsRepository,
    private val crypto: WhisperCrypto,
    private val outgoingQueue: WhisperOutgoingQueue,
    private val aubupManager: WhisperAubupManager,
    private val prekeyManager: com.frerox.toolz.data.whisper.WhisperPrekeyManager,
    private val keyRotationStore: WhisperKeyRotationStore,
    // Persisted delete-undo rows are ciphertext from THIS account only; leaving
    // them across sign-out lets the next account resume a countdown it never
    // started.
    private val undoBufferStore: WhisperUndoBufferStore,
    private val offlineManager: com.frerox.toolz.util.OfflineManager,
    private val pushTokenStore: com.frerox.toolz.push.WhisperPushTargetStore,
    private val pushRegistrar: com.frerox.toolz.push.WhisperPushRegistrar,
    // Multi-device registry (owner-only server table + RPCs).
    private val deviceManager: com.frerox.toolz.data.whisper.WhisperDeviceManager,
    // Cross-device history transfer (replays archives restored while signed out).
    private val historyArchive: com.frerox.toolz.data.whisper.WhisperHistoryArchive,
    // Multi-account quick-switcher (Keystore-wrapped Supabase sessions, max 5).
    private val accountStore: com.frerox.toolz.data.whisper.WhisperAccountStore,
    // DEV-SPOOF: gates auto-auth + full local fixture mode for Whisper.
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {
    private var profileSearchJob: Job? = null

    // Round-3: skeleton from the first frame — isLoading=false initial let the
    // "no chats" empty state flash before loadAll set it true.
    private val _uiState = MutableStateFlow(WhisperUiState(isLoading = true))

    /** Cheap synchronous check used by sandbox guards below. */
    val whisperSandboxActive: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)

    /** DEV-SPOOF: honest sandbox refusal (the hub renders fixtures, so this
     *  note rides the real state and simply never reaches the network). */
    private fun sandboxNotice() {
        _uiState.update {
            it.copy(infoMessage = UiText.DynamicString("Sandbox active — nothing real is touched."))
        }
    }

    // Whether the real Supabase-bound session machinery is running right now.
    private var realSessionLive = false

    /**
     * DEV-SPOOF: sandboxed Whisper is auto-authenticated as a RAM fixture — no
     * login, no accounts, no Supabase. Flipping the sandbox off restores the
     * real auth stream untouched.
     */
    val isAuthenticated: StateFlow<Boolean?> = combine(
        authManager.isAuthenticated,
        gate.active(com.frerox.toolz.data.developer.DevToolId.WHISPER),
    ) { auth, spoofed -> spoofed || (auth == true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** DEV-SPOOF: sandboxed → the whole hub renders from FakeWhisperSandbox. */
    val uiState: StateFlow<WhisperUiState> = combine(
        _uiState.asStateFlow(),
        gate.active(com.frerox.toolz.data.developer.DevToolId.WHISPER),
    ) { s, spoofed ->
        if (spoofed) {
            com.frerox.toolz.data.developer.FakeWhisperSandbox.hubState()
        } else {
            s
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WhisperUiState(isLoading = true))

    val betaWarningShown: StateFlow<Boolean?> = settingsRepository.whisperBetaWarningShown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val onboardingShown: StateFlow<Boolean?> = settingsRepository.whisperOnboardingShown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val savedAccounts: StateFlow<List<com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount>> =
        accountStore.accounts

    private val _switchingAccountId = MutableStateFlow<String?>(null)
    val switchingAccountId: StateFlow<String?> = _switchingAccountId.asStateFlow()

    val screenshotBypassEnabled: StateFlow<Boolean> = settingsRepository.whisperScreenshotBypass
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setScreenshotBypass(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setWhisperScreenshotBypass(enabled)
        }
    }

    fun markBetaWarningAsShown() {
        viewModelScope.launch {
            settingsRepository.setWhisperBetaWarningShown(true)
        }
    }

    private var onboardingInFlight = false
    fun markOnboardingAsShown(onDone: (() -> Unit)? = null) {
        // Guard against two rapid taps double-invoking onDone (e.g. switching tabs twice).
        if (onboardingInFlight) return
        onboardingInFlight = true
        viewModelScope.launch {
            try {
                settingsRepository.setWhisperOnboardingShown(true)
                onDone?.invoke()
            } finally {
                onboardingInFlight = false
            }
        }
    }

    private val _pickPhotoTrigger = MutableStateFlow(0)
    val pickPhotoTrigger: StateFlow<Int> = _pickPhotoTrigger.asStateFlow()

    fun triggerPickPhoto() {
        _pickPhotoTrigger.value += 1
    }

    // V2-FIX M-H1: one-shot consumption — after the screen launches the picker it resets
    // the trigger so a collection restart (tab re-entry, process recreation) can never
    // re-fire the last value and silently relaunch the photo picker.
    fun consumePickPhotoTrigger() {
        _pickPhotoTrigger.value = 0
    }

    private var messagesJob: Job? = null
    private var friendsJob: Job? = null
    private var muteJob: Job? = null
    private var hiddenJob: Job? = null
    private var heartbeatJob: Job? = null
    private var droppedCollectorJob: Job? = null
    private var convInvalidationJob: Job? = null

    // Ids already surfaced to the user after their outbox entry was permanently dropped.
    private val droppedNotifiedClientIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        // Safety net for process entry points that do not construct the hub
        // (tests, deep links); start() is idempotent.
        notificationMonitor.start()
        observeMutes()
        observeHiddenChats()
        startDroppedCollector()

        // Keep the active account's stored refresh/access tokens in sync whenever
        // supabase-kt auto-refreshes in the background so switching out & back never
        // hits an already-rotated refresh token.
        viewModelScope.launch {
            authManager.sessionStatus.collect { status ->
                if (_switchingAccountId.value != null || whisperSandboxActive) return@collect
                val session = (status as? io.github.jan.supabase.auth.status.SessionStatus.Authenticated)?.session
                    ?: return@collect
                val uid = session.user?.id ?: return@collect
                val existing = accountStore.accounts.value.firstOrNull { it.userId == uid } ?: return@collect
                accountStore.saveAccount(
                    userId = uid,
                    username = existing.username,
                    displayName = existing.displayName,
                    avatarUrl = existing.avatarUrl,
                    isTokenAccount = existing.isTokenAccount,
                    session = session,
                    touchActiveTime = false,
                )
            }
        }

        viewModelScope.launch {
            isAuthenticated.collect { auth ->
                // DEV-SPOOF: sandboxed → fixture session only. Never start the real
                // Supabase machinery (tombstones, prekeys, rpcs, heartbeat, presence);
                // if it was already running, tear it down on entering the sandbox.
                if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)) {
                    if (realSessionLive) {
                        realSessionLive = false
                        messagesJob?.cancel()
                        friendsJob?.cancel()
                        convInvalidationJob?.cancel()
                        loadAllJob?.cancel()
                        stopHeartbeat()
                        _uiState.update { WhisperUiState() }
                        android.util.Log.w(
                            "DevSpoof",
                            "Whisper sandbox active — real session suspended, fake local account on",
                        )
                    }
                    return@collect
                }
                realSessionLive = true
                if (auth == true) {
                    // Hydrate local tombstones from server so reinstall / new device never resurrects deletes.
                    launch { runCatching { repository.pullRemoteTombstones() }
                // PHASE 2 (roadmap §2.3): keep our signed prekey bundle published.
                viewModelScope.launch { prekeyManager.ensurePublished(authManager.currentUserId ?: return@launch) } }
                // V6-R4 FIX (#2): proactive identity-key self-heal at startup — if the
                // published profiles.public_key ever drifts from THIS device's key
                // (reinstall, interrupted rotation), republish immediately so partners'
                // messages open out of the box instead of triggering the rotate+verify
                // dance. Idempotent; no-op when already in sync.
                // V6-R6 (#4): ordering guarantee — runs AFTER getMyProfile() completes
                // (not a blind timer), so the divergence heal and this republish can't
                // race; a failed profile-load heal is retried here.
                // Startup republish chains off loadAll's profile fetch (below) —
                // this was a second racing getMyProfile launch duplicating it.
                    loadAll()
                    subscribeToMessages()
                    subscribeToFriends()
                    startHeartbeat()
                    // Register this install and load the account's device list.
                    // Best-effort: an undeployed/older backend must not block chat.
                    viewModelScope.launch {
                        runCatching { deviceManager.register() }
                            .onFailure { WhisperErrorMapper.log(it, "deviceRegister") }
                        refreshDevices()
                    }
                    // Device-switch recovery: replay a history archive that was
                    // restored while signed out. Runs after the session exists so
                    // entries are re-sealed for THIS install and account.
                    viewModelScope.launch {
                        runCatching { historyArchive.importPending() }
                            .onSuccess { count ->
                                if (count > 0) loadAll(isRefresh = true)
                            }
                            .onFailure { WhisperErrorMapper.log(it, "historyImportPending") }
                    }
                    observeProcessLifecycleForPresence() // V6-R6: instant presence
                    // Fix: asymmetric push — a target parked before login was only
                    // uploaded on next cold start (MainActivity). If userA signed in
                    // without restarting, B got pushes but A didn't. Re-register the
                    // UnifiedPush endpoint and flush the parked target now.
                    viewModelScope.launch {
                        runCatching { pushRegistrar.ensureRegistered() }
                        runCatching { pushTokenStore.retryPendingIfAny() }
                    }
                    // Fix: badge stuck after read — hub cache was 30s and poll backoff
                    // delayed read-flip. Repository now emits on every
                    // invalidateConversationsCache() (mark-read, delete, send) so hub
                    // reloads instantly without waiting for next message/poll.
                    convInvalidationJob?.cancel()
                    convInvalidationJob = viewModelScope.launch {
                        repository.conversationsInvalidated.collect {
                            loadConversationsInternal(forceRefresh = true)
                        }
                    }
                    // V2-FIX L-?: restart the dropped-entry collector — signOut cancels it.
                    startDroppedCollector()
                } else if (auth == false) {
                    // Tear down every subscription and cached account state so a dead
                    // session never keeps retrying against the network.
                    messagesJob?.cancel()
                    friendsJob?.cancel()
                    convInvalidationJob?.cancel()
                    loadAllJob?.cancel()
                    stopHeartbeat()
                    // Clear account-scoped local state so next login doesn't see previous user's hidden chats/mutes.
                    hiddenChatsStore.clearAll()
                    // V2-FIX (reviewwhisper.md): resolved review question at this site — mutes are wiped
                    // GLOBALLY on sign-out, NOT scoped per account. Decision: WhisperMutePreferences is a
                    // single-account SharedPreferences store (no account-keyed prefix support), so per-
                    // account scoping would require a storage migration; the global wipe is the simplest
                    // correct guard against cross-account mute leakage between logins.
                    runCatching { mutePrefs.clearAll() }
                    runCatching { keyRotationStore.clear() }
                    runCatching { pushTokenStore.clear() }
                    droppedNotifiedClientIds.clear()
                    _uiState.update { WhisperUiState() }
                }
            }
        }
    }

    // Surfacing dropped outbox entries: if the delivery scheduler permanently gives
    // up on a queued message, the user must know it never arrived.
    // V2-FIX L-?: extracted so signOut can cancel the collector (it restarts on re-auth).
    private fun startDroppedCollector() {
        droppedCollectorJob?.cancel()
        droppedCollectorJob = viewModelScope.launch {
            outgoingQueue.droppedClientIds.collect { dropped ->
                // One notice per clientId; later duplicates are ignored. V2-FIX L-?: burst
                // drops are AGGREGATED into a single notice with the count instead of
                // stacking N identical toasts (the toast queue caps at 5 anyway).
                val fresh = dropped.filter { droppedNotifiedClientIds.add(it) }
                if (fresh.isEmpty()) return@collect
                _uiState.update { state ->
                    if (fresh.size == 1) {
                        state.copy(error = UiText.StringResource(R.string.st_Whisper_Error_MessageFailed))
                    } else {
                        // Aggregated notice with the count formatted via context.getString at
                        // display time (toast hosts resolve UiText through asString(context)).
                        state.copy(error = UiText.StringResource(R.string.st_Whisper_Error_MessagesRemoved, fresh.size))
                    }
                }
            }
        }
    }

    // M-11 FIX (reviewwhisper.md): realtime message events used to trigger a
    // conversations RPC per event. A trailing 1.5s debounce collapses bursts into a
    // single refresh while keeping the list feeling live.
    private var convoRefreshJob: Job? = null
    private fun scheduleConversationRefresh(forceRefresh: Boolean) {
        convoRefreshJob?.cancel()
        convoRefreshJob = viewModelScope.launch {
            delay(1_500)
            loadConversationsInternal(forceRefresh = forceRefresh)
        }
    }

    // V6-R6 (#presence): INSTANT online/offline transitions.
    //  ON_START → last_seen=now   (partners see "online" within one realtime tick)
    //  ON_STOP  → last_seen=now-3min (beyond the 120s window ⇒ instantly offline,
    //             rendered as "online Xm ago") — no schema change required.
    private var presenceLifecycleObserver: androidx.lifecycle.LifecycleEventObserver? = null

    private fun observeProcessLifecycleForPresence() {
        if (presenceLifecycleObserver != null) return
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START ->
                    viewModelScope.launch {
                        if (!whisperSandboxActive) runCatching { repository.updateLastSeen() }
                    }
                androidx.lifecycle.Lifecycle.Event.ON_STOP ->
                    viewModelScope.launch {
                        if (!whisperSandboxActive) runCatching { repository.goOfflineInstantly() }
                    }
                else -> {}
            }
        }
        presenceLifecycleObserver = observer
        ProcessLifecycleOwner.get().lifecycle.addObserver(observer)
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (true) {
                try {
                    if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        repository.updateLastSeen()
                        // Keep the device registry fresh. A false result means the
                        // row was removed/revoked, so re-register once.
                        deviceManager.heartbeat()
                            .onSuccess { alive -> if (!alive) deviceManager.register() }
                            .onFailure { WhisperErrorMapper.log(it, "deviceHeartbeat") }
                        // V6-R6: automatic 30-day identity rotation REMOVED here — the
                        // identity keypair is the history-decryption key; rotating it
                        // bricked all prior messages and forced the rotate+verify dance.
                        // FS comes from the Double Ratchet's per-message keys.
                        // V6-R6 (#2): heartbeat convergence — retries republish every
                        // 5 min if the startup attempt failed. Idempotent when in sync.
                        runCatching { repository.republishLocalKeyIfStale() }
                            .onFailure { WhisperErrorMapper.log(it, "heartbeatRepublish") }
                        // FIX-5: prekey publish retry + self-verify (targets persistent publishFail).
                        runCatching { repository.runPrekeyHealthCheck() }
                            .onFailure { WhisperErrorMapper.log(it, "heartbeatPrekey") }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    if (WhisperErrorMapper.isSessionExpired(e) || (e is io.github.jan.supabase.exceptions.RestException && e.statusCode in 401..403)) {
                        // Stop retrying on dead session
                        break
                    }
                    android.util.Log.w("WhisperVM", "heartbeat failed: ${e.message}")
                }
                // V6-R6 (#presence): 60s keepalive — presence reads as "online Xm ago"
                // with minute granularity; instant transitions are handled by the
                // lifecycle observer below, this only maintains freshness.
                delay(60_000)
            }
        }
    }

    // V6-R6: maybeAutoRotateKey() and its isOnline() helper were removed together with
    // the automatic-rotation trigger in startHeartbeat() — dead code that could be
    // accidentally re-invoked has no place in a security-critical path.

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun handleError(err: Throwable, context: String) {
        // Cancellation (e.g. a debounce cancelling the previous search job, or the VM
        // being cleared) is not an error — never surface it as a toast.
        if (err is kotlinx.coroutines.CancellationException) return
        val mapped = WhisperErrorMapper.map(err, context)
        if (WhisperErrorMapper.isSessionExpired(err)) {
            viewModelScope.launch {
                authManager.signOut()
            }
        } else {
            _uiState.update { it.copy(error = mapped) }
        }
    }

    private fun observeMutes() {
        muteJob = viewModelScope.launch {
            mutePrefs.mutedUsers.collect { mutedSet ->
                _uiState.update { state ->
                    val updatedConvos = state.conversations.map { convo ->
                        convo.copy(isMuted = convo.otherUser.id in mutedSet)
                    }
                    state.copy(mutedUserIds = mutedSet, conversations = updatedConvos)
                }
            }
        }
    }

    private var loadAllJob: Job? = null

    fun loadAll(isRefresh: Boolean = false, force: Boolean = false) {
        // DEV-SPOOF: sandboxed → fixtures only, no profile RPCs / conversation hubs.
        if (whisperSandboxActive) return
        // Guard against overlapping loads (e.g. refresh + auth-state re-entry)
        // Refresh or explicit account switch must not be dropped if a previous load is still active.
        if (loadAllJob?.isActive == true) {
            if (!isRefresh && !force) return
            loadAllJob?.cancel()
        }
        loadAllJob = viewModelScope.launch {
            try {
                if (isRefresh) _uiState.update { it.copy(isRefreshing = true) }
                else _uiState.update { it.copy(isLoading = true) }

                coroutineScope {
                    val profileDeferred = async(Dispatchers.IO) {
                        val profileResult = repository.getMyProfile(forceRefresh = isRefresh)
                        profileResult
                            .onSuccess { profile ->
                                _uiState.update { it.copy(currentProfile = profile) }
                                snapshotActiveAccount(profile)
                            }
                            .onFailure { err -> handleError(err, "getMyProfile") }
                        // Startup republish chained off THIS read (ordering guarantee
                        // preserved; the old duplicated launch raced this fetch).
                        if (profileResult.isSuccess) {
                            viewModelScope.launch {
                                runCatching { repository.republishLocalKeyIfStale() }
                                    .onFailure { WhisperErrorMapper.log(it, "startupRepublish") }
                            }
                        }
                        profileResult
                    }
                    val convosDeferred = async { loadConversationsInternal(forceRefresh = isRefresh) }
                    val friendsDeferred = async { loadFriendsInternal() }
                    val recommendedDeferred = async { loadRecommendationsInternal() }

                    profileDeferred.await()
                    convosDeferred.await()
                    friendsDeferred.await()
                    // Recommendations/discover are off the first-paint path: clear
                    // loading now; the await finishes in the background (Discover
                    // has its own skeleton gate).
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                    recommendedDeferred.await()
                }
            } finally {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            }
        }
    }

    val isAnonymousTokenUser: Boolean
        get() = authManager.isAnonymousTokenUser

    private suspend fun loadConversationsInternal(forceRefresh: Boolean = false) {
        if (whisperSandboxActive) return
        repository.getConversations(forceRefresh = forceRefresh)
            .onSuccess { convos ->
                val muted = mutePrefs.mutedUsers.value
                val mapped = convos.map { it.copy(isMuted = it.otherUser.id in muted) }
                // V2-FIX L-?: compute the unhide list OUTSIDE the _uiState.update lambda —
                // MutableStateFlow.update may re-run its lambda under contention, so any
                // side effect inside could fire twice (duplicate unhide writes).
                // The hidden snapshot is read immediately before the state write so a chat
                // hidden while this network call was in flight is still honored.
                val hidden = hiddenChatsStore.hiddenChats.value
                val toUnhide = mutableListOf<String>()
                val filtered = mapped.filter { convo ->
                    val hideTime = hidden[convo.otherUser.id] ?: return@filter true
                    val lastEpoch = runCatching {
                        java.time.OffsetDateTime.parse(convo.lastMessage.createdAt).toInstant().toEpochMilli()
                    }.getOrNull()
                    if (lastEpoch != null && lastEpoch > hideTime) {
                        // Partner sent a new message after the chat was hidden → bring it back
                        toUnhide.add(convo.otherUser.id)
                        true
                    } else {
                        false
                    }
                }
                _uiState.update { it.copy(conversations = filtered) }
                toUnhide.forEach { viewModelScope.launch { hiddenChatsStore.unhideChat(it) } }

                // Clear notifications for any conversations that have been read (read receipts)
                for (convo in convos) {
                    if (convo.unreadCount == 0) {
                        notificationManager.cancelMessageNotification(convo.otherUser.id)
                    }
                }
            }
            .onFailure { err ->
                handleError(err, "getConversations")
            }
    }

    private fun observeHiddenChats() {
        hiddenJob = viewModelScope.launch {
            hiddenChatsStore.hiddenChats.collect { hiddenMap ->
                _uiState.update { state ->
                    state.copy(
                        conversations = state.conversations.filter { convo ->
                            val hideTime = hiddenMap[convo.otherUser.id]
                            if (hideTime == null) return@filter true
                            val lastEpoch = runCatching {
                                java.time.OffsetDateTime.parse(convo.lastMessage.createdAt).toInstant().toEpochMilli()
                            }.getOrNull()
                            lastEpoch != null && lastEpoch > hideTime
                        }
                    )
                }
            }
        }
    }

    fun hideChat(userId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        // V2-FIX (reviewwhisper.md): store mutators are suspend + IO commit now.
        viewModelScope.launch { hiddenChatsStore.hideChat(userId) }
    }

    fun clearChatHistory(userId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.clearMessagesForRange(userId, null, null)
                .onSuccess { loadConversationsInternal(forceRefresh = true) }
                .onFailure { handleError(it, "clearMessagesForRange") }
        }
    }

    // In-flight guard so a double-tap can't toggle the block twice.
    private val blockInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Toggles the block state for [userId]. [onResult] is invoked with the NEW state
     * (true = now blocked) after a successful toggle, so the caller can toast accurately
     * instead of guessing from a possibly-stale local snapshot.
     */
    fun toggleBlockUser(userId: String, onResult: (Boolean) -> Unit = {}) {
        // DEV-SPOOF: blocking is a real server write — refused in sandbox.
        if (whisperSandboxActive) { sandboxNotice(); onResult(false); return }
        // Double-tap guard: only one block toggle per user at a time.
        if (userId in blockInFlight) return
        blockInFlight.add(userId)
        viewModelScope.launch {
            try {
                val isBlocked = repository.isBlockedByMe(userId)
                if (isBlocked) {
                    repository.unblockUser(userId)
                        .onSuccess {
                            loadConversationsInternal(forceRefresh = true)
                            onResult(false)
                        }
                        .onFailure { handleError(it, "unblockUser") }
                } else {
                    repository.blockUser(userId)
                        .onSuccess {
                            loadConversationsInternal(forceRefresh = true)
                            onResult(true)
                        }
                        .onFailure { handleError(it, "blockUser") }
                }
            } finally {
                blockInFlight.remove(userId)
            }
        }
    }

    suspend fun isBlockedByMe(userId: String): Boolean =
        if (whisperSandboxActive) false else repository.isBlockedByMe(userId)

    private suspend fun loadFriendsInternal() {
        if (whisperSandboxActive) return
        // Three independent fetches (were sequential — up to 7 chained RTTs):
        // run concurrently, each paints its own slice as it lands.
        coroutineScope {
            val friendsDeferred = async {
                repository.getFriends()
                    .onSuccess { friends -> _uiState.update { it.copy(friends = friends) } }
            }
            val pendingDeferred = async {
                repository.getPendingIncomingWithProfiles()
                    .onSuccess { pendingRequests ->
                        _uiState.update { it.copy(pendingIncomingRequests = pendingRequests) }
                    }
            }
            val outgoingDeferred = async {
                repository.getPendingOutgoing()
                    .onSuccess { pending -> _uiState.update { it.copy(pendingOutgoing = pending) } }
            }
            awaitAll(friendsDeferred, pendingDeferred, outgoingDeferred)
        }
    }

    private suspend fun loadRecommendationsInternal() {
        if (whisperSandboxActive) return
        repository.getFriendsOfFriends()
            .onSuccess { recommended -> 
                _uiState.update { it.copy(recommendedProfiles = recommended) }
                if (_uiState.value.discoverProfiles.isEmpty()) {
                    loadDiscoverProfiles(0)
                }
            }
    }

    private val _discoverLoadFailed = MutableStateFlow(false)
    val discoverLoadFailed: StateFlow<Boolean> = _discoverLoadFailed.asStateFlow()

    fun loadDiscoverProfiles(page: Int) {
        // DEV-SPOOF: sandboxed → discover is served by nothing (fixture friends only).
        if (whisperSandboxActive) return
        // Page 0 is a refresh and must never be blocked by pagination state; only
        // block subsequent pages when already loading or at end.
        if (page != 0 && (_uiState.value.isDiscoverLoadingNext || _uiState.value.hasReachedEndOfDiscover)) return
        if (page == 0) {
            _uiState.update { it.copy(discoverProfiles = emptyList(), discoverPage = 0, hasReachedEndOfDiscover = false) }
        }

        _uiState.update { it.copy(isDiscoverLoadingNext = true) }
        viewModelScope.launch {
            repository.getDiscoverProfiles(page)
                .onSuccess { results ->
                    _uiState.update { state ->
                        state.copy(
                            discoverProfiles = if (page == 0) results else state.discoverProfiles + results,
                            discoverPage = page,
                            isDiscoverLoadingNext = false,
                            hasReachedEndOfDiscover = results.isEmpty()
                        )
                    }
                    _discoverLoadFailed.value = false
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isDiscoverLoadingNext = false) }
                    _discoverLoadFailed.value = true
                    handleError(err, "loadDiscoverProfiles")
                }
        }
    }

    fun loadNextDiscoverPage() {
        loadDiscoverProfiles(_uiState.value.discoverPage + 1)
    }

    fun searchProfiles(query: String) {
        // DEV-SPOOF: sandboxed → search resolves against the fixture roster only.
        if (whisperSandboxActive) {
            val queryLower = query.trim().lowercase()
            _uiState.update {
                it.copy(
                    searchResults = if (query.isBlank()) emptyList() else
                        com.frerox.toolz.data.developer.FakeWhisperSandbox.friends().filter {
                            it.username.contains(queryLower) || (it.displayName ?: "").lowercase().contains(queryLower)
                        }
                )
            }
            return
        }
        profileSearchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        profileSearchJob = viewModelScope.launch {
            delay(300)
            repository.searchProfiles(query)
                .onSuccess { results -> _uiState.update { it.copy(searchResults = results) } }
                .onFailure { err ->
                    // A keystroke cancels the previous job; the repository's runCatching
                    // turns that cancellation into a failure, so never toast it.
                    if (err is kotlinx.coroutines.CancellationException) return@onFailure
                    handleError(err, "searchProfiles")
                }
        }
    }

    fun sendFriendRequest(targetUserId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.sendFriendRequest(targetUserId)
                .onSuccess { loadFriendsInternal(); loadRecommendationsInternal() }
                .onFailure { handleError(it, "sendFriendRequest") }
        }
    }

    fun acceptFriendRequest(friendshipId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.acceptFriendRequest(friendshipId)
                .onSuccess { loadFriendsInternal(); loadRecommendationsInternal() }
                .onFailure { handleError(it, "acceptFriendRequest") }
        }
    }

    fun declineFriendRequest(friendshipId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.deleteFriendship(friendshipId)
                .onSuccess { loadFriendsInternal() }
                .onFailure { handleError(it, "declineFriendRequest") }
        }
    }

    fun unfriend(targetUserId: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.getFriendshipStatus(targetUserId)
                .onSuccess { (_, friendship) ->
                    if (friendship != null) {
                        repository.deleteFriendship(friendship.id)
                            .onSuccess { loadFriendsInternal(); loadRecommendationsInternal() }
                            .onFailure { err -> handleError(err, "unfriend") }
                    }
                }
                .onFailure { err -> handleError(err, "getFriendshipStatus") }
        }
    }

    /**
     * Toggles mute for [userId]. [onResult] is invoked with the NEW state
     * (true = now muted) so callers toast accurately instead of guessing from a
     * possibly-stale conversation snapshot.
     */
    fun toggleMuteUser(userId: String, onResult: (Boolean) -> Unit = {}) {
        // DEV-SPOOF: mute prefs are real storage — refused in sandbox.
        if (whisperSandboxActive) { sandboxNotice(); onResult(mutePrefs.isMuted(userId)); return }
        val nowMuted = if (mutePrefs.isMuted(userId)) {
            mutePrefs.unmuteUser(userId)
            false
        } else {
            mutePrefs.muteUser(userId)
            true
        }
        onResult(nowMuted)
    }

    /** One profile write at a time: a rapid double-tap must not fire two racing updates. */
    private var profileUpdateInFlight = false

    fun updateProfile(
        displayName: String,
        bio: String,
        isPrivate: Boolean,
        isHiddenFromDiscover: Boolean = false,
        onSuccess: (() -> Unit)? = null,
    ) {
        val trimmedName = displayName.trim()
        if (trimmedName.isBlank()) {
            // Same direct-channel pattern as the group VM string-ification: a VM-known
            // condition surfaces localized instead of a hardcoded English literal that
            // WhisperErrorMapper would pass through verbatim.
            _uiState.update { it.copy(error = UiText.StringResource(R.string.st_Whisper_Error_EmptyName)) }
            return
        }
        // DEV-SPOOF: profile writes are real server writes — refused in sandbox
        // (the editor closes via onSuccess; the fixture profile is unchanged).
        if (whisperSandboxActive) { sandboxNotice(); onSuccess?.invoke(); return }
        if (profileUpdateInFlight) return
        profileUpdateInFlight = true
        viewModelScope.launch {
            try {
                val update = WhisperProfileUpdate(
                    displayName = trimmedName,
                    bio = bio.trim().takeIf { it.isNotBlank() },
                    isPrivate = isPrivate,
                    isHiddenFromDiscover = isHiddenFromDiscover,
                )
                repository.updateProfile(update)
                    .onSuccess {
                        repository.getMyProfile(forceRefresh = true).onSuccess { p ->
                            _uiState.update { it.copy(currentProfile = p) }
                        }
                        onSuccess?.invoke()
                    }
                    .onFailure { handleError(it, "updateProfile") }
            } finally {
                profileUpdateInFlight = false
            }
        }
    }

    fun deleteAccount(password: String? = null, onComplete: () -> Unit) {
        // DEV-SPOOF: sandboxed → there is no real account to delete.
        if (whisperSandboxActive) {
            _uiState.update {
                it.copy(infoMessage = UiText.DynamicString("Sandbox active — nothing real to delete."))
            }
            onComplete()
            return
        }
        viewModelScope.launch {
            // Stop the 60 s heartbeat BEFORE the server delete: its republish/prekey
            // health check could otherwise run between clearAllLocalData() and
            // signOut(), re-seeding local key state for an identity that is gone.
            // Restart it only when deletion failed and the account still exists.
            stopHeartbeat()
            // Do NOT delete the push target before the server confirms deletion: a
            // failed delete would otherwise silently disable notifications for an
            // account that still exists. The callback below runs with the session
            // still valid, so the RLS-scoped delete works there.
            val currentUserId = authManager.currentUserId
            authManager.deleteAccount(password) {
                if (!currentUserId.isNullOrBlank()) {
                    runCatching { pushTokenStore.clear(currentUserId) }
                }
                // Permanently wipe every local trace while the session can still
                // resolve the profile/avatar being removed.
                repository.clearAllLocalData()
            }
                .onSuccess { onComplete() }
                .onFailure { err ->
                    handleError(err, "deleteAccount")
                    // Session-expired failures sign out; only revive the heartbeat
                    // while the account (and its session) is still valid.
                    if (!WhisperErrorMapper.isSessionExpired(err)) startHeartbeat()
                }
        }
    }

    fun uploadAvatar(imageBytes: ByteArray, mimeType: String) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true) }
            try {
                // Compression is CPU-heavy; never run it on the main thread.
                val optimizedBytes = withContext(Dispatchers.Default) {
                    com.frerox.toolz.util.ImageUtils.downscaleAndCompress(imageBytes)
                }
                repository.uploadAvatar(optimizedBytes, mimeType)
                    .onSuccess { url ->
                        // V6-R7c/d FIX (not-applied): optimistic reflect so the UI shows the
                        // new picture instantly even before the forced profile refetch lands.
                        // Also reflect the sealing key (ownPub) so the primed cache decrypts
                        // with the same key that was used to seal; otherwise a stale row
                        // key would make the just-primed avatar undecryptable (initials).
                        val ownPub = crypto.getPublicKeyBase64()
                        _uiState.update { cur ->
                            val curProfile = cur.currentProfile
                            if (curProfile != null) {
                                cur.copy(
                                    currentProfile = curProfile.copy(
                                        avatarUrl = url,
                                        publicKey = if (!ownPub.isNullOrBlank() && curProfile.publicKey != ownPub) ownPub else curProfile.publicKey,
                                        updatedAt = java.time.Instant.now().toString()
                                    )
                                )
                            } else cur
                        }
                        repository.getMyProfile(forceRefresh = true)
                            .onSuccess { p ->
                                _uiState.update { it.copy(currentProfile = p) }
                            }
                            .onFailure { handleError(it, "getMyProfile") }
                    }
                    .onFailure { handleError(it, "uploadAvatar") }
            } finally {
                _uiState.update { it.copy(isUploadingAvatar = false) }
            }
        }
    }

    fun createAccessFile(
        whisperCode: String,
        onSuccess: (java.io.File) -> Unit,
        onError: (String) -> Unit,
        secretMode: com.frerox.toolz.util.secure.SecureContainer.SecretMode =
            com.frerox.toolz.util.secure.SecureContainer.SecretMode.PIN,
    ) {
        // DEV-SPOOF: access files export the REAL account — refused in sandbox.
        if (whisperSandboxActive) {
            sandboxNotice()
            onError("Sandbox active — nothing real is touched.")
            return
        }
        val current = _uiState.value.currentProfile ?: run {
            // V6-R2 (review): was hardcoded English "Profile not loaded".
            onError(appContext.getString(R.string.st_Whisper_Error_ProfileNotLoaded))
            return
        }
        viewModelScope.launch {
            aubupManager.createAccessFileForUser(
                username = current.username,
                displayName = current.displayName,
                whisperCode = whisperCode,
                // V2-FIX B4: the exported profile is always the live session's user, so
                // pass an explicit token flag instead of relying on vault-name guessing.
                isToken = authManager.isAnonymousTokenUser,
                secretMode = secretMode,
            ).onSuccess { file ->
                onSuccess(file)
            }.onFailure { err ->
                // V6-R2 (review): raw throwable text leaked to users — map centrally.
                onError(WhisperErrorMapper.map(err).asString(appContext))
            }
        }
    }

    fun refreshDevices() {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDevices = true, devicesError = null) }
            deviceManager.list()
                .onSuccess { devices ->
                    _uiState.update {
                        it.copy(devices = devices, isLoadingDevices = false, devicesError = null)
                    }
                }
                .onFailure { err ->
                    // An undeployed backend must degrade to "unavailable", not an
                    // alarming error banner over the whole profile tab.
                    _uiState.update {
                        it.copy(
                            isLoadingDevices = false,
                            devicesError = WhisperErrorMapper.map(err),
                        )
                    }
                }
        }
    }

    /**
     * Disconnects another install. The account secret is re-proved first; on a
     * wrong secret nothing is revoked and the callback gets a mapped error.
     */
    fun disconnectDevice(
        deviceId: String,
        secret: String,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)) {
            onComplete(false, null)
            return
        }
        viewModelScope.launch {
            deviceManager.reauthenticate(secret)
                .onFailure { err ->
                    onComplete(false, WhisperErrorMapper.map(err).asString(appContext))
                }
                .onSuccess {
                    deviceManager.revoke(deviceId)
                        .onSuccess {
                            refreshDevices()
                            onComplete(true, null)
                        }
                        .onFailure { err ->
                            onComplete(false, WhisperErrorMapper.map(err).asString(appContext))
                        }
                }
        }
    }

    fun clearDevicesError() {
        _uiState.update { it.copy(devicesError = null) }
    }

    fun rotateEncryptionKey(onComplete: (Boolean) -> Unit) {
        // DEV-SPOOF: key rotation rewrites the real identity — refused in sandbox.
        if (whisperSandboxActive) { sandboxNotice(); onComplete(false); return }
        viewModelScope.launch {
            // Audit H2: minting + atomic publish live in the repository
            // (sign ROTv2 cert with the protocol signer BEFORE switching,
            // publish key+cert+counter+ts in one update, commit alias last).
            repository.rotateEcdhKey()
                .onSuccess {
                    refreshFingerprint()
                    repository.getMyProfile(forceRefresh = true).onSuccess { p ->
                        _uiState.update { it.copy(currentProfile = p) }
                    }
                    onComplete(true)
                }
                .onFailure {
                    onComplete(false)
                }
        }
    }

    fun deleteAvatar() {
        if (whisperSandboxActive) { sandboxNotice(); return }
        viewModelScope.launch {
            repository.deleteAvatar()
                .onSuccess {
                    repository.getMyProfile(forceRefresh = true).onSuccess { p ->
                        _uiState.update { it.copy(currentProfile = p) }
                    }
                }
                .onFailure { handleError(it, "deleteAvatar") }
        }
    }

    fun signOut(onComplete: () -> Unit = {}) {
        // DEV-SPOOF: sandboxed → nothing to sign out of; the fixture session stays.
        if (whisperSandboxActive) {
            _uiState.update {
                it.copy(infoMessage = UiText.DynamicString("Sandbox active — the fixture account has no real session to end."))
            }
            return
        }
        // Stop the heartbeat FIRST so a dead session never keeps writing last_seen,
        // then tear down realtime subscriptions so they don't retry against a dead session.
        stopHeartbeat()
        messagesJob?.cancel()
        friendsJob?.cancel()
        loadAllJob?.cancel()
        // V2-FIX L-?: also stop the dropped-entry collector — nothing surfaced after
        // sign-out belongs to the next session (it restarts on re-auth).
        droppedCollectorJob?.cancel()
        viewModelScope.launch {
            // Delete server push target BEFORE session is destroyed (RLS requires auth.uid())
            val currentUserId = authManager.currentUserId
            if (!currentUserId.isNullOrBlank()) {
                runCatching { pushTokenStore.clear(currentUserId) }
                accountStore.removeAccount(currentUserId)
            }
            authManager.signOut()
                .onFailure { err -> android.util.Log.w("WhisperVM", "signOut failed: ${err.message}", err) }
            // Regardless of the network outcome, wipe every session-scoped cache and
            // reset the UI so the user is never left staring at a stale account.
            repository.clearSessionScopedCaches()
            hiddenChatsStore.clearAll()
            runCatching { mutePrefs.clearAll() }
            runCatching { undoBufferStore.clear() }
            droppedNotifiedClientIds.clear()
            _uiState.update { WhisperUiState() }
            onComplete()
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    /** V2-FIX L-?: clears the dedicated success/info message (see [WhisperUiState.infoMessage]). */
    fun clearInfo() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    private fun snapshotActiveAccount(profile: WhisperProfile) {
        if (whisperSandboxActive) return
        val session = authManager.currentSession() ?: return
        accountStore.saveAccount(
            userId = profile.id,
            username = profile.effectiveUsername,
            displayName = profile.effectiveName,
            avatarUrl = profile.avatarUrl,
            isTokenAccount = authManager.isAnonymousTokenUser,
            session = session,
            touchActiveTime = true,
        )
    }

    private suspend fun teardownActiveSessionCaches() {
        stopHeartbeat()
        messagesJob?.cancel()
        friendsJob?.cancel()
        loadAllJob?.cancel()
        droppedCollectorJob?.cancel()
        runCatching { repository.removeAllCachedChannels() }
        repository.clearSessionScopedCaches()
        hiddenChatsStore.clearAll()
        runCatching { mutePrefs.clearAll() }
        runCatching { undoBufferStore.clear() }
        droppedNotifiedClientIds.clear()
        cachedMyFingerprint = null
        isMyFingerprintComputed = false
    }

    private fun bootstrapSwitchedAccount() {
        val uid = authManager.currentUserId ?: return
        repository.dailyUpsPrefs.bindCurrentAccount()
        viewModelScope.launch { runCatching { repository.pullRemoteTombstones() } }
        viewModelScope.launch {
            runCatching { historyArchive.importPending() }
                .onSuccess { count -> if (count > 0) loadAll(isRefresh = true) }
        }
        viewModelScope.launch { prekeyManager.ensurePublished(uid) }
        viewModelScope.launch {
            runCatching {
                repository.getMyProfile(forceRefresh = true).onSuccess {
                    repository.republishLocalKeyIfStale()
                }
            }.onFailure { WhisperErrorMapper.log(it, "switchRepublish") }
        }
        loadAll(isRefresh = true, force = true)
        subscribeToMessages()
        subscribeToFriends()
        startHeartbeat()
        startDroppedCollector()
        viewModelScope.launch {
            runCatching { deviceManager.register() }
                .onFailure { WhisperErrorMapper.log(it, "deviceRegister") }
            refreshDevices()
        }
        viewModelScope.launch {
            runCatching { pushRegistrar.ensureRegistered() }
            runCatching { pushTokenStore.retryPendingIfAny() }
        }
    }

    fun switchToAccount(
        targetUserId: String,
        onComplete: (String) -> Unit = {},
        onError: (String) -> Unit = {},
        onNeedsReauth: (com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount) -> Unit = {},
    ) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        val currentId = authManager.currentUserId
        if (targetUserId.isBlank() || targetUserId == currentId || _switchingAccountId.value != null) return
        val targetRecord = accountStore.accounts.value.firstOrNull { it.userId == targetUserId } ?: return
        if (targetRecord.needsReauth) {
            onNeedsReauth(targetRecord)
            return
        }
        val targetSession = accountStore.loadSession(targetUserId)
        if (targetSession == null) {
            accountStore.markNeedsReauth(targetUserId)
            onNeedsReauth(targetRecord.copy(needsReauth = true))
            return
        }
        val prevProfile = _uiState.value.currentProfile
        val prevSession = authManager.currentSession()
        if (prevProfile != null && prevSession != null) {
            snapshotActiveAccount(prevProfile)
        }
        _switchingAccountId.value = targetUserId
        viewModelScope.launch {
            try {
                if (!currentId.isNullOrBlank()) {
                    runCatching { pushTokenStore.clear(currentId) }
                }
                teardownActiveSessionCaches()
                val restored = authManager.importAndRefreshSession(targetSession)
                restored.onSuccess { freshSession ->
                    accountStore.saveAccount(
                        userId = targetRecord.userId,
                        username = targetRecord.username,
                        displayName = targetRecord.displayName,
                        avatarUrl = targetRecord.avatarUrl,
                        isTokenAccount = targetRecord.isTokenAccount,
                        session = freshSession,
                        touchActiveTime = true,
                    )
                    _uiState.update { WhisperUiState() }
                    bootstrapSwitchedAccount()
                    onComplete("@${targetRecord.username}")
                }.onFailure {
                    accountStore.markNeedsReauth(targetUserId)
                    if (prevSession != null) {
                        runCatching { authManager.importAndRefreshSession(prevSession) }
                        _uiState.update { WhisperUiState() }
                        bootstrapSwitchedAccount()
                    }
                    onNeedsReauth(targetRecord.copy(needsReauth = true))
                }
            } catch (e: Exception) {
                onError(e.message ?: "Failed to switch account.")
            } finally {
                _switchingAccountId.value = null
            }
        }
    }

    fun connectAndSwitchAccount(
        usernameOrToken: String,
        password: String?,
        isTokenMode: Boolean,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        if (_switchingAccountId.value != null) return
        val currentId = authManager.currentUserId
        val prevProfile = _uiState.value.currentProfile
        val prevSession = authManager.currentSession()
        if (prevProfile != null && prevSession != null) {
            snapshotActiveAccount(prevProfile)
        }
        _switchingAccountId.value = "__connecting__"
        viewModelScope.launch {
            try {
                val loginResult = if (isTokenMode) {
                    authManager.loginWithToken(usernameOrToken)
                } else {
                    authManager.loginWithUsername(usernameOrToken, password.orEmpty())
                }
                if (loginResult.isFailure) {
                    if (prevSession != null) {
                        runCatching { authManager.importAndRefreshSession(prevSession) }
                    }
                    val err = loginResult.exceptionOrNull()
                    onError(err?.message ?: "Sign-in failed.")
                    return@launch
                }
                val newId = authManager.currentUserId.orEmpty()
                val newSession = authManager.currentSession()
                if (newId.isBlank() || newSession == null) {
                    if (prevSession != null) {
                        runCatching { authManager.importAndRefreshSession(prevSession) }
                    }
                    onError("Could not establish session.")
                    return@launch
                }
                if (!accountStore.canAddAccount(newId)) {
                    if (prevSession != null) {
                        runCatching { authManager.importAndRefreshSession(prevSession) }
                    }
                    onError("Account limit reached (max ${com.frerox.toolz.data.whisper.WhisperAccountStore.MAX_ACCOUNTS}).")
                    return@launch
                }
                if (!currentId.isNullOrBlank() && currentId != newId) {
                    runCatching { pushTokenStore.clear(currentId) }
                }
                teardownActiveSessionCaches()
                val newProfile = repository.getMyProfile().getOrNull()
                val handle = newProfile?.effectiveUsername ?: usernameOrToken.trim().lowercase()
                accountStore.saveAccount(
                    userId = newId,
                    username = handle,
                    displayName = newProfile?.effectiveName ?: handle,
                    avatarUrl = newProfile?.avatarUrl,
                    isTokenAccount = authManager.isAnonymousTokenUser,
                    session = newSession,
                    touchActiveTime = true,
                )
                _uiState.update { WhisperUiState() }
                bootstrapSwitchedAccount()
                onSuccess("@$handle")
            } catch (e: Exception) {
                if (prevSession != null) {
                    runCatching { authManager.importAndRefreshSession(prevSession) }
                }
                onError(e.message ?: "Failed to connect account.")
            } finally {
                _switchingAccountId.value = null
            }
        }
    }

    fun connectWithAccessFile(
        bytes: ByteArray,
        whisperCode: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (whisperSandboxActive) { sandboxNotice(); return }
        if (_switchingAccountId.value != null) return
        viewModelScope.launch {
            val decrypted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                aubupManager.decryptAccessBytes(bytes, whisperCode)
            }
            decrypted.onSuccess { payload ->
                val isToken = payload.authType.equals("TOKEN", ignoreCase = true)
                connectAndSwitchAccount(
                    usernameOrToken = if (isToken) payload.credential else payload.username,
                    password = if (isToken) null else payload.credential,
                    isTokenMode = isToken,
                    onSuccess = onSuccess,
                    onError = onError,
                )
            }.onFailure { err ->
                onError(err.message ?: "Could not decrypt Whisper access file.")
            }
        }
    }

    fun removeSavedAccount(userId: String) {
        if (whisperSandboxActive) return
        if (userId == authManager.currentUserId) return
        accountStore.removeAccount(userId)
    }

    // V2-FIX H-?: the fingerprint used to be `by lazy`, i.e. cached for the VM's lifetime —
    // after a key rotation it kept showing the OLD fingerprint until process death. It is
    // now private state recomputed via [refreshFingerprint] on every rotation success path.
    private var cachedMyFingerprint: String? = null
    private var isMyFingerprintComputed = false

    /**
     * Fingerprint of my own public key, for sharing with friends to verify in person.
     * Cached so composition doesn't hit KeyStore on every read; invalidated by
     * [refreshFingerprint] whenever the active key changes.
     */
    val myFingerprint: String?
        get() {
            if (!isMyFingerprintComputed) refreshFingerprint()
            return cachedMyFingerprint
        }

    /** Recomputes my composite identity fingerprint (ECDH+IK+signer, audit C1). */
    private fun refreshFingerprint() {
        cachedMyFingerprint = WhisperCrypto.computeIdentityFingerprint(
            crypto.getPublicKeyBase64(),
            prekeyManager.ownIdentityPublicKeyB64(),
            crypto.protocolSigningPublicKeyBase64(),
        )
        isMyFingerprintComputed = true
    }

    /**
     * UI-only consumer of the app-scoped inbox lane. Notifications are posted by
     * [WhisperNotificationMonitor]; the hub only refreshes its conversation list.
     */
    private fun subscribeToMessages() {
        val myId = authManager.currentUserId ?: return
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            notificationMonitor.messageEvents.collect { msg ->
                // Refresh the chats list for INCOMING messages only. Own outgoing sends
                // already invalidate the conversations cache in the repository, and
                // refreshing on every echo turned each sent message into a network storm.
                // M-11: debounced — see scheduleConversationRefresh.
                if (msg.senderId != myId) {
                    scheduleConversationRefresh(forceRefresh = true)
                } else {
                    repository.invalidateConversationsCache()
                    scheduleConversationRefresh(forceRefresh = false)
                }
            }
        }
    }

    /**
     * UI-only consumer of the shared friendship lane. Fresh state is reloaded
     * here; the global monitor owns the friend-request notification.
     */
    private fun subscribeToFriends() {
        friendsJob?.cancel()
        friendsJob = viewModelScope.launch {
            notificationMonitor.friendshipEvents.collect { friendship ->
                loadFriendsInternal()
                loadRecommendationsInternal()
                // An accepted/removed friendship changes the Messages list even
                // when no message was ever exchanged.
                if (friendship.status != "pending") {
                    repository.invalidateConversationsCache()
                }
            }
        }
    }


    override fun onCleared() {
        super.onCleared()
        presenceLifecycleObserver?.let {
            ProcessLifecycleOwner.get().lifecycle.removeObserver(it)
        }
        presenceLifecycleObserver = null
        messagesJob?.cancel()
        friendsJob?.cancel()
        convInvalidationJob?.cancel()
        muteJob?.cancel()
        hiddenJob?.cancel()
        loadAllJob?.cancel()
        heartbeatJob?.cancel()
        profileSearchJob?.cancel()
        droppedCollectorJob?.cancel()
        convoRefreshJob?.cancel()
    }
}
