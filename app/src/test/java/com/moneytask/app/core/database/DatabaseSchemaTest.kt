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
                metaValue = "3",
                updatedAtMillis = 1_700_000_000_000L,
            ),
        )
        val loaded = dao.getByKey("bootstrap_version")
        assertNotNull(loaded)
        assertEquals("3", loaded?.metaValue)
    }

    @Test
    fun `room schema v1 v2 and v3 json files are exported on disk`() {
        val v1 = locateSchema("1.json")
        val v2 = locateSchema("2.json")
        val v3 = locateSchema("3.json")
        assertNotNull("Expected Room schema 1.json", v1)
        assertNotNull("Expected Room schema 2.json", v2)
        assertNotNull("Expected Room schema 3.json", v3)
        val v3Json = v3!!.readText()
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
            "index_transactions_replaced_by_transaction_id",
        ).forEach { token ->
            assertTrue("Missing $token in 3.json", v3Json.contains("\"$token\""))
        }
    }

    private fun locateSchema(fileName: String): File? = listOf(
        File("schemas/com.moneytask.app.core.database.MoneyTaskDatabase/$fileName"),
        File("app/schemas/com.moneytask.app.core.database.MoneyTaskDatabase/$fileName"),
    ).firstOrNull { it.exists() }
}
