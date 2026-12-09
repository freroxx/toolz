/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.whisper

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.R
import com.frerox.toolz.data.whisper.WhisperGroupMembership
import com.frerox.toolz.data.whisper.WhisperGroupNotifPrefs
import com.frerox.toolz.data.whisper.WhisperMutePreferences
import com.frerox.toolz.data.whisper.WhisperProfile
import com.frerox.toolz.data.whisper.WhisperRepository
import com.frerox.toolz.data.whisper.inviteGroupMember
import com.frerox.toolz.data.whisper.blockUser
import com.frerox.toolz.data.whisper.cachedGroups
import com.frerox.toolz.data.whisper.cancelGroupInvite
import com.frerox.toolz.data.whisper.demoteGroupMember
import com.frerox.toolz.data.whisper.disbandGroup
import com.frerox.toolz.data.whisper.transferGroupOwnership
import com.frerox.toolz.data.whisper.updateGroupSettings
import com.frerox.toolz.data.whisper.GroupJoinRequest
import com.frerox.toolz.data.whisper.approveGroupJoinRequest
import com.frerox.toolz.data.whisper.denyGroupJoinRequest
import com.frerox.toolz.data.whisper.fetchGroupMessages
import com.frerox.toolz.data.whisper.friendNameMap
import com.frerox.toolz.data.whisper.getFriends
import com.frerox.toolz.data.whisper.observeGroupJoinRequests
import com.frerox.toolz.data.whisper.pendingGroupJoinRequests
import com.frerox.toolz.data.whisper.openGroupImage
import com.frerox.toolz.data.whisper.groupsEnabled
import com.frerox.toolz.data.whisper.leaveGroup
import com.frerox.toolz.data.whisper.openGroupPicture
import com.frerox.toolz.data.whisper.promoteGroupMember
import com.frerox.toolz.data.whisper.removeGroupMember
import com.frerox.toolz.data.whisper.renameGroup
import com.frerox.toolz.data.whisper.setGroupPicture
import com.frerox.toolz.data.whisper.syncGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Phase-2 groups: group info + admin controls (members, roles, invites,
 * rename, mute, leave, block-a-member). Every op re-syncs the verified log.
 */
@HiltViewModel
class WhisperGroupInfoViewModel @Inject constructor(
    private val repository: WhisperRepository,
    private val mutePrefs: WhisperMutePreferences,
    private val notifPrefs: WhisperGroupNotifPrefs,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    // DEV-SPOOF: gates every group-info lane while the Whisper sandbox is on.
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** Cheap synchronous sandbox check for the guards below. */
    val groupInfoSandboxActive: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.WHISPER)

    val groupId: String = savedStateHandle.get<String>("groupId").orEmpty()

    data class MemberEntry(
        val userId: String,
        val name: String,
        val role: String,
        val isMe: Boolean,
        val profile: com.frerox.toolz.data.whisper.WhisperProfile? = null,
    )

    data class UiState(
        val membership: WhisperGroupMembership? = null,
        val members: List<MemberEntry> = emptyList(),
        val pending: List<MemberEntry> = emptyList(),
        val myId: String = "",
        val amOwner: Boolean = false,
        /** True when I'm the only member left: disband replaces leave. */
        val canDisband: Boolean = false,
        val isMuted: Boolean = false,
        /** Mute expiry epoch-ms (Long.MAX_VALUE = forever, 0 = not muted). */
        val mutedUntilMs: Long = 0L,
        /** Effective group-notifications toggle (role default until overridden). */
        val notifOn: Boolean = true,
        val pictureBytes: ByteArray? = null,
        /** Inbound join requests (admins review; empty for members). */
        val requests: List<GroupJoinRequest> = emptyList(),
        /** Shared-photo refs for the gallery (bytes load lazily per thumb). */
        val gallery: List<GalleryItem> = emptyList(),
        val galleryBytes: Map<String, ByteArray> = emptyMap(),
        /** Thumb rows whose bytes FAILED (broken-cell marker + tap-to-retry). */
        val galleryFailedIds: Set<String> = emptySet(),
        /** True when the gallery LIST itself failed to load (honest empty state). */
        val galleryLoadFailed: Boolean = false,
        val isLoading: Boolean = true,
        val isWorking: Boolean = false,
        val left: Boolean = false,
        /** True when the event log carries an unverifiable event (banner). */
        val degraded: Boolean = false,
        val error: String? = null,
    ) {
        // ByteArray breaks data-class equals, so compare content explicitly.
        // Every field must take part: StateFlow drops "equal" updates, so a
        // field missing here (picture, requests, gallery) would never reach the UI.
        override fun equals(other: Any?): Boolean = other is UiState &&
            membership == other.membership && members == other.members &&
            pending == other.pending && myId == other.myId && amOwner == other.amOwner &&
            canDisband == other.canDisband &&
            isMuted == other.isMuted && mutedUntilMs == other.mutedUntilMs && notifOn == other.notifOn &&
            pictureBytes.contentEquals(other.pictureBytes) &&
            requests == other.requests && gallery == other.gallery &&
            galleryBytes.keys == other.galleryBytes.keys &&
            galleryFailedIds == other.galleryFailedIds &&
            galleryLoadFailed == other.galleryLoadFailed &&
            isLoading == other.isLoading && isWorking == other.isWorking &&
            left == other.left && degraded == other.degraded && error == other.error
        override fun hashCode(): Int = membership.hashCode()
    }

    private val _uiState = MutableStateFlow(
        UiState(isMuted = mutePrefs.isMuted(WhisperGroupChatViewModel.muteKey(groupId))),
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var requestWatch: kotlinx.coroutines.Job? = null

    /** [android.os.SystemClock.elapsedRealtime] of the last [load] start. */
    private var lastLoadStartedAtMs = 0L

    /**
     * Resident decrypted gallery thumbs, true (access-order) LRU bounded two ways.
     *
     * The gallery lists the newest 100 photos and each opened thumb used to stay
     * in `galleryBytes` for the screen's lifetime — up to ~100 decrypted photos
     * resident at once once the user scrolled the grid (a real OOM on low-RAM
     * devices). The disk cache still holds them, so an evicted thumb re-opens
     * from disk instead of the network when it scrolls back into view.
     */
    private val galleryLru = object : java.util.LinkedHashMap<String, ByteArray>(16, 0.75f, true) {}
    private var galleryLruBytes = 0L

    init {
        // DEV-SPOOF: no real group sync or request watcher in sandbox.
        if (groupInfoSandboxActive) {
            _uiState.update { it.copy(isLoading = false) }
        } else if (groupsEnabled() && groupId.isNotBlank()) {
            load()
            requestWatch = viewModelScope.launch {
                runCatching { repository.observeGroupJoinRequests(groupId).collect { loadRequests() } }
            }
        }
    }

    override fun onCleared() {
        requestWatch?.cancel()
        super.onCleared()
    }

    fun load() {
        // DEV-SPOOF: fixture info screen never syncs the real group.
        if (groupInfoSandboxActive) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        lastLoadStartedAtMs = android.os.SystemClock.elapsedRealtime()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val me = repository.myId
            val membership = repository.syncGroup(groupId)
            membership.onSuccess { m ->
                val names = repository.friendNameMap()
                val muteKey = WhisperGroupChatViewModel.muteKey(groupId)
                val youLabel = appContext.getString(R.string.st_Whisper_You)
                val memberLabel = appContext.getString(R.string.st_Whisper_Groups_Member)
                _uiState.update {
                    it.copy(
                        membership = m,
                        members = m.members.entries.map { (uid, role) ->
                            MemberEntry(
                                userId = uid,
                                name = if (uid == me) youLabel else names[uid] ?: memberLabel,
                                role = role.wire,
                                isMe = uid == me,
                            )
                        }.sortedWith(compareBy({ it.role != "admin" }, { it.name })),
                        pending = m.pendingInvites.sorted().map { uid ->
                            MemberEntry(
                                userId = uid,
                                name = names[uid] ?: memberLabel,
                                role = "invited",
                                isMe = false,
                            )
                        },
                        myId = me,
                        amOwner = m.policy.ownerId == me,
                        canDisband = m.members.size <= 1 && m.isMember(me),
                        mutedUntilMs = mutePrefs.mutedUntilMs(muteKey),
                        notifOn = notifPrefs.isEnabled(
                            groupId,
                            (m.policy.ownerId == me) || m.isAdmin(me),
                        ),
                        isLoading = false,
                        isWorking = false,
                        degraded = m.degraded,
                    )
                }
                loadPicture(m)
                loadRequests()
                launch {
                    val allIds = (m.members.keys + m.pendingInvites).distinct()
                    if (allIds.isNotEmpty()) {
                        runCatching { repository.batchProfilesById(allIds) }
                            .onSuccess { (_, fetched) ->
                                if (fetched.isNotEmpty()) {
                                    _uiState.update { st ->
                                        st.copy(
                                            members = st.members.map { it.copy(profile = fetched[it.userId] ?: it.profile) },
                                            pending = st.pending.map { it.copy(profile = fetched[it.userId] ?: it.profile) },
                                        )
                                    }
                                }
                            }
                    }
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isLoading = false, isWorking = false, error = err(e),
                        // Gone = removed or disbanded: the whole surface is
                        // dead, so reuse the existing `left` exit path.
                        left = isGoneError(e),
                    )
                }
            }
        }
    }

    /**
     * Reloads the verified membership when the screen resumes — returning from
     * the permissions editor (or a system round-trip) must show the saved
     * policy, not the snapshot taken when the info screen first opened.
     * Debounced so the initial ON_RESUME right after [init] does not double-fetch.
     */
    fun refreshOnResume() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastLoadStartedAtMs < 1_000L) return
        if (_uiState.value.isWorking) return
        load()
    }

    /** True when the group is gone (I was removed, or it was disbanded). */
    private fun isGoneError(e: Throwable?): Boolean {
        val res = com.frerox.toolz.data.whisper.mapGroupError(e?.message)
        return res == R.string.st_Whisper_Groups_ErrNotMember ||
            res == R.string.st_Whisper_Groups_ErrGone
    }

    /**
     * Same-frame double-tap guard for EVERY structural/signed write. Two taps
     * inside one frame both observe the old `isWorking = false`, so the check
     * must live inside the VM (UI gating alone cannot close the race).
     * Returns false and does nothing when a write is already in flight.
     */
    private fun beginWork(): Boolean {
        // DEV-SPOOF: every structural write funnels through here — refused
        // wholesale while the sandbox is on.
        if (groupInfoSandboxActive) return false
        if (_uiState.value.isWorking) return false
        _uiState.update { it.copy(isWorking = true, error = null) }
        return true
    }

    private fun work(block: suspend () -> Result<Unit>) {
        if (!beginWork()) return
        viewModelScope.launch {
            block().onSuccess { load() }.onFailure { e ->
                _uiState.update { it.copy(isWorking = false, error = err(e)) }
            }
        }
    }

    private fun err(e: Throwable?): String =
        com.frerox.toolz.data.whisper.groupErrorText(appContext, e)

    fun addMember(userId: String) = work({ repository.inviteGroupMember(groupId, userId) })

    /** Invites several friends in one go (single reload + single summary error). */
    fun addMembers(userIds: List<String>) {
        val ids = userIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return
        if (!beginWork()) return
        viewModelScope.launch {
            var failed = 0
            ids.forEach { uid ->
                if (repository.inviteGroupMember(groupId, uid).isFailure) failed++
            }
            if (failed > 0) {
                _uiState.update {
                    it.copy(
                        isWorking = false,
                        error = if (failed == ids.size) appContext.getString(R.string.st_Whisper_Groups_InviteFailAll)
                        else appContext.getString(R.string.st_Whisper_Groups_InviteFailSome, failed, ids.size),
                    )
                }
                load()
            } else {
                load()
            }
        }
    }
    fun removeMember(userId: String) = work({ repository.removeGroupMember(groupId, userId) })
    fun promoteMember(userId: String) = work({ repository.promoteGroupMember(groupId, userId) })
    fun rename(name: String) = work({ repository.renameGroup(groupId, name) })
    fun blockMember(userId: String) = work({ repository.blockUser(userId) })
    fun cancelInvite(userId: String) = work({ repository.cancelGroupInvite(groupId, userId) })
    fun demoteMember(userId: String) = work({ repository.demoteGroupMember(groupId, userId) })
    fun transferOwnership(userId: String) = work({ repository.transferGroupOwnership(groupId, userId) })

    /** Admin-only send toggle, member-edit flag and/or description (null = unchanged). */
    fun saveSettings(
        adminOnlySend: Boolean? = null,
        description: String? = null,
        editMembers: Boolean? = null,
    ) = work({ repository.updateGroupSettings(groupId, adminOnlySend, description, editMembers) })

    private fun loadRequests() {
        if (groupInfoSandboxActive) return
        viewModelScope.launch {
            val reqs = repository.pendingGroupJoinRequests(groupId).getOrNull().orEmpty()
            _uiState.update { it.copy(requests = reqs) }
        }
    }

    fun approveRequest(userId: String) {
        if (!beginWork()) return
        viewModelScope.launch {
            repository.approveGroupJoinRequest(groupId, userId)
                .onSuccess {
                    _uiState.update { it.copy(isWorking = false) }
                    load()
                }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    fun denyRequest(userId: String) {
        if (!beginWork()) return
        viewModelScope.launch {
            repository.denyGroupJoinRequest(groupId, userId)
                .onSuccess {
                    _uiState.update { it.copy(isWorking = false) }
                    loadRequests()
                }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    /** Report = block the member 1:1-wide, then leave the group. */
    fun reportMember(userId: String) {
        if (!beginWork()) return
        viewModelScope.launch {
            // Fail-closed BEFORE blocking: a last-admin leave would fail after
            // the block already landed, stranding a block with no exit.
            val m = repository.syncGroup(groupId).getOrNull()
            val me = repository.myId
            if (m != null && m.isAdmin(me) && m.admins.size <= 1) {
                _uiState.update {
                    it.copy(
                        isWorking = false,
                        error = appContext.getString(com.frerox.toolz.R.string.st_Whisper_Groups_ErrLastAdmin),
                    )
                }
                return@launch
            }
            repository.blockUser(userId)
                .onSuccess {
                    repository.leaveGroup(groupId)
                        .onSuccess { _uiState.update { it.copy(isWorking = false, left = true) } }
                        .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
                }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    fun setPicture(bytes: ByteArray, mime: String) {
        if (!beginWork()) return
        viewModelScope.launch {
            repository.setGroupPicture(groupId, bytes, mime)
                .onSuccess { load() }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    /** URL of the picture whose bytes are already in the state (uploads are
     *  immutable: a new picture is a new URL). */
    private var loadedPictureUrl: String? = null

    private fun loadPicture(membership: WhisperGroupMembership) {
        viewModelScope.launch {
            val url = membership.picture?.url
            val current = _uiState.value.pictureBytes
            // An unchanged verified picture needs no second download — the
            // bytes in state are exactly these. Passing the synced membership
            // also avoids re-fetching and re-verifying the whole event log a
            // second time on every info-screen load.
            if (url != null && loadedPictureUrl == url && current != null) return@launch
            val bytes = repository.openGroupPicture(groupId, membership).getOrNull()
            if (bytes != null) {
                loadedPictureUrl = url
                _uiState.update { it.copy(pictureBytes = bytes) }
            }
            // A transient download failure keeps the previous avatar instead of
            // blanking the hero (the opens are idempotent; a later load retries).
        }
    }

    fun toggleNotif() {
        if (groupInfoSandboxActive) return
        val cur = _uiState.value
        val next = !cur.notifOn
        notifPrefs.setEnabled(groupId, next)
        _uiState.update { it.copy(notifOn = next) }
    }

    fun leave() {
        if (!beginWork()) return
        viewModelScope.launch {
            repository.leaveGroup(groupId)
                .onSuccess { _uiState.update { it.copy(isWorking = false, left = true) } }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    /** Deletes the whole group (last-member-only, server-enforced). */
    fun disband() {
        if (!beginWork()) return
        viewModelScope.launch {
            repository.disbandGroup(groupId)
                .onSuccess { _uiState.update { it.copy(isWorking = false, left = true) } }
                .onFailure { e -> _uiState.update { it.copy(isWorking = false, error = err(e)) } }
        }
    }

    fun toggleMute() {
        if (groupInfoSandboxActive) return
        val key = WhisperGroupChatViewModel.muteKey(groupId)
        if (mutePrefs.isMuted(key)) mutePrefs.unmuteUser(key) else mutePrefs.muteUser(key)
        _uiState.update { it.copy(isMuted = mutePrefs.isMuted(key), mutedUntilMs = mutePrefs.mutedUntilMs(key)) }
    }

    /** Mutes for a duration (Long.MAX_VALUE = forever). */
    fun muteFor(durationMs: Long) {
        if (groupInfoSandboxActive) return
        val key = WhisperGroupChatViewModel.muteKey(groupId)
        val until = if (durationMs == Long.MAX_VALUE) Long.MAX_VALUE else System.currentTimeMillis() + durationMs
        mutePrefs.muteUser(key, until)
        _uiState.update { it.copy(isMuted = true, mutedUntilMs = until) }
    }

    data class GalleryItem(
        val rowId: String,
        val ref: com.frerox.toolz.data.whisper.GroupImageRef,
        val caption: String,
    )

    /** Loads shared-photo refs (newest 100 rows); bytes stay lazy per thumb. */
    fun loadGallery() {
        if (groupInfoSandboxActive) return
        viewModelScope.launch {
            // Reuse the membership the screen already verified: without it this
            // call re-fetches and re-verifies the whole signed event log just to
            // read message rows (the gallery opens from an already-loaded screen).
            val membership = _uiState.value.membership
            val res = repository.fetchGroupMessages(groupId, 100, membership = membership)
            val items = res.getOrNull().orEmpty()
                .filter { it.image != null }
                .map { GalleryItem(rowId = it.id, ref = it.image!!, caption = it.body) }
            // A deleted message must not leave its decrypted bytes (or its
            // failed-cell marker) resident: prune everything the fresh list
            // no longer contains before publishing.
            pruneGalleryTo(items.mapTo(HashSet()) { it.rowId })
            // List failure must be distinguishable from "no shared photos" — the
            // dialog renders an honest Retry empty state instead (7.18 pattern).
            _uiState.update { it.copy(gallery = items, galleryLoadFailed = res.isFailure) }
        }
    }

    private fun pruneGalleryTo(keep: Set<String>) {
        val stale = galleryLru.keys.filterNot { it in keep }
        if (stale.isNotEmpty()) {
            stale.forEach { galleryLru.remove(it)?.let { b -> galleryLruBytes -= b.size.toLong() } }
            if (galleryLruBytes < 0L) galleryLruBytes = 0L
            publishGalleryBytes()
        }
        _uiState.update { st ->
            val failed = st.galleryFailedIds.filterTo(HashSet()) { it in keep }
            if (failed.size == st.galleryFailedIds.size) st else st.copy(galleryFailedIds = failed)
        }
    }

    fun loadGalleryImage(item: GalleryItem) {
        if (groupInfoSandboxActive) return
        // Access-order touch: keep what the user is actually looking at.
        if (galleryLru[item.rowId] != null) return
        viewModelScope.launch {
            val bytes = repository.openGroupImage(item.ref, "gmsg:${item.rowId}").getOrNull()
            if (bytes != null) {
                // The list may have been reloaded while this thumb downloaded
                // (the message was deleted): never resurrect a row the fresh
                // list no longer contains.
                if (_uiState.value.gallery.any { it.rowId == item.rowId }) {
                    rememberGalleryBytes(item.rowId, bytes)
                }
            } else {
                // Thumb failure must not spin forever (chat-bubble failed branch parity):
                // mark the cell broken; tapping it retries.
                _uiState.update { it.copy(galleryFailedIds = it.galleryFailedIds + item.rowId) }
            }
        }
    }

    private fun rememberGalleryBytes(rowId: String, bytes: ByteArray) {
        galleryLru.remove(rowId)?.let { galleryLruBytes -= it.size.toLong() }
        galleryLru[rowId] = bytes
        galleryLruBytes += bytes.size.toLong()
        val iterator = galleryLru.entries.iterator()
        while ((galleryLru.size > MAX_GALLERY_THUMB_ENTRIES ||
                galleryLruBytes > MAX_GALLERY_THUMB_BYTES) && iterator.hasNext()
        ) {
            val eldest = iterator.next()
            iterator.remove()
            galleryLruBytes -= eldest.value.size.toLong()
        }
        if (galleryLruBytes < 0L) galleryLruBytes = 0L
        publishGalleryBytes()
    }

    private fun publishGalleryBytes() {
        _uiState.update { it.copy(galleryBytes = java.util.LinkedHashMap(galleryLru)) }
    }

    /** Frees every resident thumb when the gallery dialog closes. */
    fun clearGalleryCache() {
        if (galleryLru.isEmpty()) return
        galleryLru.clear()
        galleryLruBytes = 0L
        publishGalleryBytes()
    }

    fun retryGalleryItem(item: GalleryItem) {
        _uiState.update { it.copy(galleryFailedIds = it.galleryFailedIds - item.rowId) }
        loadGalleryImage(item)
    }

    fun loadFriends(onResult: (List<WhisperProfile>, Boolean) -> Unit) {
        // DEV-SPOOF: fixture friends only — no real roster fetch in sandbox.
        if (groupInfoSandboxActive) {
            onResult(com.frerox.toolz.data.developer.FakeWhisperSandbox.friends(), false)
            return
        }
        viewModelScope.launch {
            val res = repository.getFriends()
            // Failure/empty distinction (7.18 pattern): a network blip must not
            // present as "add friends first" — the sheet shows an honest Retry.
            onResult(res.getOrNull().orEmpty(), res.isFailure)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}

/**
 * Resident gallery thumbs are bounded both by entry count (the grid shows 9 at
 * once on a phone) and by bytes, because a single decrypted photo can be
 * hundreds of KB and the list holds up to 100 refs.
 */
private const val MAX_GALLERY_THUMB_ENTRIES = 12
private const val MAX_GALLERY_THUMB_BYTES = 8L * 1024 * 1024

