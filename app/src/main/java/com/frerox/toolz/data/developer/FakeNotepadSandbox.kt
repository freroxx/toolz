/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * Notepad sandbox (the third of the Tasks tool): RAM-only fixture notes.
 * The real notes Room tables, attachment rows and note files are never
 * read or written while spoof_tasks is active. All mutations below only
 * touch this list. Fixture ids start at 9000 so they can never collide
 * with Room row ids.
 */

package com.frerox.toolz.data.developer

import com.frerox.toolz.data.notepad.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object FakeNotepadSandbox {

    private val all = MutableStateFlow<List<Note>>(emptyList())

    /** Active (non-trashed) fixtures, pinned-first then newest — mirrors NoteDao.getAllNotes. */
    val notes: StateFlow<List<Note>> = all.asStateFlow()

    private var nextId = 9000

    fun activeNotes(): List<Note> =
        all.value.filter { !it.isDeleted }
            .sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.timestamp })

    fun trashedNotes(): List<Note> =
        all.value.filter { it.isDeleted }.sortedByDescending { it.deletedTimestamp }

    fun noteById(id: Int): Note? = all.value.firstOrNull { it.id == id }

    fun search(query: String, limit: Int): List<Note> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return activeNotes()
            .filter { it.title.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true) }
            .take(limit)
    }

    /** DEV-SPOOF: RAM insert with a fixture id. Returns the assigned id. */
    fun insert(note: Note): Int {
        val id = nextId++
        all.update { list -> list + note.copy(id = id, isDeleted = false, deletedTimestamp = 0L) }
        return id
    }

    /** DEV-SPOOF: RAM replace by id (mirrors insertNote-as-update). */
    fun update(note: Note) {
        all.update { list -> list.map { if (it.id == note.id) note else it } }
    }

    fun moveToTrash(id: Int) {
        all.update { list ->
            val now = System.currentTimeMillis()
            list.map { if (it.id == id) it.copy(isDeleted = true, deletedTimestamp = now) else it }
        }
    }

    fun moveToTrash(ids: Collection<Int>) = ids.forEach { moveToTrash(it) }

    fun restore(id: Int) {
        all.update { list ->
            list.map { if (it.id == id) it.copy(isDeleted = false, deletedTimestamp = 0L) else it }
        }
    }

    /** DEV-SPOOF: RAM permanent delete — no attachment rows, no file janitor. */
    fun permanentDelete(ids: Collection<Int>) {
        val drop = ids.toSet()
        all.update { list -> list.filterNot { it.id in drop } }
    }

    fun emptyTrash() {
        all.update { list -> list.filter { !it.isDeleted } }
    }

    fun togglePin(id: Int) {
        all.update { list ->
            list.map {
                if (it.id == id) it.copy(isPinned = !it.isPinned, updatedAt = System.currentTimeMillis()) else it
            }
        }
    }

    /** DEV-SPOOF: auto-color only while the fixture still has no color (0). */
    fun assignAutoColor(id: Int, color: Int) {
        all.update { list ->
            list.map {
                if (it.id == id && it.color == 0) it.copy(color = color, updatedAt = System.currentTimeMillis()) else it
            }
        }
    }

    fun updateSummary(id: Int, summary: String?) {
        all.update { list -> list.map { if (it.id == id) it.copy(summary = summary) else it } }
    }

    /** Back to the pristine fixture set (sandbox on). */
    fun arm() {
        nextId = 9000
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        val hour = 3_600_000L
        fun note(
            title: String, content: String, color: Int, ageMs: Long,
            pinned: Boolean = false, deleted: Boolean = false,
        ) = Note(
            id = nextId++,
            title = title,
            content = content,
            color = color,
            isPinned = pinned,
            timestamp = now - ageMs,
            createdAt = now - ageMs,
            updatedAt = now - ageMs,
            isDeleted = deleted,
            deletedTimestamp = if (deleted) now - ageMs / 2 else 0L,
        )
        all.value = listOf(
            note(
                "Release checklist", "Ship v2.6.0: tag, changelog, screenshots, upload.",
                0xFFFFCC80.toInt(), 2 * hour, pinned = true,
            ),
            note(
                "Sandbox ideas", "Nothing in this notepad is real. Fixtures only — edit freely.",
                0xFFA5D6A7.toInt(), 5 * hour,
            ),
            note(
                "Call dentist", "Book the annual cleaning. Morning slots only.",
                0xFF90CAF9.toInt(), day,
            ),
            note(
                "Trip packing", "Passport, charger, adapter. Flight 06:40.",
                0xFFF48FB1.toInt(), 2 * day,
            ),
            note(
                "Old draft", "Superseded by the release checklist. Trashed fixture.",
                0, 3 * day, deleted = true,
            ),
        )
    }

    fun reset() {
        all.value = emptyList()
        nextId = 9000
    }
}
