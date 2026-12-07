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

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationRepository @Inject constructor(
    private val notificationDao: NotificationDao
) {
    val allNotifications: Flow<List<NotificationEntry>> = notificationDao.getNonSpamNotifications()
    val spamNotifications: Flow<List<NotificationEntry>> = notificationDao.getSpamNotifications()
    val trashedNotifications: Flow<List<NotificationEntry>> = notificationDao.getTrashedNotifications()

    suspend fun insert(notification: NotificationEntry): Long = notificationDao.insert(notification)

    suspend fun togglePin(id: Long) = notificationDao.togglePin(id)

    suspend fun setPinned(id: Long, pinned: Boolean) = notificationDao.setPinned(id, pinned)

    suspend fun softDelete(id: Long) = notificationDao.softDelete(id, System.currentTimeMillis())

    suspend fun softDeleteMany(ids: List<Long>) {
        if (ids.isEmpty()) return
        notificationDao.softDeleteMany(ids, System.currentTimeMillis())
    }

    suspend fun restore(id: Long) = notificationDao.restore(id)

    suspend fun restoreMany(ids: List<Long>) {
        if (ids.isEmpty()) return
        notificationDao.restoreMany(ids)
    }

    suspend fun softDeleteAllUnpinned() = notificationDao.softDeleteAllUnpinned(System.currentTimeMillis())

    suspend fun deleteById(id: Long) = notificationDao.deleteById(id)

    suspend fun deleteMany(ids: List<Long>) {
        if (ids.isEmpty()) return
        notificationDao.deleteMany(ids)
    }

    suspend fun emptyTrash() = notificationDao.emptyTrash()

    suspend fun deleteAll() = notificationDao.deleteAll()

    suspend fun markRemovedByKey(key: String) = notificationDao.markRemovedByKey(key)

    suspend fun findRecentDuplicate(
        packageName: String,
        title: String?,
        text: String?,
        windowMs: Long = 3_000L,
    ): NotificationEntry? = notificationDao.findRecentDuplicate(
        packageName = packageName,
        title = title,
        text = text,
        sinceMs = System.currentTimeMillis() - windowMs,
    )

    suspend fun clearOldNotifications(days: Int) {
        if (days <= 0) return
        val threshold = System.currentTimeMillis() - (days.toLong() * 24 * 60 * 60 * 1000)
        notificationDao.deleteOldNotifications(threshold)
        // Purge trash older than 7 days
        val trashThreshold = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        notificationDao.purgeOldTrash(trashThreshold)
    }

    suspend fun getNotificationCountForPackage(packageName: String): Int =
        notificationDao.getNotificationCountForPackage(packageName)

    suspend fun getLastNotificationForPackage(packageName: String): NotificationEntry? =
        notificationDao.getLastNotificationForPackage(packageName)

    fun getDistinctPackages(): Flow<List<String>> = notificationDao.getDistinctPackages()
}
