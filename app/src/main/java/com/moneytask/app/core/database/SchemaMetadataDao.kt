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
}
