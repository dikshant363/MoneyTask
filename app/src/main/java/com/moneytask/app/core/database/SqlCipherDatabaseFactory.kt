package com.moneytask.app.core.database

import net.zetetic.database.Logger
import net.zetetic.database.NoopTarget
import net.zetetic.database.sqlcipher.SQLiteConnection
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Configures SQLCipher Community Edition for Room 2 via SupportOpenHelperFactory
 * with both Java-level and native PRAGMA cipher logging disabled.
 */
object SqlCipherDatabaseFactory {

    private val libraryLoaded = AtomicBoolean(false)

    fun ensureInitialized() {
        if (libraryLoaded.compareAndSet(false, true)) {
            Logger.setTarget(NoopTarget())
            System.loadLibrary("sqlcipher")
        }
    }

    fun createOpenHelperFactory(databaseKey: ByteArray): SupportOpenHelperFactory {
        ensureInitialized()
        val hook = object : SQLiteDatabaseHook {
            override fun preKey(connection: SQLiteConnection?) = Unit

            override fun postKey(connection: SQLiteConnection?) {
                connection?.executeRaw("PRAGMA cipher_log_level = NONE;", null, null)
                connection?.executeRaw("PRAGMA foreign_keys = ON;", null, null)
            }
        }
        return SupportOpenHelperFactory(databaseKey, hook, true)
    }
}
