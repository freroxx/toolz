/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.frerox.toolz.di.DatabaseModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Audit M9: whisper DB v3→v4 rebuilds whisper_self_read / whisper_plaintext_vault
 * with a composite (ownerId, messageId) primary key. Rows survive, indices are
 * recreated, and after migration the same messageId under two owners coexists
 * (the collision the old messageId-only PK made impossible).
 */
@RunWith(AndroidJUnit4::class)
class WhisperCompositePkMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WhisperDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory(),
    )

    @After
    fun removeTestDatabase() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(TEST_DB)
    }

    @Test
    fun migration3to4PreservesRowsAndAllowsSameIdAcrossOwners() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL(
                "INSERT INTO whisper_self_read (messageId, ownerId, contentHash, sealed, createdAtMs) " +
                    "VALUES ('m1', 'owner-a', 'hash-a', 'sealed-a', 100)",
            )
            execSQL(
                "INSERT INTO whisper_plaintext_vault (messageId, ownerId, contentHash, sealed, createdAtMs) " +
                    "VALUES ('m1', 'owner-a', 'hash-a', 'sealed-a', 101)",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            DatabaseModule.WHISPER_MIGRATION_3_4,
        ).use { database ->
            database.query("SELECT sealed FROM whisper_self_read WHERE ownerId = 'owner-a' AND messageId = 'm1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("sealed-a", cursor.getString(0))
            }
            // The whole point of the migration: same id, second owner inserts cleanly.
            database.execSQL(
                "INSERT INTO whisper_self_read (messageId, ownerId, contentHash, sealed, createdAtMs) " +
                    "VALUES ('m1', 'owner-b', 'hash-b', 'sealed-b', 102)",
            )
            database.execSQL(
                "INSERT INTO whisper_plaintext_vault (messageId, ownerId, contentHash, sealed, createdAtMs) " +
                    "VALUES ('m1', 'owner-b', 'hash-b', 'sealed-b', 103)",
            )
            database.query("SELECT COUNT(*) FROM whisper_self_read WHERE messageId = 'm1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }
            database.query("SELECT COUNT(*) FROM whisper_plaintext_vault WHERE messageId = 'm1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }
        }
    }

    private companion object {
        const val TEST_DB = "whisper-composite-pk-migration-test"
    }
}
