package com.moneytask.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SchemaMetadataDao {
    @Query("SELECT * FROM schema_metadata WHERE meta_key = :key LIMIT 1")
    suspend fun getByKey(key: String): SchemaMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SchemaMetadataEntity)

    @Query("SELECT * FROM schema_metadata ORDER BY meta_key ASC")
    suspend fun getAllRaw(): List<SchemaMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SchemaMetadataEntity>)

    @Query("DELETE FROM schema_metadata")
    suspend fun deleteAll()
}
