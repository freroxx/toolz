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

package com.frerox.toolz.data.notifications

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE deletedAt IS NULL ORDER BY isPinned DESC, timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntry>>

    @Query("SELECT * FROM notifications WHERE deletedAt IS NULL AND isSpam = 0 ORDER BY isPinned DESC, timestamp DESC")
    fun getNonSpamNotifications(): Flow<List<NotificationEntry>>

    @Query("SELECT * FROM notifications WHERE deletedAt IS NULL AND isSpam = 1 ORDER BY timestamp DESC")
    fun getSpamNotifications(): Flow<List<NotificationEntry>>

    @Query("SELECT * FROM notifications WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun getTrashedNotifications(): Flow<List<NotificationEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntry): Long

    @Query("UPDATE notifications SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePin(id: Long)

    @Query("UPDATE notifications SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE notifications SET deletedAt = :timestamp WHERE id = :id")
    suspend fun softDelete(id: Long, timestamp: Long)

    @Query("UPDATE notifications SET deletedAt = :timestamp WHERE id IN (:ids) AND deletedAt IS NULL")
    suspend fun softDeleteMany(ids: List<Long>, timestamp: Long)

    @Query("UPDATE notifications SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("UPDATE notifications SET deletedAt = NULL WHERE id IN (:ids)")
    suspend fun restoreMany(ids: List<Long>)

    @Query("UPDATE notifications SET deletedAt = :timestamp WHERE deletedAt IS NULL AND isPinned = 0")
    suspend fun softDeleteAllUnpinned(timestamp: Long)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteMany(ids: List<Long>)

    @Query("DELETE FROM notifications WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()

    @Query("DELETE FROM notifications WHERE timestamp < :threshold AND isPinned = 0")
    suspend fun deleteOldNotifications(threshold: Long)

    @Query("DELETE FROM notifications WHERE deletedAt IS NOT NULL AND deletedAt < :threshold")
    suspend fun purgeOldTrash(threshold: Long)

    @Query("UPDATE notifications SET isRemoved = 1 WHERE notificationKey = :key AND isRemoved = 0")
    suspend fun markRemovedByKey(key: String)

    @Query(
        "SELECT * FROM notifications WHERE packageName = :packageName " +
            "AND IFNULL(title, '') = IFNULL(:title, '') " +
            "AND IFNULL(text, '') = IFNULL(:text, '') " +
            "AND timestamp >= :sinceMs ORDER BY timestamp DESC LIMIT 1"
    )
    suspend fun findRecentDuplicate(packageName: String, title: String?, text: String?, sinceMs: Long): NotificationEntry?

    @Query("SELECT * FROM notifications WHERE packageName = :packageName AND title = :title AND text = :text ORDER BY timestamp DESC LIMIT 1")
    suspend fun findDuplicate(packageName: String, title: String?, text: String?): NotificationEntry?

    @Query("SELECT COUNT(*) FROM notifications WHERE packageName = :packageName AND deletedAt IS NULL")
    suspend fun getNotificationCountForPackage(packageName: String): Int

    @Query("SELECT * FROM notifications WHERE packageName = :packageName AND deletedAt IS NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastNotificationForPackage(packageName: String): NotificationEntry?

    @Query("SELECT DISTINCT packageName FROM notifications WHERE deletedAt IS NULL")
    fun getDistinctPackages(): Flow<List<String>>

    @Query("SELECT * FROM notifications")
    suspend fun getAllNotificationsSync(): List<NotificationEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(entries: List<NotificationEntry>)
}
