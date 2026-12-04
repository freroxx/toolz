/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WebAppProjectDao {
    @Query("SELECT * FROM web_app_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<WebAppProjectEntity>>

    @Query("SELECT * FROM web_app_projects ORDER BY updatedAt DESC")
    suspend fun getAllSync(): List<WebAppProjectEntity>

    @Query("SELECT * FROM web_app_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WebAppProjectEntity?

    @Upsert
    suspend fun upsert(project: WebAppProjectEntity)

    @Query("DELETE FROM web_app_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}
