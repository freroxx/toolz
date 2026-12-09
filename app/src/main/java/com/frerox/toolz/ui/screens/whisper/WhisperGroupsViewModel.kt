/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.whisper

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.whisper.GroupInviteInfo
import com.frerox.toolz.data.whisper.GroupNotifScope
import com.frerox.toolz.data.whisper.WhisperDailyUpsConfig
import com.frerox.toolz.data.whisper.WhisperGroupChatMessage
import com.frerox.toolz.data.whisper.WhisperGroupEntity
import com.frerox.toolz.data.whisper.WhisperGroupMembership
import com.frerox.toolz.data.whisper.WhisperGroupNotifPrefs
import com.frerox.toolz.data.whisper.WhisperGroupNotifTemplates
import com.frerox.toolz.data.whisper.WhisperGroupReadStore
import com.frerox.toolz.data.whisper.WhisperMutePreferences
import com.frerox.toolz.data.whisper.WhisperNotificationManager
import com.frerox.toolz.data.whisper.WhisperProfile
import com.frerox.toolz.data.whisper.WhisperRepository
import com.frerox.toolz.data.whisper.WhisperStorySeenStore
import com.frerox.toolz.data.whisper.cachedGroupMembers
import com.frerox.toolz.data.whisper.cachedGroups
import com.frerox.toolz.data.whisper.countGroupUnread
import com.frerox.toolz.data.whisper.createGroup
import com.frerox.toolz.data.whisper.getMyProfile
import com.frerox.toolz.data.whisper.observeFriendDailyUps
import com.frerox.toolz.data.whisper.observeMyDailyUps
import com.frerox.toolz.data.whisper.declineGroupInvite
import com.frerox.toolz.data.whisper.fetchGroupMessages
import com.frerox.toolz.data.whisper.flushGroupOutbox
import com.frerox.toolz.data.whisper.getFriends
import com.frerox.toolz.data.whisper.groupsEnabled
import com.frerox.toolz.data.whisper.joinGroup
import com.frerox.toolz.data.whisper.myGroupInvites
import com.frerox.toolz.data.whisper.observeGroupLog
import com.frerox.toolz.data.whisper.observeGroupMessagesLive
import com.frerox.toolz.data.whisper.observeMyGroupInvites
import com.frerox.toolz.data.whisper.openGroupPicture
import com.frerox.toolz.data.whisper.setGroupPicture
import com.frerox.toolz.data.whisper.shouldNotifyGroupEvent
import com.frerox.toolz.data.whisper.syncDailyUps
import com.frerox.toolz.data.whisper.syncGroups
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

/**
 * Phase-2 groups: list + create state for the Chats-tab section.
 * Unreachable with the flag off (the section never composes).
 */
@HiltViewModel
class WhisperGroupsViewModel @Inject constructor(
    private val repository: WhisperRepository,
    private val mutePrefs: WhisperMutePreferences,
    private val notificationManager: WhisperNotificationManager,
    private val notifPrefs: WhisperGroupNotifPrefs,
    private val readStore: WhisperGroupReadStore,
    private val seenStore: WhisperStorySeenStore,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    // DEV-SPOOF: gates every groups lane while the Whisper sandbox is on.
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    /** Cheap synchronous sandbox check for the guards below. */
    val groupsSandboxActive: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)

    /** Screen-owned navigation gate: survives recomposition; one push per window. */
    private val navGate = ElapsedTapGate()

    fun acceptNavigation(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        navGate.tryAccept(nowMs)

    /** Latest-message preview + unread for one group row (all String-safe equals). */
    data class GroupPreview(
        val text: String = "",
        val time: String = "",
        val senderName: String = "",
        val unread: Int = 0,
        val hasImage: Boolean = false,
        val hasPoll: Boolean = false,
        /** True when an unread line mentions me (row shows an @You chip). */
        val mentionedMe: Boolean = false,
    )

    data class UiState(
        val groups: List<WhisperGroupEntity> = emptyList(),
        val memberCounts: Map<String, Int> = emptyMap(),
        val previews: Map<String, GroupPreview> = emptyMap(),
        val invites: List<GroupInviteInfo> = emptyList(),
        val friends: List<WhisperProfile> = emptyList(),
        val isLoading: Boolean = false,
        val error: String? = null,
        /** Transient success notice (join request sent). */
        val notice: String? = null,
        /** Set on successful create so the UI can navigate once. */
        val createdGroupId: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** Own profile for the stories strip (avatar + name on the "+" bubble). */
    private val _myProfile = MutableStateFlow<WhisperProfile?>(null)

    /**
     * Stories strip above the groups list (daily ups as IG-story circles).
     * Cheapest possible lane: Room observes ONLY (no story-server round trip —
     * the hub does the server reconcile when opened), a 60s ticker that expires
     * rows at render, and posters resolved from the already-fetched friends
     * list. Paused by [SharingStarted.WhileSubscribed] when the tab is away.
     */
    data class DailyUpsStripState(
        /** My poster — null until the profile lands; the "+" bubble shows initials. */
        val me: WhisperProfile? = null,
        /** ≥1 of my daily ups is still live → the own ring lights up. */
        val mineLive: Boolean = false,
        /** At least one live own up was shared with close friends (green ring). */
        val mineCloseFriends: Boolean = false,
        /** Live own-ups count (reserved for the ring's semantics). */
        val myCount: Int = 0,
        /** Soonest own expiry, or null when nothing of mine is live. */
        val mySoonestExpiryMs: Long? = null,
        /** One ring per live friend, unseen-first then oldest-expiring. */
        val friendPosters: List<StoryPosterRing> = emptyList(),
        /** Profiles for the visible posters (real avatar instead of initials). */
        val friendsById: Map<String, WhisperProfile> = emptyMap(),
    )

    private val stripTicker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

    private val stripRows = combine(
        repository.observeMyDailyUps(),
        repository.observeFriendDailyUps(),
        seenStore.seen,
        gate.active(com.frerox.toolz.data.developer.DevToolId.WHISPER),
    ) { mine, friends, seen, spoofed ->
        // DEV-SPOOF: real story posters never render inside the fixture hub.
        if (spoofed) Triple(emptyList(), emptyList(), seen)
        else Triple(mine, friends, seen)
    }

    val dailyUpsStrip: StateFlow<DailyUpsStripState> = combine(
        stripRows,
        _uiState,
        _myProfile,
        stripTicker,
    ) { (mine, friendRows, seen), ui, me, now ->
        val friendsById = ui.friends.associateBy { it.id }
        val groups = buildPosterGroups(
            mine = mine,
            friends = friendRows,
            profiles = friendsById,
            seen = seen.keys,
            nowMs = now,
        )
        val mineGroup = groups.firstOrNull { it.isMine }
        DailyUpsStripState(
            me = me,
            mineLive = mineGroup != null,
            mineCloseFriends = mineGroup?.isCloseFriends == true,
            myCount = mineGroup?.stories?.size ?: 0,
            mySoonestExpiryMs = mineGroup?.soonestExpiryMs,
            friendPosters = groups.filterNot { it.isMine }.map { poster ->
                StoryPosterRing(
                    ownerId = poster.ownerId,
                    name = poster.ownerName.orEmpty(),
                    picture = poster.picture,
                    storyCount = poster.stories.size,
                    unseenCount = poster.unseenCount,
                    soonestExpiryMs = poster.soonestExpiryMs,
                    isCloseFriends = poster.isCloseFriends,
                )
            },
            friendsById = friendsById,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyUpsStripState())

    /**
     * Decrypted group pictures by group id. ByteArray values defeat data-class
     * equals, so this rides a SEPARATE flow updated only when bytes actually
     * change (content-guarded) — rows recompose on real picture changes only.
     */
    private val _pictures = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val pictures: StateFlow<Map<String, ByteArray>> = _pictures.asStateFlow()

    /** Muted group ids (the mute store is shared with 1:1 under `group:` keys). */
    val mutedGroupIds: StateFlow<Set<String>> = mutePrefs.mutedUsers
        .map { set -> set.filter { it.startsWith("group:") }.map { it.removePrefix("group:") }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // Invite ids already pinged this process (realtime resubscribes must not re-ping).
    private val pingedInviteIds = mutableSetOf<String>()
    private var inviteWatchJob: kotlinx.coroutines.Job? = null
    // Last seen invite keys for retracting withdrawn pings (cancel/join/decline).
    private var lastInviteKeys: Set<String> = emptySet()
    private var lastInviteNames: Map<String, String> = emptyMap()
    // Group ids with a join/decline in flight (double-tap guard for card buttons).
    private val _workingInvites = MutableStateFlow<Set<String>>(emptySet())
    val workingInvites: StateFlow<Set<String>> = _workingInvites.asStateFlow()
    // Event ids already seen (join/leave/decline pings fire once per event).
    // Capped: a busy group would otherwise grow this set for the whole process
    // lifetime (one string per message and per group event).
    private val seenEventIds = java.util.LinkedHashSet<String>()
    // True only while the Chats/Groups section is actually composed. Live hub
    // refreshes are gated on it so traffic arriving while the user is elsewhere
    // costs no extra reads.
    @Volatile
    private var hubVisible = false
    // Debounced per-group preview refresh (a burst of messages = one read).
    private val previewRefreshJobs =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private var hubReloadJob: kotlinx.coroutines.Job? = null
    private var logWatchJobs: List<kotlinx.coroutines.Job> = emptyList()
    /** Group ids whose live watchers are installed (restart only when this changes). */
    private var watchedGroupIds: Set<String> = emptySet()
    private var lastMemberships: List<WhisperGroupMembership> = emptyList()
    private var lastFriendNames: Map<String, String> = emptyMap()
    private var lastGroups: List<WhisperGroupEntity> = emptyList()
    // Group-picture URL whose bytes are already resident in [_pictures].
    private val pictureUrls = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var lastSuccessfulSyncAtMs: Long = 0L

    init {
        if (groupsEnabled() && !groupsSandboxActive) {
            watchInvites()
            if (repository.myId.isNotBlank()) {
                load()
            }
            viewModelScope.launch {
                var lastUid: String? = repository.myId.takeIf { it.isNotBlank() }
                repository.sessionStatus
                    .map { (it as? io.github.jan.supabase.auth.status.SessionStatus.Authenticated)?.session?.user?.id }
                    .distinctUntilChanged()
                    .collect { uid ->
                        if (groupsSandboxActive) return@collect
                        if (!uid.isNullOrBlank() && uid != lastUid) {
                            lastUid = uid
                            lastSuccessfulSyncAtMs = 0L
                            _myProfile.value = null
                            _pictures.value = emptyMap()
                            pictureUrls.clear()
                            lastDailyUpsSyncAtMs = 0L
                            lastDailyUpsAccountId = null
                            _uiState.update { UiState(isLoading = true) }
                            watchInvites()
                            load()
                        }
                    }
            }
        }
    }

    /**
     * The Groups section is composed only on the Chats tab. While it is, new
     * traffic must move the row (preview + unread badge) the way 1:1 chats do;
     * while it is not, the notification alone is enough and the next open
     * reloads if stale. Returning to the tab within 30 s keeps existing rows
     * ready with zero skeleton flicker.
     */
    fun setHubVisible(visible: Boolean) {
        // DEV-SPOOF: no hub sync, previews or daily-ups ticker in sandbox.
        if (groupsSandboxActive) return
        val was = hubVisible
        hubVisible = visible
        if (visible && !was) {
            val isFresh = lastSuccessfulSyncAtMs > 0L &&
                (System.currentTimeMillis() - lastSuccessfulSyncAtMs) < 30_000L &&
                _uiState.value.groups.isNotEmpty()
            if (isFresh) {
                watchGroupLogs()
            } else {
                load()
            }
            startDailyUpsTicker()
        } else if (!visible && was) {
            dailyUpsTickerJob?.cancel()
            dailyUpsTickerJob = null
        }
    }

    /** Adds [key] once; trims the oldest half when the dedupe set grows too big. */
    private fun markSeenEventOnce(key: String): Boolean {
        val added = seenEventIds.add(key)
        if (added && seenEventIds.size > MAX_SEEN_NOTIF_KEYS) {
            val drop = seenEventIds.size - MAX_SEEN_NOTIF_KEYS / 2
            val iterator = seenEventIds.iterator()
            repeat(drop) {
                if (!iterator.hasNext()) return@repeat
                iterator.next()
                iterator.remove()
            }
        }
        return added
    }

    private var loadJob: Job? = null

    /** [SystemClock.elapsedRealtime] anchor for [syncDailyUpsThrottled]; 0 = never. */
    private var lastDailyUpsSyncAtMs = 0L
    private var lastDailyUpsAccountId: String? = null

    /** Runs only while the Chats tab is composed (see [setHubVisible]). */
    private var dailyUpsTickerJob: Job? = null

    @Volatile
    private var loadQueued = false

    /**
     * Coalesced reload, matching the chat VM: init/join/decline/create and the
     * quiet resync can all fire `load()` concurrently — bursts collapse into
     * ONE pass plus at most one queued re-run instead of parallel passes whose
     * `_uiState` writes interleave.
     */
    fun load() {
        // DEV-SPOOF: the fixture hub has no real groups to load.
        if (groupsSandboxActive) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        loadQueued = true
        loadJob?.takeIf { it.isActive }?.let { return }
        loadJob = viewModelScope.launch {
            try {
                do {
                    loadQueued = false
                    runLoadOnce()
                } while (loadQueued)
            } finally {
                loadJob = null
            }
        }
    }

    private suspend fun CoroutineScope.runLoadOnce() {
        // Cached rows render INSTANTLY (pure local Room read) — only show
        // loading skeletons when we genuinely have no cached groups or invites yet.
        val cached = repository.cachedGroups()
        _uiState.update { state ->
            val merged = if (cached.isNotEmpty()) cached else state.groups
            state.copy(
                groups = merged,
                isLoading = merged.isEmpty() && state.invites.isEmpty(),
                error = null,
            )
        }
        // Friends only feed previews, mention chips and the stories strip —
        // their two server round trips overlap the flush+sync chain instead
        // of serializing in front of it.
        val friendsDeferred = async { repository.getFriends().getOrNull().orEmpty() }
        // Stories strip: cheap per-entry my-profile refresh (cached getter),
        // parallel to the group sync below so neither lane blocks.
        launch {
            repository.getMyProfile()
                .onSuccess { _myProfile.value = it }
        }
        // The rail above observes Room only, so this throttled reconcile is
        // what keeps it fresh WITHOUT the Daily Ups hub being opened.
        syncDailyUpsThrottled()
        // Drain queued group sends first so they land before the sync reads.
        runCatching { repository.flushGroupOutbox() }
        val invites = repository.myGroupInvites().getOrNull().orEmpty()
        pingNewInvites(invites)
        val synced = repository.syncGroups()
        val friends = friendsDeferred.await()
        synced.onSuccess { memberships ->
            val fresh = repository.cachedGroups().sortedByDescending { g -> g.updatedAtMs }
            val counts = fresh.associate { g ->
                g.id to repository.cachedGroupMembers(g.id).size
            }
            val freshInvites = repository.myGroupInvites().getOrNull().orEmpty()
            pingNewInvites(freshInvites)
            lastMemberships = memberships
            quietResyncAttempts = 0
            lastFriendNames = friends.associate { it.id to it.effectiveName }
            lastGroups = fresh
            lastSuccessfulSyncAtMs = System.currentTimeMillis()
            watchGroupLogs()
            _uiState.update {
                it.copy(
                    groups = fresh,
                    memberCounts = counts,
                    invites = freshInvites,
                    friends = friends,
                    isLoading = false,
                )
            }
            // Previews + pictures resolve off the main sync path (decrypts).
            refreshPreviews(fresh)
        }.onFailure { e ->
            // UX rule (user round): an EMPTY list must never surface the sync
            // banner — for someone with no groups the honest state is the
            // friendly "nothing here yet" CTA, not "couldn't sync". Real faults
            // still surface exactly where they land (chat/hub loads); with
            // cached groups the cached render already stays error-free.
            _uiState.update {
                it.copy(invites = invites, friends = friends, isLoading = false, error = null)
            }
            // One quiet self-heal so an offline app-open converges on its own:
            // the retry backs off and stops counting fresh failures only.
            if (e != null) scheduleQuietResync()
        }
    }

    private var quietResyncAttempts = 0

    /**
     * calm-empty companion: after a failed [load], retry with a growing backoff
     * (30s → 120s cap) until the next success resets the counter. Deliberately
     * SILENT — the calm empty state stays calm; this only exists so a transient
     * offline app-open heals itself.
     */
    private fun scheduleQuietResync() {
        quietResyncAttempts++
        viewModelScope.launch {
            delay(minOf(30_000L * quietResyncAttempts, 120_000L))
            load()
        }
    }

    /**
     * Throttled Daily Ups reconcile for the Chats-tab rail.
     *
     * The rail is deliberately Room-only (no server round trip at render), so
     * without this it stays stale until the Daily Ups hub happens to open.
     * Callers are the hub load (tab returns, realtime pings, quiet resyncs)
     * and the visibility ticker, so the sync is throttled within a window
     * instead of running once per pass; the hub itself still does its own full
     * refresh. Fire-and-forget: a failure leaves the cached rail intact and
     * the next window retries.
     */
    private fun syncDailyUpsThrottled() {
        if (!WhisperDailyUpsConfig.ENABLED) return
        val currentAccount = repository.myId
        if (currentAccount != lastDailyUpsAccountId) {
            lastDailyUpsAccountId = currentAccount
            lastDailyUpsSyncAtMs = 0L
        }
        val now = SystemClock.elapsedRealtime()
        // 0 means "never synced this process" — don't let a freshly booted
        // device's small uptime suppress the first reconcile (see the pure
        // helper's test).
        if (!dailyUpsSyncDue(lastDailyUpsSyncAtMs, now, DAILY_UPS_SYNC_THROTTLE_MS)) {
            return
        }
        lastDailyUpsSyncAtMs = now
        viewModelScope.launch {
            // Result-returning: failures are silent by design (see above).
            repository.syncDailyUps()
        }
    }

    /**
     * Keeps the rail converging while the Chats tab is parked on screen.
     *
     * Rides [hubVisible], so it stops the moment the section leaves
     * composition (chat push, tab switch); each tick also checks the process
     * lifecycle so a backgrounded hub is never polled. The 90 s throttle
     * still bounds actual reads, so a load + tick in the same window is one
     * reconcile.
     */
    private fun startDailyUpsTicker() {
        if (!WhisperDailyUpsConfig.ENABLED) return
        if (dailyUpsTickerJob?.isActive == true) return
        dailyUpsTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(DAILY_UPS_STRIP_TICK_MS)
                // A backgrounded hub stays composed; never poll the story
                // plane while the process is not visible.
                if (!ProcessLifecycleOwner.get().lifecycle.currentState
                        .isAtLeast(Lifecycle.State.STARTED)
                ) {
                    continue
                }
                syncDailyUpsThrottled()
            }
        }
    }

    /**
     * Debounced per-group preview refresh used by the live ping lane while the
     * hub is visible. A burst of messages collapses into one read.
     */
    private fun schedulePreviewRefresh(groupId: String) {
        if (!hubVisible || groupId.isBlank()) return
        previewRefreshJobs.remove(groupId)?.cancel()
        val job = viewModelScope.launch {
            delay(PREVIEW_REFRESH_DEBOUNCE_MS)
            refreshPreviewFor(groupId)
        }
        previewRefreshJobs[groupId] = job
        job.invokeOnCompletion {
            // ConcurrentHashMap: completion may run on any dispatcher.
            if (previewRefreshJobs[groupId] === job) previewRefreshJobs.remove(groupId)
        }
    }

    /** Recomputes ONE row's preview + unread without touching the whole hub. */
    private suspend fun refreshPreviewFor(groupId: String) {
        val g = lastGroups.firstOrNull { it.id == groupId } ?: return
        val membership = lastMemberships.firstOrNull { it.groupId == groupId }
        if (membership == null) {
            // The verified log changed shape (join/epoch) — only a full pass
            // can decrypt the new rows.
            load()
            return
        }
        val recent = repository.fetchGroupMessages(groupId, 20, membership = membership)
            .getOrNull() ?: return
        val me = repository.myId
        val mark = readStore.readAt(g.id)
        val last = recent.lastOrNull { it.vote == null && it.pollClose == null }
        val unread = repository.countGroupUnread(g.id, mark, me)
        val preview = GroupPreview(
            text = last?.let { previewText(it) }.orEmpty(),
            time = last?.createdAt.orEmpty(),
            senderName = last?.senderName.orEmpty(),
            unread = if (last == null) 0 else unread,
            hasImage = last?.image != null,
            hasPoll = last?.poll != null,
            mentionedMe = recent.any {
                me in it.mentions && it.senderId != me && it.createdAt > mark
            },
        )
        _uiState.update { it.copy(previews = it.previews + (g.id to preview)) }
    }

    /** Debounced full pass for structural events (rename/picture/roles) while visible. */
    private fun scheduleHubReload() {
        if (!hubVisible) return
        hubReloadJob?.cancel()
        hubReloadJob = viewModelScope.launch {
            delay(HUB_RELOAD_DEBOUNCE_MS)
            load()
        }
    }

    /**
     * Latest-message previews + unread counts + picture thumbs, resolved after
     * the main sync. Per-group work runs concurrently (each needs its own
     * verified sync + frame decrypts); a slow group never head-blocks the
     * rest. Failures stay silent — a row without a preview still opens.
     * Unread counts come from a decrypt-free server count (no 20-cap).
     */
    private fun refreshPreviews(groups: List<WhisperGroupEntity>) {
        viewModelScope.launch {
            val me = repository.myId
            // Reuse the memberships just verified by load()'s syncGroups() pass:
            // fetchGroupMessages/openGroupPicture would otherwise each re-fetch
            // and re-verify every group's full event log a second time.
            val memberships = lastMemberships.associateBy { it.groupId }
            // Bounded fan-out: one leg per group (network + decrypts). Unbounded
            // async over many groups is a request storm on hub open.
            val permits = kotlinx.coroutines.sync.Semaphore(4)
            val results = coroutineScope {
                groups.map { g ->
                    async {
                        permits.withPermit {
                            runCatching {
                                val recent = repository.fetchGroupMessages(
                                    g.id,
                                    20,
                                    membership = memberships[g.id],
                                ).getOrThrow()
                                val mark = readStore.readAt(g.id)
                                // Votes / poll-close rows are tally data, never a preview line.
                                val last = recent.lastOrNull { it.vote == null && it.pollClose == null }
                                val unread = repository.countGroupUnread(g.id, mark, me)
                                val preview = GroupPreview(
                                    text = last?.let { previewText(it) }.orEmpty(),
                                    time = last?.createdAt.orEmpty(),
                                    senderName = last?.senderName.orEmpty(),
                                    unread = if (last == null) 0 else unread,
                                    hasImage = last?.image != null,
                                    hasPoll = last?.poll != null,
                                    mentionedMe = recent.any {
                                        me in it.mentions && it.senderId != me && it.createdAt > mark
                                    },
                                )
                                // Picture thumb (content-guarded at merge time).
                                // Avatar uploads are immutable (a new picture is a
                                // new URL), so when the verified PICTURE event's
                                // URL is unchanged we already hold the exact
                                // bytes: skip the download. Without this every
                                // hub load re-downloaded every group avatar.
                                val pictureUrl = memberships[g.id]?.picture?.url
                                val cached = _pictures.value[g.id]
                                val bytes = if (
                                    pictureUrl != null &&
                                    cached != null &&
                                    pictureUrls[g.id] == pictureUrl
                                ) {
                                    cached
                                } else {
                                    repository.openGroupPicture(
                                        g.id,
                                        membership = memberships[g.id],
                                    ).getOrNull().also { fetched ->
                                        if (fetched != null && pictureUrl != null) {
                                            pictureUrls[g.id] = pictureUrl
                                        } else {
                                            pictureUrls.remove(g.id)
                                        }
                                    }
                                }
                                Triple(g.id, preview, bytes)
                            }.getOrNull()
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            val previews = results.associate { it.first to it.second }
            _uiState.update { it.copy(previews = previews) }
            val pics = _pictures.value.toMutableMap()
            var picsChanged = false
            results.forEach { (id, _, bytes) ->
                if (bytes != null) {
                    if (pics[id]?.contentEquals(bytes) != true) {
                        pics[id] = bytes
                        picsChanged = true
                    }
                } else if (pics.remove(id) != null) {
                    picsChanged = true
                }
            }
            // Drop thumbs for groups that left the list (evicted/kicked).
            val stalePics = pics.keys - groups.map { it.id }.toSet()
            stalePics.forEach {
                pics.remove(it)
                pictureUrls.remove(it)
                picsChanged = true
            }
            if (picsChanged) _pictures.value = pics
            Unit
        }
    }

    /**
     * Plain text only: the row renders the media icon and the localized
     * "Photo" / "Poll" label itself from [GroupPreview.hasImage]/[GroupPreview.hasPoll].
     */
    private fun previewText(m: WhisperGroupChatMessage): String = when {
        m.poll != null -> m.poll.q
        else -> m.body
    }

    /**
     * Realtime subscriptions are SELF-HEALING (same discipline as the chat
     * VM): the old `runCatching { flow.collect {} }` died silently on the
     * FIRST thrown event — one dropped channel took invite notifications (or
     * every further per-group ping) down for the whole screen's life. Loop
     * resubscribes with capped backoff; dedupe sets stop repeat pings.
     */
    private fun watchLiveForever(tag: String, block: suspend () -> Unit): Job =
        viewModelScope.launch {
            var backoff = 1_500L
            while (isActive) {
                try {
                    block()
                    backoff = 1_500L
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("WhisperGroupsVM", "$tag watcher dropped; resubscribing", e)
                }
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000L)
            }
        }

    /** Realtime invite lane: refetch + ping only genuinely new invites. */
    private fun watchInvites() {
        inviteWatchJob?.cancel()
        inviteWatchJob = watchLiveForever("invites") {
            repository.observeMyGroupInvites().collect {
                val fresh = repository.myGroupInvites().getOrNull().orEmpty()
                pingNewInvites(fresh)
                _uiState.update { it.copy(invites = fresh) }
            }
        }
    }

    private fun pingNewInvites(invites: List<GroupInviteInfo>) {
        val freshKeys = invites.map { "${it.groupId}:${it.invitedBy}" to it }.toMap()
        // Retract pings for invites that vanished (cancel/decline/join consumed).
        val gone = lastInviteKeys - freshKeys.keys
        gone.forEach { key ->
            val sep = key.indexOf(':')
            if (sep > 0) {
                val gid = key.substring(0, sep)
                val name = lastInviteNames[key].orEmpty()
                // The inviter name disambiguates the stable notif id.
                if (name.isNotBlank()) notificationManager.cancelGroupInviteNotification(gid, name)
                pingedInviteIds.remove(key)
            }
        }
        lastInviteKeys = freshKeys.keys.toSet()
        lastInviteNames = freshKeys.mapValues { it.value.invitedByName }
        invites.forEach { inv ->
            val key = "${inv.groupId}:${inv.invitedBy}"
            if (pingedInviteIds.add(key)) {
                notificationManager.showGroupInviteNotification(inv.groupId, inv.groupName, inv.invitedByName)
            }
        }
    }

    fun join(groupId: String, onJoined: (String) -> Unit = {}) {
        if (groupsSandboxActive) return
        if (groupId in _workingInvites.value) return
        _workingInvites.update { it + groupId }
        viewModelScope.launch {
            _uiState.update { it.copy(error = null) }
            repository.joinGroup(groupId)
                .onSuccess {
                    load()
                    onJoined(groupId)
                }
                .onFailure { e -> _uiState.update { it.copy(error = err(e)) } }
            _workingInvites.update { it - groupId }
        }
    }

    fun decline(groupId: String) {
        if (groupsSandboxActive) return
        if (groupId in _workingInvites.value) return
        _workingInvites.update { it + groupId }
        viewModelScope.launch {
            _uiState.update { it.copy(error = null) }
            repository.declineGroupInvite(groupId)
                .onSuccess { load() }
                .onFailure { e -> _uiState.update { it.copy(error = err(e)) } }
            _workingInvites.update { it - groupId }
        }
    }

    /** One log watcher per group: join/leave/decline pings for opted-in roles. */
    private fun watchGroupLogs() {
        val me = repository.myId
        val ids = if (me.isBlank()) emptySet() else lastMemberships.map { it.groupId }.toSet()
        // Every load used to cancel and recreate 2 realtime channels per group,
        // even when nothing about membership changed — a reconnect storm (and
        // missed events while resubscribing) on every hub refresh. Only a
        // changed SET restarts; handlers resolve the current membership, group
        // and names at event time instead of capturing a snapshot.
        val alive = logWatchJobs.isNotEmpty() && logWatchJobs.all { it.isActive }
        if (ids == watchedGroupIds && alive) return
        logWatchJobs.forEach { it.cancel() }
        watchedGroupIds = ids
        if (me.isBlank()) {
            logWatchJobs = emptyList()
            return
        }
        val defaultGroupName =
            appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_DefaultName)
        logWatchJobs = ids.flatMap { groupId ->
            listOf(
                watchLiveForever("groupl:$groupId") {
                    repository.observeGroupLog(groupId).collect { row ->
                        if (!markSeenEventOnce("evt:${row.id}")) return@collect
                        onGroupEventRow(groupId, row, me)
                    }
                },
                watchLiveForever("pings:$groupId") {
                    repository.observeGroupMessagesLive(groupId).collect { ping ->
                        if (ping.senderId == me) return@collect
                        // Votes are tally data: open chats refresh silently
                        // via load(), but they never ping (push layer agrees).
                        if (ping.kind == "vote") return@collect
                        if (!markSeenEventOnce("msg:${ping.clientId}")) return@collect
                        val group = lastGroups.firstOrNull { it.id == groupId }
                        val sender = lastFriendNames[ping.senderId]?.takeIf { it.isNotBlank() }
                        val text = if (sender != null) {
                            appContext.getString(
                                com.frerox.toolz.R.string.st_Whisper_Groups_SenderNewMessage,
                                sender,
                            )
                        } else {
                            appContext.getString(com.frerox.toolz.R.string.st_Whisper_Notif_NewMessage)
                        }
                        notificationManager.showGroupEventNotification(
                            groupId = groupId,
                            title = group?.name?.ifBlank { defaultGroupName } ?: defaultGroupName,
                            text = text,
                            dedupeKey = "msg:${ping.clientId}",
                        )
                        // A visible hub moves the row (preview + unread badge)
                        // exactly like a 1:1 chat; voting traffic stays silent.
                        schedulePreviewRefresh(groupId)
                    }
                },
            )
        }
    }

    private fun onGroupEventRow(
        groupId: String,
        row: com.frerox.toolz.data.whisper.GroupEventRow,
        me: String,
    ) {
        if (row.actor == me) return
        // Resolve the CURRENT membership: the watcher outlives individual
        // loads, so a captured snapshot could report stale admin/notif state.
        val m = lastMemberships.firstOrNull { it.groupId == groupId } ?: return
        // Structural events (rename, picture, roles, join/leave) change what
        // the hub row shows. While the tab is visible, coalesce a full pass so
        // it never goes stale; the notification below still fires per event.
        scheduleHubReload()
        val group = lastGroups.firstOrNull { it.id == groupId }
        val defaultGroupName =
            appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_DefaultName)
        val someoneName =
            appContext.getString(com.frerox.toolz.R.string.st_Whisper_SomeoneDefault)
        val groupName = group?.name?.ifBlank { defaultGroupName } ?: defaultGroupName
        val actorName = lastFriendNames[row.actor] ?: someoneName
        // Admin-action events behave like message pings: mute + self only,
        // no event-toggle gate (the manager still enforces mute/open-chat).
        when (row.type) {
            "remove", "promote", "demote", "rename", "picture", "settings", "policy" -> {
                val subjectId = row.payload.trim().trim('"').takeIf {
                    it.length >= 10 && it.all { c -> c.isLetterOrDigit() || c == '-' }
                }.orEmpty()
                val subjectName = lastFriendNames[subjectId] ?: someoneName
                val text = when (row.type) {
                    "remove" -> if (subjectId == me) {
                        appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_RemovedYou, groupName)
                    } else {
                        appContext.getString(
                            com.frerox.toolz.R.string.st_Whisper_Groups_RemovedOther, subjectName, groupName,
                        )
                    }
                    "promote" -> if (subjectId == me) {
                        appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_PromotedYou, groupName)
                    } else {
                        appContext.getString(
                            com.frerox.toolz.R.string.st_Whisper_Groups_PromotedOther, subjectName, groupName,
                        )
                    }
                    "demote" -> if (subjectId == me) {
                        appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_DemotedYou, groupName)
                    } else {
                        appContext.getString(
                            com.frerox.toolz.R.string.st_Whisper_Groups_DemotedOther, subjectName, groupName,
                        )
                    }
                    "rename" -> appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_Renamed, actorName)
                    "picture" -> appContext.getString(
                        com.frerox.toolz.R.string.st_Whisper_Groups_PictureUpdated, actorName,
                    )
                    else -> appContext.getString(
                        com.frerox.toolz.R.string.st_Whisper_Groups_SettingsUpdated, actorName,
                    )
                }
                notificationManager.showGroupEventNotification(
                    groupId = m.groupId,
                    title = groupName,
                    text = text,
                    dedupeKey = "evt:${row.id}",
                )
                return
            }
            else -> {}
        }
        val scope = when (row.type) {
            "join" -> GroupNotifScope.JOIN
            "leave" -> GroupNotifScope.LEAVE
            "decline" -> GroupNotifScope.DECLINE
            else -> return
        }
        val amOwner = group?.createdBy == me
        val amOwnerOrAdmin = amOwner || m.isAdmin(me)
        val toggleOn = notifPrefs.isEnabled(m.groupId, amOwnerOrAdmin)
        if (!shouldNotifyGroupEvent(scope, row.actor, me, amOwner, toggleOn)) return
        val text = when (scope) {
            GroupNotifScope.JOIN -> WhisperGroupNotifTemplates.joinText(actorName, groupName)
            GroupNotifScope.LEAVE -> WhisperGroupNotifTemplates.leaveText(actorName, groupName)
            GroupNotifScope.DECLINE -> WhisperGroupNotifTemplates.declineText(actorName, groupName)
        }
        notificationManager.showGroupEventNotification(
            groupId = m.groupId,
            title = groupName,
            text = text,
            dedupeKey = "evt:${row.id}",
        )
    }

    override fun onCleared() {
        inviteWatchJob?.cancel()
        logWatchJobs.forEach { it.cancel() }
        super.onCleared()
    }

    /**
     * Same-frame double-confirm guard for the create sheet: the sheet's
     * confirm button disables via `submitting` only after recomposition, so a
     * frozen frame can deliver both taps — two groups with the same name and
     * membership. Debounced on PAYLOAD identity inside a short window (never a
     * shared busy flag: `isLoading` also drives every hub reload pass), and
     * never on raw time alone: a genuinely different create (name, membership
     * or mode) also inside the window — humanly impossible, refilling the
     * sheet takes seconds — would still pass.
     */
    private var lastCreateKey: String? = null
    private var lastCreateAtMs = 0L

    fun create(
        name: String,
        memberIds: List<String>,
        inviteAdminsOnly: Boolean,
        pictureBytes: ByteArray? = null,
        pictureMime: String = "image/jpeg",
    ) {
        // DEV-SPOOF: creating a group is a real server write — refused here.
        if (groupsSandboxActive) {
            _uiState.update {
                it.copy(error = "Sandbox active — groups are disabled.")
            }
            return
        }
        val key = "$name\u0000${memberIds.sorted().joinToString("\u0000")}\u0000$inviteAdminsOnly"
        val now = System.currentTimeMillis()
        if (key == lastCreateKey && now - lastCreateAtMs < 2_000) return
        lastCreateKey = key
        lastCreateAtMs = now
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val created = repository.createGroup(name, memberIds, inviteAdminsOnly)
            created.onSuccess { creation ->
                val groupId = creation.groupId
                // Picture is best-effort after the group exists (needs the id);
                // a picture failure must not lose the created group.
                val pictureFailed = pictureBytes?.let {
                    repository.setGroupPicture(groupId, it, pictureMime).isFailure
                } == true
                load()
                // Failures ride `notice`, NOT `error`: `load()`'s every pass
                // clears `error` (single-flight queued re-runs included), which
                // used to wipe the warn before it ever rendered. Notice
                // self-clears in the UI and is untouched by load().
                val notice = when {
                    creation.failedInvites.isNotEmpty() -> appContext.getString(
                        com.frerox.toolz.R.string.st_Whisper_Groups_InviteFailSome,
                        creation.failedInvites.size,
                        memberIds.filter { it != repository.myId }.distinct().size,
                    )
                    pictureFailed -> appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_PictureWarn)
                    else -> null
                }
                _uiState.update {
                    it.copy(
                        createdGroupId = groupId,
                        notice = notice,
                    )
                }
            }
            created.onFailure { e ->
                _uiState.update { it.copy(isLoading = false, error = err(e)) }
            }
        }
    }

    fun consumeCreated() {
        _uiState.update { it.copy(createdGroupId = null) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    /** Swipe-to-mute toggle for one group row (shared mute store). */
    fun toggleMute(groupId: String) {
        if (groupsSandboxActive) return
        if (groupId.isBlank()) return
        val key = WhisperGroupChatViewModel.muteKey(groupId)
        if (mutePrefs.isMuted(key)) mutePrefs.unmuteUser(key) else mutePrefs.muteUser(key)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun err(e: Throwable?): String =
        com.frerox.toolz.data.whisper.groupErrorText(appContext, e)

    private companion object {
        /** Ping dedupe cap (see [seenEventIds]); trimmed to half when exceeded. */
        const val MAX_SEEN_NOTIF_KEYS = 2_000

        /** A burst of messages in one group is one preview read. */
        const val PREVIEW_REFRESH_DEBOUNCE_MS = 700L

        /** A burst of structural events is one full hub pass. */
        const val HUB_RELOAD_DEBOUNCE_MS = 1_200L

        /**
         * The rail's server reconcile is expensive (paged story reads + sweep
         * ping), so a hub pass at most once per window; the hub's own refresh
         * is unaffected.
         */
        const val DAILY_UPS_SYNC_THROTTLE_MS = 90_000L

        /** While the Chats tab is on screen, re-check the rail this often. */
        const val DAILY_UPS_STRIP_TICK_MS = 120_000L
    }
}

/**
 * Pure throttle decision for the Chats-tab rail's Daily Ups reconcile.
 *
 * [lastAtMs] of `0` means "never synced this process" and always passes, so a
 * device that just booted cannot skip its first reconcile because uptime is
 * shorter than the window. A clock reading before the anchor (only possible
 * across a clock source change) rejects rather than wedging the throttle open.
 */
internal fun dailyUpsSyncDue(lastAtMs: Long, nowMs: Long, windowMs: Long): Boolean =
    lastAtMs == 0L || nowMs - lastAtMs >= windowMs
