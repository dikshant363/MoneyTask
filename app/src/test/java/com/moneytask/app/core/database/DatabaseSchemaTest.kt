package com.moneytask.app.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseSchemaTest {

    private lateinit var database: MoneyTaskDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `in memory room database reads and writes schema metadata`() = runTest {
        val dao = database.schemaMetadataDao()
        dao.upsert(
            SchemaMetadataEntity(
                metaKey = "bootstrap_version",
                metaValue = "4",
                updatedAtMillis = 1_700_000_000_000L,
            ),
        )
        val loaded = dao.getByKey("bootstrap_version")
        assertNotNull(loaded)
        assertEquals("4", loaded?.metaValue)
    }

    @Test
    fun `room schema v1 v2 v3 and v4 json files are exported on disk`() {
        val v1 = locateSchema("1.json")
        val v2 = locateSchema("2.json")
        val v3 = locateSchema("3.json")
        val v4 = locateSchema("4.json")
        assertNotNull("Expected Room schema 1.json", v1)
        assertNotNull("Expected Room schema 2.json", v2)
        assertNotNull("Expected Room schema 3.json", v3)
        assertNotNull("Expected Room schema 4.json", v4)
        val v4Json = v4!!.readText()
        listOf(
            "schema_metadata",
            "accounts",
            "categories",
            "transactions",
            "recurring_rules",
            "money_tasks",
            "task_payments",
            "budgets",
            "savings_goals",
            "goal_allocations",
            "import_batches",
            "void_reason",
            "replaced_by_transaction_id",
            "reminder_days_before",
            "last_reminded_stage",
            "archived_at",
            "index_money_tasks_archived_at",
        ).forEach { token ->
            assertTrue("Missing $token in 4.json", v4Json.contains("\"$token\""))
        }
    }

    private fun locateSchema(fileName: String): File? = listOf(
        File("schemas/com.moneytask.app.core.database.MoneyTaskDatabase/$fileName"),
        File("app/schemas/com.moneytask.app.core.database.MoneyTaskDatabase/$fileName"),
    ).firstOrNull { it.exists() }
}
