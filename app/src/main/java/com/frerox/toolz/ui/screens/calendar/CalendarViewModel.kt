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

package com.frerox.toolz.ui.screens.calendar

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.frerox.toolz.data.ai.AiConfig
import com.frerox.toolz.data.ai.AiSettingsManager
import com.frerox.toolz.data.ai.ChatRepository
import com.frerox.toolz.data.calendar.*
import com.frerox.toolz.data.todo.TaskEntry
import com.frerox.toolz.util.CalendarAlarmScheduler
import com.frerox.toolz.util.TaskAlarmScheduler
import com.frerox.toolz.worker.CalendarAutoSyncWorker
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import com.frerox.toolz.data.developer.FakeTasksSandbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

// ─────────────────────────────────────────────────────────────
//  Constants
// ─────────────────────────────────────────────────────────────

private const val TAG = "CalendarViewModel"

private const val MAX_YEARS_IN_PAST   = 1
private const val MAX_YEARS_IN_FUTURE = 5

object ReminderPref {
    const val ALWAYS = "ALWAYS"
    const val YES    = "YES"
    const val NOPE   = "NOPE"
    const val ASK    = "ASK"
}

// ─────────────────────────────────────────────────────────────
//  UI State
// ─────────────────────────────────────────────────────────────

data class CalendarUiState(
    val events: List<EventEntry>         = emptyList(),
    val tasks: List<TaskEntry>           = emptyList(),
    val selectedDate: Long               = System.currentTimeMillis(),
    val isAcademicMode: Boolean          = false,
    val isLoading: Boolean               = false,
    val isScanning: Boolean              = false,
    val offlineModeEnabled: Boolean      = false,
    val syncResults: List<SyncResult>    = emptyList(),
    val errorMessage: String?            = null,
    val availableConfigs: List<AiConfig> = emptyList(),
    val currentConfig: String            = "",
    val attachedImage: Bitmap?           = null,
    val aiReminderPreference: String     = ReminderPref.ASK,
    /**
     * Preserved when the AI parse fails so [retryWithRawJson] can
     * include the bad response in a self-correction follow-up.
     */
    val rawAiFailureResponse: String?    = null,
    /**
     * The original user prompt, kept so a retry can re-include it
     * alongside the bad raw JSON for better self-correction context.
     */
    val lastUserPrompt: String           = "",
    // Calendar Settings & Sync
    val autoSyncEnabled: Boolean         = false,
    val autoSyncIntervalHours: Int       = 6,
    val firstDayOfWeek: Int              = Calendar.MONDAY,
    val showWeekNumbers: Boolean         = false,
    val calDavAccounts: List<CalDavSyncClient.CalDavAccount> = emptyList(),
    val phoneCalendars: List<PhoneCalendarImporter.PhoneCalendar> = emptyList(),
    val selectedPhoneCalendarIds: Set<Long> = emptySet(),
    val userCalendars: List<UserCalendar> = CalendarSyncSettingsRepository.DEFAULT_CALENDARS,
    val lastSyncMs: Long                 = 0L,
    val isSyncing: Boolean               = false,
    val settingsMessage: String?         = null,
)

// ─────────────────────────────────────────────────────────────
//  ViewModel
// ─────────────────────────────────────────────────────────────

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: EventRepository,
    private val chatRepository: ChatRepository,
    private val aiSettingsManager: AiSettingsManager,
    private val syncUseCase: SyncImageToCalendarUseCase,
    private val alarmScheduler: CalendarAlarmScheduler,
    private val taskAlarmScheduler: TaskAlarmScheduler,
    private val settingsRepository: com.frerox.toolz.data.settings.SettingsRepository,
    private val moshi: Moshi,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
    private val phoneImporter: PhoneCalendarImporter,
    private val calDavClient: CalDavSyncClient,
    private val calendarSyncSettings: CalendarSyncSettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    // DEV-SPOOF: the calendar half of Tasks runs on the RAM fixture — event
    // and dated-task streams swap at the source; nothing is written to Room
    // and no reminder alarms are ever scheduled while demo is armed.
    private val TASKS = com.frerox.toolz.data.developer.DevToolId.TASKS
    private val gateActive = gate.active(TASKS)

    private val _uiState = MutableStateFlow(CalendarUiState())

    /** DEV-SPOOF: event source swap — fixture list keeps expandForUi semantics. */
    private val eventsSrc: Flow<List<EventEntry>> = combine(
        repository.getAllEvents(),
        com.frerox.toolz.data.developer.FakeTasksSandbox.fixtureEvents,
        gateActive,
    ) { real, fixture, demo ->
        if (demo) EventRepository.expandForUi(fixture) else EventRepository.expandForUi(real)
    }

    /** DEV-SPOOF: dated tasks come from the same fixture the todo board mutates. */
    private val tasksSrc: Flow<List<TaskEntry>> = combine(
        repository.getTasksWithDueDate(),
        com.frerox.toolz.data.developer.FakeTasksSandbox.activeTasks,
        gateActive,
    ) { real, fixture, demo ->
        if (demo) fixture.filter { it.dueDate != null } else real
    }

    // ── AI config flow — loaded once on IO, not re-read on every DB event ─
    /**
     * Emits the current AI config label whenever [_uiState] changes in a way
     * that could affect the selected config (e.g. after [switchAiConfig]).
     *
     * Runs on [Dispatchers.IO] so SharedPreferences reads never block the
     * main thread.
     */
    private val _configFlow: Flow<Triple<List<AiConfig>, String, String>> = _uiState
        .map { it.currentConfig }           // only recompute when the config name changes
        .distinctUntilChanged()
        .map {
            withContext(Dispatchers.IO) {
                val configs         = aiSettingsManager.getSavedConfigs()
                val currentProvider = aiSettingsManager.getAiProvider() ?: "Gemini"
                val currentModel    = aiSettingsManager.getSelectedModel()
                val currentKey      = aiSettingsManager.getRawApiKey(currentProvider)
                val matchedName     = configs.find {
                    it.provider == currentProvider &&
                            it.model == currentModel &&
                            it.apiKey == currentKey
                }?.name ?: currentProvider
                Triple(configs, matchedName, currentProvider)
            }
        }

    /** Public immutable state combining DB streams + internal state + config. */
    val uiState: StateFlow<CalendarUiState> = combine(
        // FIX (recurrence): expand occurrence copies so yearly/monthly/daily series
        // appear outside their template year. Non-recurring rows pass through
        // untouched; lists key rows by occurrenceKey (see EventRepository).
        eventsSrc,
        tasksSrc,
        settingsRepository.offlineModeEnabled,
        _uiState,
        _configFlow,
    ) { events, tasks, offline, internal, (configs, matchedName, _) ->

        val filteredEvents = if (internal.isAcademicMode) {
            events.filter { it.eventType == "EXAM" || it.eventType == "EVALUATION" }
        } else {
            events
        }

        internal.copy(
            events           = filteredEvents,
            tasks            = tasks,
            offlineModeEnabled = offline,
            availableConfigs = configs,
            currentConfig    = matchedName,
        )
    }.stateIn(
        scope        = viewModelScope,
        started      = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(),
    )

    init {
        viewModelScope.launch {
            calendarSyncSettings.autoSyncEnabled.collect { v -> _uiState.update { it.copy(autoSyncEnabled = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.autoSyncIntervalHours.collect { v -> _uiState.update { it.copy(autoSyncIntervalHours = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.firstDayOfWeek.collect { v -> _uiState.update { it.copy(firstDayOfWeek = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.showWeekNumbers.collect { v -> _uiState.update { it.copy(showWeekNumbers = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.calDavAccounts.collect { v -> _uiState.update { it.copy(calDavAccounts = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.selectedPhoneCalendarIds.collect { v -> _uiState.update { it.copy(selectedPhoneCalendarIds = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.userCalendars.collect { v -> _uiState.update { it.copy(userCalendars = v) } }
        }
        viewModelScope.launch {
            calendarSyncSettings.lastSyncMs.collect { v -> _uiState.update { it.copy(lastSyncMs = v) } }
        }
    }

    // ─────────────────────────────────────────────────────────
    //  Date navigation
    // ─────────────────────────────────────────────────────────

    fun onDateSelected(timestamp: Long) {
        _uiState.update { it.copy(selectedDate = timestamp) }
    }

    fun setDate(year: Int, month: Int) {
        _uiState.update {
            // CAL-P0-02: DAY=1 first, then set, then clamp (delegated for testability).
            it.copy(
                selectedDate = com.frerox.toolz.util.CalendarUtils.setYearMonthClamped(
                    it.selectedDate, year, month
                )
            )
        }
    }

    fun nextMonth() {
        _uiState.update {
            // CAL-P0-02: Jan-31 +1mo -> Feb-28, never Mar-03.
            it.copy(selectedDate = com.frerox.toolz.util.CalendarUtils.addMonthsClamped(it.selectedDate, 1))
        }
    }

    fun previousMonth() {
        _uiState.update {
            it.copy(selectedDate = com.frerox.toolz.util.CalendarUtils.addMonthsClamped(it.selectedDate, -1))
        }
    }

    fun goToToday() {
        _uiState.update { it.copy(selectedDate = System.currentTimeMillis()) }
    }

    // ─────────────────────────────────────────────────────────
    //  UI toggles
    // ─────────────────────────────────────────────────────────

    fun toggleAcademicMode() {
        _uiState.update { it.copy(isAcademicMode = !it.isAcademicMode) }
    }

    fun setAttachedImage(bitmap: Bitmap?) {
        _uiState.update { it.copy(attachedImage = bitmap) }
    }

    fun setAiReminderPreference(pref: String) {
        _uiState.update { it.copy(aiReminderPreference = pref) }
    }

    fun switchAiConfig(config: AiConfig) {
        // DEV-SPOOF: never rewrite the real AI prefs from the sandbox sheet.
        if (gate.sandboxed(TASKS)) return
        aiSettingsManager.applyConfig(config)
        // Trigger _configFlow by updating currentConfig; the flow will read the
        // new settings from disk and update availableConfigs + currentConfig.
        _uiState.update { it.copy(currentConfig = config.name) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, rawAiFailureResponse = null) }
    }

    // ─────────────────────────────────────────────────────────
    //  AI prompt processing
    // ─────────────────────────────────────────────────────────

    /**
     * Send [prompt] (and optionally an attached image) to the AI and parse
     * the returned JSON into a list of [SyncResult]s for the user to confirm.
     *
     * @param prompt       What the user typed in the AI sheet.
     * @param retryRawJson Non-null when this is an automatic retry after a
     *                     parse failure; the bad JSON is embedded in the
     *                     follow-up so the model can self-correct.
     */
    fun processAiPrompt(prompt: String, retryRawJson: String? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading            = true,
                    isScanning           = true,
                    errorMessage         = null,
                    rawAiFailureResponse = null,
                    lastUserPrompt       = prompt.ifBlank { it.lastUserPrompt },
                )
            }

            // CAL-P1-02.6: offline gate — never surface raw network errors in offline mode.
            if (_uiState.value.offlineModeEnabled) {
                handleAiFailure("Offline mode is on — AI parsing isn't available. Add the event manually.")
                return@launch
            }

            // The Calendar sandbox never calls a live model — honest refusal,
            // and the attached image is never uploaded anywhere.
            if (gate.sandboxed(TASKS)) {
                handleAiFailure("The Calendar sandbox is on — AI parsing needs a live, networked model. Use Add event to put fixture entries on the calendar instead.")
                return@launch
            }

            // CAL-P1-02: prompt needs existing events; fetch once on IO (not per emission).
            val existing: List<EventEntry> = try {
                withContext(Dispatchers.IO) {
                    repository.getAllEventsSync()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Existing-events fetch failed, continuing without", e)
                emptyList()
            }
            val systemPrompt = buildSystemPrompt(existing)
            val userContent  = buildUserContent(
                prompt      = prompt.ifBlank { _uiState.value.lastUserPrompt },
                retryRawJson = retryRawJson,
            )
            val fullPrompt   = "$systemPrompt\n\n$userContent"

            try {
                // CAL-P1-01: pass through the USER-selected model (never hardcoded).
                // CAL-P1-02.4: collect the FULL response — .first() truncates streaming chats.
                val selectedModel = withContext(Dispatchers.IO) {
                    runCatching { aiSettingsManager.getSelectedModel() }.getOrNull()
                }
                val sb = StringBuilder()
                var lastError: String? = null
                chatRepository
                    .getChatResponse(
                        prompt        = fullPrompt,
                        history       = emptyList(),
                        image         = _uiState.value.attachedImage,
                        modelOverride = selectedModel?.takeIf { it.isNotBlank() }
                    )
                    .collect { result ->
                        result
                            .onSuccess { chunk -> sb.append(chunk.text) }
                            .onFailure { e -> lastError = e.message }
                    }

                val fullText = sb.toString()
                if (fullText.isNotBlank()) {
                    handleAiSuccess(fullText)
                } else {
                    handleAiFailure(lastError)
                }

            } catch (e: Exception) {
                handleAiFailure(e.message)
            }
        }
    }

    /**
     * Retry the last AI request, embedding the previously-bad raw JSON in the
     * follow-up prompt so the model can identify and correct its mistake.
     */
    fun retryWithRawJson() {
        val raw = _uiState.value.rawAiFailureResponse ?: return
        processAiPrompt(
            prompt       = _uiState.value.lastUserPrompt,
            retryRawJson = raw,
        )
    }

    // ─────────────────────────────────────────────────────────
    //  Sync result management
    // ─────────────────────────────────────────────────────────

    fun updateSyncResult(index: Int, updatedEvent: EventEntry) {
        _uiState.update { state ->
            val list = state.syncResults.toMutableList()
            if (index in list.indices) {
                list[index] = when (val r = list[index]) {
                    is SyncResult.New        -> SyncResult.New(updatedEvent)
                    is SyncResult.Reschedule -> r.copy(updated = updatedEvent)
                }
            }
            state.copy(syncResults = list)
        }
    }

    fun removeSyncResult(index: Int) {
        _uiState.update { state ->
            state.copy(
                syncResults = state.syncResults.toMutableList().apply {
                    if (index in indices) removeAt(index)
                }
            )
        }
    }

    fun confirmSync() {
        // DEV-SPOOF: AI sync results can only exist outside the sandbox (the
        // prompt path refuses above) — never write Room or schedule alarms.
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(syncResults = emptyList(), attachedImage = null) }
            return
        }
        viewModelScope.launch {
            val pref = _uiState.value.aiReminderPreference

            _uiState.value.syncResults.forEach { result ->
                val raw = when (result) {
                    is SyncResult.New        -> result.event
                    is SyncResult.Reschedule -> result.updated
                }

                val event = when (pref) {
                    ReminderPref.ALWAYS,
                    ReminderPref.YES  -> raw.copy(remindersEnabled = true)
                    ReminderPref.NOPE -> raw.copy(remindersEnabled = false)
                    // ReminderPref.ASK — respect whatever value was set on the event
                    else              -> raw
                }

                if (result is SyncResult.New) {
                    val insertedId = repository.insertEvent(event)
                    if (event.remindersEnabled) {
                        alarmScheduler.scheduleEventReminders(event.copy(id = insertedId.toInt()))
                    }
                } else {
                    repository.updateEvent(event)
                    if (event.remindersEnabled) alarmScheduler.scheduleEventReminders(event)
                    else                        alarmScheduler.cancelEventReminders(event)
                }
            }

            _uiState.update { it.copy(syncResults = emptyList(), attachedImage = null) }
        }
    }

    fun cancelSync() {
        _uiState.update { it.copy(syncResults = emptyList(), attachedImage = null) }
    }

    // ─────────────────────────────────────────────────────────
    //  CRUD
    // ─────────────────────────────────────────────────────────

    /**
     * Inserts a new event.
     *
     * [timeMillis] is the **fully-combined** date+time timestamp produced by
     * [AddEventDialog] — the dialog is now responsible for merging the
     * chosen date and time into one value before calling this function.
     * The ViewModel must NOT re-merge with [CalendarUiState.selectedDate],
     * which would silently overwrite the user's chosen date.
     */
    fun addManualEvent(
        title: String,
        description: String?,
        timeMillis: Long,
        type: String,
        color: String,
        reminders: Boolean,
    ) {
        // CAL-P1-04: past + reminders=true must warn, never silently skip.
        if (reminders && timeMillis <= System.currentTimeMillis() + 60_000L) {
            _uiState.update {
                it.copy(errorMessage = "That time is in the past — reminders won't fire. Pick a future time.")
            }
        }
        // DEV-SPOOF: RAM insert — no Room row, no alarm scheduling.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.addEvent(
                EventEntry(
                    title            = title.trim(),
                    description      = description?.trim(),
                    timestamp        = timeMillis,
                    eventType        = type,
                    subjectColor     = color,
                    remindersEnabled = false,
                )
            )
            return
        }
        viewModelScope.launch {
            val event = EventEntry(
                title            = title.trim(),
                description      = description?.trim(),
                timestamp        = timeMillis,  // ← use directly; date+time already combined
                eventType        = type,
                subjectColor     = color,
                remindersEnabled = reminders,
            )
            try {
                val id = repository.insertEvent(event)
                if (reminders) {
                    alarmScheduler.scheduleEventReminders(event.copy(id = id.toInt()))
                }
            } catch (e: Exception) {
                Log.e(TAG, "addManualEvent failed", e)
                _uiState.update { it.copy(errorMessage = "Couldn't save the event. Please try again.") }
            }
        }
    }

    fun updateEvent(event: EventEntry) {
        // DEV-SPOOF: RAM update — no alarm churn.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.updateEvent(event)
            return
        }
        viewModelScope.launch {
            try {
                repository.updateEvent(event)
                // CAL-P0-04: cancel-first is inside scheduleEventReminders, but an
                // update to past/disabled must actively cancel (no stale alarm).
                if (event.remindersEnabled && !event.isCompleted) {
                    alarmScheduler.scheduleEventReminders(event)
                } else {
                    alarmScheduler.cancelEventReminders(event)
                }
            } catch (e: Exception) {
                Log.e(TAG, "updateEvent failed for ${event.id}", e)
                _uiState.update { it.copy(errorMessage = "Couldn't update the event. Please try again.") }
            }
        }
    }

    fun toggleEventCompletion(event: EventEntry) {
        // DEV-SPOOF: RAM toggle — same completion semantics, no alarm churn.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.toggleEventCompletion(event)
            return
        }
        viewModelScope.launch {
            try {
                val updated = event.copy(isCompleted = !event.isCompleted)
                repository.updateEvent(updated)
                when {
                    updated.isCompleted      -> alarmScheduler.cancelEventReminders(updated)
                    updated.remindersEnabled -> alarmScheduler.scheduleEventReminders(updated)
                }
            } catch (e: Exception) {
                Log.e(TAG, "toggleEventCompletion failed for ${event.id}", e)
                _uiState.update { it.copy(errorMessage = "Couldn't update the event. Please try again.") }
            }
        }
    }

    fun toggleTaskCompletion(task: TaskEntry) {
        // DEV-SPOOF: fixture-only toggle; alarms of the fixture id never existed.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.toggleCompletion(task.id)
            return
        }
        viewModelScope.launch {
            val updated = task.copy(
                isCompleted = !task.isCompleted,
                completedAt = if (!task.isCompleted) System.currentTimeMillis() else null
            )
            repository.updateTask(updated)
            if (updated.isCompleted) {
                taskAlarmScheduler.cancelReminder(updated)
            } else {
                taskAlarmScheduler.scheduleReminder(updated)
            }
        }
    }

    fun deleteEvent(event: EventEntry) {
        // DEV-SPOOF: RAM delete — no alarm cancels.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.deleteEvent(event)
            return
        }
        viewModelScope.launch {
            try {
                repository.deleteEvent(event.id)
                alarmScheduler.cancelEventReminders(event)
            } catch (e: Exception) {
                Log.e(TAG, "deleteEvent failed for ${event.id}", e)
                _uiState.update { it.copy(errorMessage = "Couldn't delete the event. Please try again.") }
            }
        }
    }

    /**
     * FIX (user report "can't delete"): restores an event deleted via Undo.
     * Re-inserts with the ORIGINAL id (DAO is REPLACE, so the row comes back
     * intact) and reschedules reminders when the event is still future-dated.
     */
    fun restoreEvent(event: EventEntry) {
        // DEV-SPOOF: RAM restore (same id), no alarm scheduling.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.restoreEvent(event)
            return
        }
        viewModelScope.launch {
            try {
                repository.insertEvent(event)
                if (event.remindersEnabled && !event.isCompleted &&
                    event.timestamp > System.currentTimeMillis()
                ) {
                    alarmScheduler.scheduleEventReminders(event)
                }
            } catch (e: Exception) {
                Log.e(TAG, "restoreEvent failed for ${event.id}", e)
                _uiState.update { it.copy(errorMessage = "Couldn't restore the event. Please try again.") }
            }
        }
    }

    // ─────────────────────────────────────────────────────────
    //  Private helpers
    // ─────────────────────────────────────────────────────────

    /**
     * Builds a rich, timezone-aware system prompt.
     *
     * - Passes the device's **timezone ID** so the AI never guesses offset.
     * - Passes an **ISO-8601 timestamp** alongside the human-readable string.
     * - Provides the **full current week** (Mon–Sun) for unambiguous relative days.
     * - Provides the **next 14 days** as explicit reference dates.
     * - Passes **existing event titles + dates** for duplicate/conflict awareness.
     * - Includes worked examples for the most common failure modes.
     *
     * CAL-P1-02: implements what this doc promises (tz/ISO/week/existing).
     */
    private fun buildSystemPrompt(existing: List<EventEntry> = emptyList()): String {
        val tz = TimeZone.getDefault()
        val now = Calendar.getInstance(tz)
        val humanFmt = SimpleDateFormat("EEEE, MMMM dd, yyyy, h:mm a", Locale.US)
        val nowHuman = humanFmt.format(now.time)
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
            timeZone = tz
        }
        val nowIso = isoFmt.format(now.time)
        val utcOffset = formatUtcOffset(tz)

        // Full current week Mon–Sun.
        val weekStart = (now.clone() as Calendar).apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val dayFmt = SimpleDateFormat("EEEE yyyy-MM-dd", Locale.US)
        val weekLines = (0..6).joinToString("\n") { i ->
            val d = (weekStart.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            "- ${dayFmt.format(d.time)}"
        }
        // Next 14 days explicit reference.
        val refFmt = SimpleDateFormat("EEEE yyyy-MM-dd", Locale.US)
        val next14 = (0..13).joinToString("\n") { i ->
            val d = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            "- ${refFmt.format(d.time)}"
        }
        val existingLines = existing.take(50).joinToString("\n") { e ->
            val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }
            "- ${e.title} @ ${try { f.format(Date(e.timestamp)) } catch (_: Exception) { "?" }}"
        }.ifBlank { "(none)" }

        return """
You are the core Calendar Parsing Engine for the "Toolz" utility ecosystem. Your sole purpose is to analyze natural language user requests, extract event metrics, and format them into a strict JSON payload for system execution.

### CRITICAL CONTEXT
- Current Reference Date/Time: $nowHuman
- Current ISO-8601: $nowIso
- Device Timezone ID: ${tz.id} ($utcOffset) — resolve ALL relative times in this zone.
- "Today" means ${dayFmt.format(now.time)} in ${tz.id}.

### CURRENT WEEK (Monday-first):
$weekLines

### NEXT 14 DAYS REFERENCE:
$next14

### EXISTING EVENTS (avoid duplicates, detect conflicts):
$existingLines

### STRICT OPERATIONAL RULES
1. OUTPUT ONLY JSON. Do not include introductory text, conversational pleasantries, markdown blocks (other than the raw JSON), or concluding remarks.
2. DATE MATHEMATICS: Use the Current Reference Date to resolve all relative time statements ("tomorrow", "next Friday", "in 3 hours", "at 2pm"). "next Friday" = the Friday of NEXT week, not this week if today is past Friday.
3. TIMEZONE: Emit "start_time_iso" in LOCAL wall time (YYYY-MM-DDTHH:MM:SS, no Z suffix) as it appears in ${tz.id}.
4. IMPLICIT DURATION: If the user does not specify an end time or duration, default "duration_minutes" to 60.
5. UNRESOLVABLE INPUT: If the input contains absolutely no date or event intent, return an empty JSON object: {}.

### EXPECTED OUTPUT SCHEMA
{
  "title": "String (Clear, concise title of the event)",
  "start_time_iso": "String (ISO 8601 format: YYYY-MM-DDTHH:MM:SS)",
  "duration_minutes": Integer,
  "description": "String (Any extra context, location, or notes extracted, or empty string)"
}

### FEW-SHOT GOLDEN EXAMPLES

User: "i have a job interview tomorrow at 2pm"
AI:
{
  "title": "Job Interview",
  "start_time_iso": "2026-05-18T14:00:00",
  "duration_minutes": 60,
  "description": "Added via Toolz AI"
}

User: "Remind me to study physics with Omar this Friday from 4 to 6 PM at the café"
AI:
{
  "title": "Study Physics with Omar",
  "start_time_iso": "2026-05-22T16:00:00",
  "duration_minutes": 120,
  "description": "Location: Café"
}

User: "Gym in 30 minutes"
AI:
{
  "title": "Gym",
  "start_time_iso": "2026-05-17T22:12:00",
  "duration_minutes": 60,
  "description": ""
}
        """.trimIndent()
    }

    /**
     * Constructs the user-facing content block.
     *
     * When [retryRawJson] is non-null, the original [prompt] **and** the bad
     * JSON are both embedded so the model has full context for self-correction.
     */
    private fun buildUserContent(prompt: String, retryRawJson: String?): String {
        val base = if (prompt.isBlank()) {
            "Extract all events and schedules from the attached image."
        } else {
            "INPUT TO PROCESS:\n$prompt"
        }

        return if (retryRawJson != null) {
            """
$base

RETRY NOTE: Your previous response could not be parsed as valid JSON.
Previous bad response (correct this):
$retryRawJson

Please output ONLY the corrected raw JSON array now. No markdown, no prose.
            """.trimIndent()
        } else {
            base
        }
    }

    private suspend fun handleAiSuccess(rawResponse: String) {
        try {
            val rawEvents = withContext(Dispatchers.Default) { parseAiJson(rawResponse) }

            if (rawEvents.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoading   = false,
                        isScanning  = false,
                        syncResults = emptyList(),
                        // CAL-P1-02.5: keep preview only until confirm/cancel — failed parse clears image.
                        attachedImage = null,
                        errorMessage = "No events were found. Try rephrasing or adding more detail.",
                    )
                }
                return
            }

            // CAL-P1-02: validate every event on the unified AiCalendarEvent model.
            val warnings = mutableListOf<String>()
            val events = rawEvents.map { validateAiCalendarEvent(it, warnings) }

            val (syncResults, syncWarnings) = syncUseCase.processAiCalendarEventsWithWarnings(events)
            warnings.addAll(syncWarnings)

            _uiState.update {
                it.copy(
                    isLoading   = false,
                    isScanning  = false,
                    syncResults = syncResults,
                    errorMessage = warnings.takeIf { w -> w.isNotEmpty() }?.joinToString("\n"),
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Parsing error: ${e.message} | Raw: $rawResponse")
            _uiState.update {
                it.copy(
                    isLoading            = false,
                    isScanning           = false,
                    // CAL-P1-02.5: failed parse clears the preview image.
                    attachedImage        = null,
                    errorMessage         = "Couldn't parse the AI response. Tap Retry to try again.",
                    rawAiFailureResponse = rawResponse,
                )
            }
        }
    }

    private fun handleAiFailure(message: String?) {
        // CAL-P1-02.6: map raw network errors to user strings — never leak e.message verbatim.
        val userMessage = when {
            message.isNullOrBlank() -> "AI request failed. Please check your connection and API key."
            message.contains("timeout", ignoreCase = true) ->
                "AI request timed out. Check your connection and try again."
            message.contains("offline", ignoreCase = true) ->
                "You're offline — AI parsing isn't available. Add the event manually."
            message.contains("401", ignoreCase = true) || message.contains("unauthorized", ignoreCase = true) ||
                message.contains("api key", ignoreCase = true) || message.contains("apikey", ignoreCase = true) ->
                "AI request rejected — check your API key in AI settings."
            message.contains("429", ignoreCase = true) || message.contains("rate", ignoreCase = true) ->
                "AI is rate-limited right now. Wait a minute and tap Retry."
            else -> "AI request failed. Please check your connection and API key."
        }
        Log.w(TAG, "AI failure (mapped): $message -> $userMessage")
        _uiState.update {
            it.copy(
                isLoading    = false,
                isScanning   = false,
                errorMessage = userMessage,
            )
        }
    }

    /**
     * Robustly parses the AI's JSON output.
     *
     * Handles: leading/trailing whitespace, markdown fences, BOM characters,
     * single-object responses (not wrapped in an array), NDJSON (`}{` sequences),
     * mixed 10/13-digit timestamps. Unknown fields ignored, null rows filtered.
     *
     * CAL-P1-02: balanced-brace scan so trailing prose can't corrupt the payload.
     */
    private fun parseAiJson(raw: String): List<AiCalendarEvent> {
        val cleaned = raw
            .trimStart('\uFEFF')                 // strip BOM
            .replace(Regex("```[a-z]*"), "")     // strip ```json
            .replace("```", "")
            .trim()

        if (cleaned == "{}" || cleaned.isBlank()) return emptyList()

        // CAL-P1-02: NDJSON (`}\s*{`) -> wrap as array elements.
        val ndjsonFixed = Regex("""\}\s*\{""").replace(cleaned) { "},{ " }

        // Extract outermost JSON array if present
        val arrayStart = ndjsonFixed.indexOf('[')
        val arrayEnd   = ndjsonFixed.lastIndexOf(']')
        if (arrayStart != -1 && arrayEnd > arrayStart) {
            return parseJsonArray(ndjsonFixed.substring(arrayStart, arrayEnd + 1))
        }

        // Balanced-brace scan: collect every top-level {...} object.
        val objects = extractTopLevelObjects(ndjsonFixed)
        if (objects.isNotEmpty()) {
            return parseJsonArray("[${objects.joinToString(",")}]")
        }

        // Handle single object {} as per instructions
        val objStart = ndjsonFixed.indexOf('{')
        val objEnd   = ndjsonFixed.lastIndexOf('}')
        if (objStart != -1 && objEnd > objStart) {
            return parseJsonArray("[${ndjsonFixed.substring(objStart, objEnd + 1)}]")
        }

        throw IllegalArgumentException("No JSON structure found in AI response.")
    }

    /** Extracts top-level balanced `{...}` objects, respecting strings/escapes. */
    private fun extractTopLevelObjects(s: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = -1
        var inStr = false
        var esc = false
        for (i in s.indices) {
            val c = s[i]
            if (inStr) {
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '"') inStr = false
                continue
            }
            when (c) {
                '"' -> inStr = true
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && start != -1) {
                        out.add(s.substring(start, i + 1))
                        start = -1
                    }
                    if (depth < 0) depth = 0
                }
            }
        }
        return out
    }

    // Nullable DTO: filters rows missing title/time instead of failing the batch.
    private data class AiCalendarEventDto(
        val title: String? = null,
        val start_time_iso: String? = null,
        val duration_minutes: Int? = null,
        val description: String? = null
    )

    private fun parseJsonArray(json: String): List<AiCalendarEvent> {
        return try {
            val type    = Types.newParameterizedType(List::class.java, AiCalendarEventDto::class.java)
            val adapter = moshi.adapter<List<AiCalendarEventDto>>(type)
            (adapter.fromJson(json) ?: emptyList())
                .filter { !it.title.isNullOrBlank() && !it.start_time_iso.isNullOrBlank() }
                .map {
                    AiCalendarEvent(
                        title = it.title!!.trim(),
                        start_time_iso = it.start_time_iso!!,
                        duration_minutes = it.duration_minutes ?: 60,
                        description = it.description ?: ""
                    )
                }
        } catch (_: Exception) {
            // Legacy strict path for payloads the DTO can't read.
            val type    = Types.newParameterizedType(List::class.java, AiCalendarEvent::class.java)
            val adapter = moshi.adapter<List<AiCalendarEvent>>(type)
            adapter.fromJson(json) ?: emptyList()
        }
    }

    /**
     * CAL-P1-02: validates the unified [AiCalendarEvent] model.
     * - Parses ISO wall time in device tz (lenient=false, never fallback to `now`).
     * - Numeric guard is magnitude-based (`ts < 1e12` s->ms), never string-length.
     * - Out-of-range clamps with a WARNING surfaced to the user (never silent tomorrow-09:00).
     * - Sanitizes duration (1..1439, default 60).
     */
    private fun validateAiCalendarEvent(event: AiCalendarEvent, warnings: MutableList<String>): AiCalendarEvent {
        val tz = TimeZone.getDefault()
        val now = System.currentTimeMillis()
        var ts = parseIsoToMillis(event.start_time_iso, tz)
            ?: run {
                // Unparseable -> skip-neutral: place at next rounded hour + warn (never `now`).
                val fallback = Calendar.getInstance(tz).apply {
                    timeInMillis = now
                    add(Calendar.HOUR_OF_DAY, 1)
                    set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                warnings.add("“${event.title}”: date was unclear — placed at next hour. Please verify.")
                Log.w(TAG, "Unparseable start_time_iso='${event.start_time_iso}', fallback=$fallback")
                fallback
            }

        // Magnitude guard (epoch seconds vs millis) — not string length.
        if (ts in 1..999_999_999_99L) {
            ts *= 1_000L
            Log.d(TAG, "Converted epoch-seconds → ms: $ts")
        }

        val minTs = Calendar.getInstance(tz).apply { add(Calendar.YEAR, -MAX_YEARS_IN_PAST) }.timeInMillis
        val maxTs = Calendar.getInstance(tz).apply { add(Calendar.YEAR, MAX_YEARS_IN_FUTURE) }.timeInMillis
        var description = event.description
        if (ts < minTs || ts > maxTs) {
            val clamped = Calendar.getInstance(tz).apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val fmt = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US)
            warnings.add("“${event.title}”: date out of range — moved to ${fmt.format(Date(clamped))}. Please verify.")
            Log.w(TAG, "Timestamp $ts out of [$minTs..$maxTs]; clamped to $clamped with warning.")
            ts = clamped
            description = "[Date adjusted to valid range] $description".trim()
        }

        val duration = event.duration_minutes.coerceIn(1, 1439).let {
            if (event.duration_minutes !in 1..1439) {
                Log.w(TAG, "Duration ${event.duration_minutes} coerced to $it")
                it
            } else it
        }
        val title = event.title.trim().take(200)
        return event.copy(title = title, start_time_iso = event.start_time_iso, duration_minutes = duration, description = description)
            .let { validated ->
                // Re-emit with corrected timestamp encoded back to ISO for the use case.
                validated.copy(start_time_iso = millisToIso(ts, tz))
            }
    }

    private fun parseIsoToMillis(iso: String, tz: TimeZone): Long? {
        val formats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        )
        for (f in formats) {
            try {
                f.isLenient = false
                f.timeZone = tz
                val t = f.parse(iso.trim())?.time ?: continue
                // Magnitude guard for pure-epoch strings that slipped in.
                if (iso.trim().matches(Regex("""\d{9,13}"""))) {
                    var num = iso.trim().toLong()
                    if (num < 1_000_000_000_000L) num *= 1_000L
                    return num
                }
                return t
            } catch (_: Exception) { }
        }
        // Bare epoch digits.
        iso.trim().toLongOrNull()?.let { num ->
            return if (num < 1_000_000_000_000L) num * 1_000L else num
        }
        return null
    }

    private fun millisToIso(millis: Long, tz: TimeZone): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = tz
            isLenient = false
        }.format(Date(millis))
    }

    /**
     * Normalises a parsed [AiEventResult]:
     * - Converts 10-digit (seconds) timestamps to 13-digit milliseconds.
     * - Clamps timestamps that are wildly out of range.
     * - Ensures [AiEventResult.eventType] and [AiEventResult.subjectColor] are valid.
     */
    private fun validateAndFixTimestamp(event: AiEventResult): AiEventResult {
        val tz  = TimeZone.getDefault()
        val now = System.currentTimeMillis()

        var ts = event.timestamp

        if (ts.toString().length <= 10) {
            ts *= 1_000L
            Log.d(TAG, "Converted 10-digit timestamp → ms: $ts")
        }

        val minTs = Calendar.getInstance(tz).apply { add(Calendar.YEAR, -MAX_YEARS_IN_PAST)   }.timeInMillis
        val maxTs = Calendar.getInstance(tz).apply { add(Calendar.YEAR,  MAX_YEARS_IN_FUTURE) }.timeInMillis

        if (ts < minTs || ts > maxTs) {
            Log.w(TAG, "Timestamp $ts out of [$minTs..$maxTs]; defaulting to tomorrow 09:00.")
            ts = Calendar.getInstance(tz).apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE,      0)
                set(Calendar.SECOND,      0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val knownTypes = setOf("EXAM", "EVALUATION", "DEADLINE", "BIRTHDAY", "MEETING", "HOLIDAY", "GENERAL")
        val fixedType  = event.eventType?.uppercase()?.takeIf { it in knownTypes } ?: "GENERAL"

        val colorRegex = Regex("^#[0-9A-Fa-f]{6}$")
        val fixedColor = if (event.subjectColor?.matches(colorRegex) == true) event.subjectColor else "#9E9E9E"

        return event.copy(
            timestamp    = ts,
            eventType    = fixedType,
            subjectColor = fixedColor,
        )
    }

    // ─────────────────────────────────────────────────────────
    //  Utilities
    // ─────────────────────────────────────────────────────────

    private fun formatUtcOffset(tz: TimeZone): String {
        val totalMinutes = tz.rawOffset / 60_000
        val sign  = if (totalMinutes >= 0) "+" else "-"
        val abs   = Math.abs(totalMinutes)
        val hours = abs / 60
        val mins  = abs % 60
        return "UTC%s%02d:%02d".format(sign, hours, mins)
    }

    // ─────────────────────────────────────────────────────────
    //  Calendar Settings & Sync Handlers
    // ─────────────────────────────────────────────────────────

    fun clearSettingsMessage() {
        _uiState.update { it.copy(settingsMessage = null) }
    }

    fun loadPhoneCalendars() {
        // DEV-SPOOF: real phone calendars are not read into fixture state.
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(phoneCalendars = emptyList()) }
            return
        }
        viewModelScope.launch {
            val calendars = phoneImporter.getPhoneCalendars()
            _uiState.update { it.copy(phoneCalendars = calendars) }
        }
    }

    fun togglePhoneCalendar(calendarId: Long) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            val current = _uiState.value.selectedPhoneCalendarIds.toMutableSet()
            if (current.contains(calendarId)) {
                current.remove(calendarId)
            } else {
                current.add(calendarId)
            }
            calendarSyncSettings.setSelectedPhoneCalendarIds(current)
        }
    }

    fun importSelectedPhoneCalendars() {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        val selected = _uiState.value.selectedPhoneCalendarIds
        if (selected.isEmpty()) {
            _uiState.update { it.copy(settingsMessage = "No phone calendars selected to import") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching {
                val imported = phoneImporter.importFromCalendars(selected)
                if (imported.isNotEmpty()) {
                    val result = repository.insertEventsDeduplicated(imported)
                    calendarSyncSettings.updateLastSyncMs()
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "Phone sync: ${result.insertedCount} added, ${result.updatedCount} updated (${result.skippedCount} duplicates skipped)"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "No events found in selected phone calendars"
                        )
                    }
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        settingsMessage = "Import failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun importIcsFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader().use { it.readText() }
                } ?: throw IllegalArgumentException("Could not open file")

                val events = IcsParser.parse(content)
                if (events.isNotEmpty() && gate.sandboxed(TASKS)) {
                    // DEV-SPOOF: parsed ICS lands in the RAM fixture only.
                    events.forEach { FakeTasksSandbox.addEvent(it) }
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "ICS import (sandbox): ${events.size} events added to the fixture calendar"
                        )
                    }
                } else if (events.isNotEmpty()) {
                    val result = repository.insertEventsDeduplicated(events)
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "ICS import: ${result.insertedCount} added, ${result.updatedCount} updated (${result.skippedCount} duplicates skipped)"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "No valid events found in ICS file"
                        )
                    }
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        settingsMessage = "ICS import failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun exportCalendarAsIcs(calendarCategory: String? = null, onReady: (Uri) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // DEV-SPOOF: export the fixtures the user is looking at, never real rows.
                val allEvents = if (gate.sandboxed(TASKS)) {
                    com.frerox.toolz.data.developer.FakeTasksSandbox.fixtureEvents.value
                } else {
                    repository.getAllEventsSync()
                }
                val isAll = calendarCategory.isNullOrBlank() ||
                        calendarCategory.equals("All", ignoreCase = true) ||
                        calendarCategory.equals("All Events", ignoreCase = true)
                val eventsToExport = if (isAll) {
                    allEvents
                } else {
                    allEvents.filter { it.eventType.equals(calendarCategory, ignoreCase = true) }
                }
                val calName = if (!isAll && !calendarCategory.isNullOrBlank()) calendarCategory else "Toolz Calendar"
                val icsText = IcsParser.serialize(eventsToExport, calName)

                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val exportFile = File(exportDir, "toolz_calendar_${System.currentTimeMillis()}.ics")
                exportFile.writeText(icsText, Charsets.UTF_8)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    exportFile
                )
                withContext(Dispatchers.Main) {
                    onReady(uri)
                    _uiState.update { it.copy(settingsMessage = "Exported ${eventsToExport.size} events to ICS") }
                }
            }.onFailure { e ->
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(settingsMessage = "Export failed: ${e.message}") }
                }
            }
        }
    }

    fun addCalDavAccount(url: String, user: String, pass: String, name: String) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            val account = CalDavSyncClient.CalDavAccount(
                url = url.trim(),
                username = user.trim(),
                password = pass.trim(),
                displayName = name.trim().ifBlank { url.trim() }
            )
            calendarSyncSettings.addCalDavAccount(account)
            _uiState.update { it.copy(settingsMessage = "CalDAV account saved") }
        }
    }

    fun removeCalDavAccount(accountId: String) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.removeCalDavAccount(accountId)
            _uiState.update { it.copy(settingsMessage = "CalDAV account removed") }
        }
    }

    fun testCalDav(account: CalDavSyncClient.CalDavAccount, onResult: (String) -> Unit) {
        // DEV-SPOOF: no real CalDAV network probes from the sandbox.
        if (gate.sandboxed(TASKS)) {
            onResult("Sandbox on — CalDAV sync is disabled")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            val res = calDavClient.testConnection(account)
            _uiState.update { it.copy(isSyncing = false) }
            val msg = when (res) {
                is CalDavSyncClient.SyncResult.Success -> res.message
                is CalDavSyncClient.SyncResult.Failure -> "Failed: ${res.error}"
            }
            onResult(msg)
        }
    }

    fun syncCalDavAccount(account: CalDavSyncClient.CalDavAccount) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            calDavClient.fetchEvents(account).fold(
                onSuccess = { events ->
                    val result = if (events.isNotEmpty()) {
                        repository.insertEventsDeduplicated(events)
                    } else {
                        EventRepository.DeduplicationResult(0, 0, 0)
                    }
                    calendarSyncSettings.updateLastSyncMs()
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "CalDAV [${account.displayName.ifBlank { account.url }}]: ${result.insertedCount} added, ${result.updatedCount} updated (${result.skippedCount} duplicates skipped)"
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            settingsMessage = "CalDAV sync failed: ${e.message}"
                        )
                    }
                }
            )
        }
    }

    fun syncAllNow() {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            var totalAdded = 0
            var totalUpdated = 0
            var totalSkipped = 0
            val phoneIds = _uiState.value.selectedPhoneCalendarIds
            if (phoneIds.isNotEmpty()) {
                val pEvents = phoneImporter.importFromCalendars(phoneIds)
                if (pEvents.isNotEmpty()) {
                    val res = repository.insertEventsDeduplicated(pEvents)
                    totalAdded += res.insertedCount
                    totalUpdated += res.updatedCount
                    totalSkipped += res.skippedCount
                }
            }
            for (acc in _uiState.value.calDavAccounts) {
                calDavClient.fetchEvents(acc).onSuccess { evs ->
                    if (evs.isNotEmpty()) {
                        val res = repository.insertEventsDeduplicated(evs)
                        totalAdded += res.insertedCount
                        totalUpdated += res.updatedCount
                        totalSkipped += res.skippedCount
                    }
                }
            }
            calendarSyncSettings.updateLastSyncMs()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    settingsMessage = "Sync complete: $totalAdded added, $totalUpdated updated ($totalSkipped duplicates skipped)"
                )
            }
        }
    }

    fun deleteSelectedEvents(ids: Set<Int>) {
        if (ids.isEmpty()) return
        // DEV-SPOOF: bulk delete hits the fixture list only.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.deleteEventsById(ids)
            _uiState.update { it.copy(settingsMessage = "Deleted ${ids.size} events (sandbox)") }
            return
        }
        viewModelScope.launch {
            try {
                repository.deleteEvents(ids.toList())
                _uiState.update { it.copy(settingsMessage = "Deleted ${ids.size} events") }
            } catch (e: Exception) {
                Log.e(TAG, "deleteSelectedEvents failed", e)
                _uiState.update { it.copy(errorMessage = "Failed to delete selected events") }
            }
        }
    }

    fun removeDuplicates() {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching {
                val removed = repository.removeDuplicateEvents()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        settingsMessage = if (removed > 0) "Removed $removed duplicate events" else "No duplicate events found"
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        settingsMessage = "Failed to remove duplicates: ${e.message}"
                    )
                }
            }
        }
    }

    fun clearAllEvents() {
        // DEV-SPOOF: clear fixtures only — the real calendar table is sacred.
        if (gate.sandboxed(TASKS)) {
            FakeTasksSandbox.clearEvents()
            _uiState.update { it.copy(settingsMessage = "Fixture calendar cleared (sandbox)") }
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.clearAllEvents()
                _uiState.update {
                    it.copy(settingsMessage = "All calendar events cleared")
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(settingsMessage = "Failed to clear events: ${e.message}")
                }
            }
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.setAutoSyncEnabled(enabled)
            val interval = _uiState.value.autoSyncIntervalHours
            val wm = WorkManager.getInstance(context)
            if (enabled) {
                CalendarAutoSyncWorker.schedule(wm, interval)
            } else {
                CalendarAutoSyncWorker.cancel(wm)
            }
        }
    }

    fun setAutoSyncInterval(hours: Int) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.setAutoSyncIntervalHours(hours)
            if (_uiState.value.autoSyncEnabled) {
                val wm = WorkManager.getInstance(context)
                CalendarAutoSyncWorker.schedule(wm, hours)
            }
        }
    }

    fun setFirstDayOfWeek(day: Int) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.setFirstDayOfWeek(day)
        }
    }

    fun setShowWeekNumbers(show: Boolean) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.setShowWeekNumbers(show)
        }
    }

    fun addUserCalendar(name: String, color: String) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            val cal = UserCalendar(name = name.trim(), color = color)
            calendarSyncSettings.addUserCalendar(cal)
            _uiState.update { it.copy(settingsMessage = "Calendar '$name' created") }
        }
    }

    fun removeUserCalendar(calendarId: String) {
        if (gate.sandboxed(TASKS)) {
            _uiState.update { it.copy(settingsMessage = "Sandbox on — this change is disabled. Turn the Tasks sandbox off to use it.") }
            return
        }
        viewModelScope.launch {
            calendarSyncSettings.removeUserCalendar(calendarId)
            _uiState.update { it.copy(settingsMessage = "Calendar removed") }
        }
    }
}
