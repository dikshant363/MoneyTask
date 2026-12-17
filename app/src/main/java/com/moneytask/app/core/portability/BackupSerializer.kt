package com.moneytask.app.core.portability

import com.moneytask.app.core.database.SchemaMetadataEntity
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.data.local.entity.BudgetEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.GoalAllocationEntity
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.RecurringRuleEntity
import com.moneytask.app.data.local.entity.SavingsGoalEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.ImportStatus
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.RolloverPolicy
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.model.TransactionType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.time.LocalDate

data class MoneyTaskBackupPayload(
    val archiveVersion: Int,
    val schemaVersion: Int,
    val createdAtEpochMillis: Long,
    val schemaMetadata: List<SchemaMetadataEntity>,
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val importBatches: List<ImportBatchEntity>,
    val transactions: List<TransactionEntity>,
    val recurringRules: List<RecurringRuleEntity>,
    val moneyTasks: List<MoneyTaskEntity>,
    val taskPayments: List<TaskPaymentEntity>,
    val budgets: List<BudgetEntity>,
    val savingsGoals: List<SavingsGoalEntity>,
    val goalAllocations: List<GoalAllocationEntity>,
    val reminderPreferences: ReminderPreferences,
)

/**
 * Deterministic UTF-8 JSON serializer/deserializer for full 11-table MoneyTask `.mtbackup` payloads.
 * Verifies archive version, schema version compatibility, and SHA-256 payload digest before decoding.
 * Never uses Float or Double arithmetic.
 */
object BackupSerializer {

    const val ARCHIVE_VERSION = 1
    const val SUPPORTED_SCHEMA_VERSION = 4

    private val jsonParser = Json { ignoreUnknownKeys = false }

    fun encode(payload: MoneyTaskBackupPayload): ByteArray {
        val dataObj = buildJsonObject {
            put(
                "schemaMetadata",
                buildJsonArray {
                    payload.schemaMetadata.forEach { m ->
                        add(
                            buildJsonObject {
                                put("metaKey", m.metaKey)
                                put("metaValue", m.metaValue)
                                put("updatedAtMillis", m.updatedAtMillis)
                            },
                        )
                    }
                },
            )
            put(
                "accounts",
                buildJsonArray {
                    payload.accounts.forEach { a ->
                        add(
                            buildJsonObject {
                                put("id", a.id)
                                put("name", a.name)
                                put("accountType", a.accountType.name)
                                put("currencyCode", a.currencyCode)
                                put("createdAt", a.createdAt)
                                put("updatedAt", a.updatedAt)
                                putNullableLong("archivedAt", a.archivedAt)
                            },
                        )
                    }
                },
            )
            put(
                "categories",
                buildJsonArray {
                    payload.categories.forEach { c ->
                        add(
                            buildJsonObject {
                                put("id", c.id)
                                put("name", c.name)
                                put("categoryType", c.categoryType.name)
                                put("iconKey", c.iconKey)
                                put("colorKey", c.colorKey)
                                put("isDefault", c.isDefault)
                                putNullableLong("archivedAt", c.archivedAt)
                            },
                        )
                    }
                },
            )
            put(
                "importBatches",
                buildJsonArray {
                    payload.importBatches.forEach { b ->
                        add(
                            buildJsonObject {
                                put("id", b.id)
                                put("source", b.source)
                                put("importedAt", b.importedAt)
                                put("recordCount", b.recordCount)
                                put("importStatus", b.importStatus.name)
                            },
                        )
                    }
                },
            )
            put(
                "transactions",
                buildJsonArray {
                    payload.transactions.forEach { t ->
                        add(
                            buildJsonObject {
                                put("id", t.id)
                                put("transactionType", t.transactionType.name)
                                put("amountPaise", t.amountPaise)
                                put("currencyCode", t.currencyCode)
                                putNullableString("accountId", t.accountId)
                                putNullableString("fromAccountId", t.fromAccountId)
                                putNullableString("toAccountId", t.toAccountId)
                                putNullableString("categoryId", t.categoryId)
                                put("paymentMethod", t.paymentMethod.name)
                                putNullableString("upiReference", t.upiReference)
                                put("description", t.description)
                                put("transactionDate", t.transactionDate.toString())
                                put("createdAt", t.createdAt)
                                put("updatedAt", t.updatedAt)
                                putNullableLong("voidedAt", t.voidedAt)
                                putNullableString("voidReason", t.voidReason)
                                putNullableString("replacedByTransactionId", t.replacedByTransactionId)
                                putNullableString("transferGroupId", t.transferGroupId)
                                putNullableString("importBatchId", t.importBatchId)
                            },
                        )
                    }
                },
            )
            put(
                "recurringRules",
                buildJsonArray {
                    payload.recurringRules.forEach { r ->
                        add(
                            buildJsonObject {
                                put("id", r.id)
                                put("title", r.title)
                                put("description", r.description)
                                put("taskType", r.taskType.name)
                                putNullableLong("expectedAmountPaise", r.expectedAmountPaise)
                                put("currencyCode", r.currencyCode)
                                put("priority", r.priority.name)
                                putNullableString("defaultCategoryId", r.defaultCategoryId)
                                put("frequency", r.frequency.name)
                                put("interval", r.interval)
                                put("startDate", r.startDate.toString())
                                put("nextOccurrence", r.nextOccurrence.toString())
                                putNullableString("endDate", r.endDate?.toString())
                                put("timezone", r.timezone)
                                put("enabled", r.enabled)
                                putNullableInt("reminderDaysBefore", r.reminderDaysBefore)
                            },
                        )
                    }
                },
            )
            put(
                "moneyTasks",
                buildJsonArray {
                    payload.moneyTasks.forEach { mt ->
                        add(
                            buildJsonObject {
                                put("id", mt.id)
                                put("title", mt.title)
                                put("description", mt.description)
                                put("taskType", mt.taskType.name)
                                putNullableLong("expectedAmountPaise", mt.expectedAmountPaise)
                                put("currencyCode", mt.currencyCode)
                                put("dueDate", mt.dueDate.toString())
                                putNullableLong("reminderAtMillis", mt.reminderAtMillis)
                                putNullableInt("reminderDaysBefore", mt.reminderDaysBefore)
                                put("useExactAlarm", mt.useExactAlarm)
                                putNullableString("lastRemindedStage", mt.lastRemindedStage)
                                put("priority", mt.priority.name)
                                put("workflowStatus", mt.workflowStatus.name)
                                putNullableString("recurrenceRuleId", mt.recurrenceRuleId)
                                putNullableString("occurrenceKey", mt.occurrenceKey)
                                putNullableString("defaultCategoryId", mt.defaultCategoryId)
                                putNullableLong("completedAt", mt.completedAt)
                                putNullableLong("archivedAt", mt.archivedAt)
                                put("createdAt", mt.createdAt)
                                put("updatedAt", mt.updatedAt)
                            },
                        )
                    }
                },
            )
            put(
                "taskPayments",
                buildJsonArray {
                    payload.taskPayments.forEach { tp ->
                        add(
                            buildJsonObject {
                                put("id", tp.id)
                                put("taskId", tp.taskId)
                                put("transactionId", tp.transactionId)
                                put("allocatedAmountPaise", tp.allocatedAmountPaise)
                                put("createdAt", tp.createdAt)
                            },
                        )
                    }
                },
            )
            put(
                "budgets",
                buildJsonArray {
                    payload.budgets.forEach { b ->
                        add(
                            buildJsonObject {
                                put("id", b.id)
                                put("categoryId", b.categoryId)
                                put("limitPaise", b.limitPaise)
                                put("currencyCode", b.currencyCode)
                                put("period", b.period.name)
                                put("startDate", b.startDate.toString())
                                put("rolloverPolicy", b.rolloverPolicy.name)
                            },
                        )
                    }
                },
            )
            put(
                "savingsGoals",
                buildJsonArray {
                    payload.savingsGoals.forEach { g ->
                        add(
                            buildJsonObject {
                                put("id", g.id)
                                put("title", g.title)
                                put("targetPaise", g.targetPaise)
                                put("currencyCode", g.currencyCode)
                                putNullableString("deadline", g.deadline?.toString())
                                put("status", g.status.name)
                            },
                        )
                    }
                },
            )
            put(
                "goalAllocations",
                buildJsonArray {
                    payload.goalAllocations.forEach { ga ->
                        add(
                            buildJsonObject {
                                put("id", ga.id)
                                put("goalId", ga.goalId)
                                put("amountPaise", ga.amountPaise)
                                putNullableString("linkedTransactionId", ga.linkedTransactionId)
                                put("createdAt", ga.createdAt)
                            },
                        )
                    }
                },
            )
            put(
                "reminderPreferences",
                buildJsonObject {
                    put("remindersEnabled", payload.reminderPreferences.remindersEnabled)
                    put("overdueRemindersEnabled", payload.reminderPreferences.overdueRemindersEnabled)
                    put("hideAmountsInNotifications", payload.reminderPreferences.hideAmountsInNotifications)
                },
            )
        }

        val dataString = dataObj.toString()
        val digestHex = sha256Hex(dataString.encodeToByteArray())

        val envelope = buildJsonObject {
            put("archiveVersion", payload.archiveVersion)
            put("schemaVersion", payload.schemaVersion)
            put("createdAtEpochMillis", payload.createdAtEpochMillis)
            put("dataSha256", digestHex)
            put("data", dataObj)
        }
        return envelope.toString().encodeToByteArray()
    }

    fun decode(bytes: ByteArray): Result<MoneyTaskBackupPayload> = runCatching {
        val root = jsonParser.parseToJsonElement(bytes.decodeToString()).jsonObject
        val archiveVersion = root.getValue("archiveVersion").jsonPrimitive.int
        require(archiveVersion == ARCHIVE_VERSION) {
            "Unsupported backup archive version: $archiveVersion"
        }

        val schemaVersion = root.getValue("schemaVersion").jsonPrimitive.int
        require(schemaVersion == SUPPORTED_SCHEMA_VERSION) {
            if (schemaVersion > SUPPORTED_SCHEMA_VERSION) {
                "Backup requires newer database schema v$schemaVersion (app supports v$SUPPORTED_SCHEMA_VERSION)"
            } else {
                "Unsupported legacy backup schema version: v$schemaVersion"
            }
        }

        val createdAt = root.getValue("createdAtEpochMillis").jsonPrimitive.long
        val expectedHash = root.getValue("dataSha256").jsonPrimitive.content
        val dataObj = root.getValue("data").jsonObject
        val actualHash = sha256Hex(dataObj.toString().encodeToByteArray())
        require(
            MessageDigest.isEqual(
                expectedHash.encodeToByteArray(),
                actualHash.encodeToByteArray(),
            ),
        ) {
            "Backup payload checksum verification failed"
        }

        val schemaMetadata = dataObj.reqArray("schemaMetadata").map { el ->
            val o = el.jsonObject
            SchemaMetadataEntity(
                metaKey = o.reqString("metaKey"),
                metaValue = o.reqString("metaValue"),
                updatedAtMillis = o.reqLong("updatedAtMillis"),
            )
        }

        val accounts = dataObj.reqArray("accounts").map { el ->
            val o = el.jsonObject
            AccountEntity(
                id = o.reqString("id"),
                name = o.reqString("name"),
                accountType = AccountType.valueOf(o.reqString("accountType")),
                currencyCode = o.reqString("currencyCode"),
                createdAt = o.reqLong("createdAt"),
                updatedAt = o.reqLong("updatedAt"),
                archivedAt = o.optLong("archivedAt"),
            )
        }

        val categories = dataObj.reqArray("categories").map { el ->
            val o = el.jsonObject
            CategoryEntity(
                id = o.reqString("id"),
                name = o.reqString("name"),
                categoryType = CategoryType.valueOf(o.reqString("categoryType")),
                iconKey = o.reqString("iconKey"),
                colorKey = o.reqString("colorKey"),
                isDefault = o.reqBoolean("isDefault"),
                archivedAt = o.optLong("archivedAt"),
            )
        }

        val importBatches = dataObj.reqArray("importBatches").map { el ->
            val o = el.jsonObject
            ImportBatchEntity(
                id = o.reqString("id"),
                source = o.reqString("source"),
                importedAt = o.reqLong("importedAt"),
                recordCount = o.reqInt("recordCount"),
                importStatus = ImportStatus.valueOf(o.reqString("importStatus")),
            )
        }

        val transactions = dataObj.reqArray("transactions").map { el ->
            val o = el.jsonObject
            TransactionEntity(
                id = o.reqString("id"),
                transactionType = TransactionType.valueOf(o.reqString("transactionType")),
                amountPaise = o.reqLong("amountPaise"),
                currencyCode = o.reqString("currencyCode"),
                accountId = o.optString("accountId"),
                fromAccountId = o.optString("fromAccountId"),
                toAccountId = o.optString("toAccountId"),
                categoryId = o.optString("categoryId"),
                paymentMethod = PaymentMethod.valueOf(o.reqString("paymentMethod")),
                upiReference = o.optString("upiReference"),
                description = o.reqString("description"),
                transactionDate = LocalDate.parse(o.reqString("transactionDate")),
                createdAt = o.reqLong("createdAt"),
                updatedAt = o.reqLong("updatedAt"),
                voidedAt = o.optLong("voidedAt"),
                voidReason = o.optString("voidReason"),
                replacedByTransactionId = o.optString("replacedByTransactionId"),
                transferGroupId = o.optString("transferGroupId"),
                importBatchId = o.optString("importBatchId"),
            )
        }

        val recurringRules = dataObj.reqArray("recurringRules").map { el ->
            val o = el.jsonObject
            RecurringRuleEntity(
                id = o.reqString("id"),
                title = o.reqString("title"),
                description = o.reqString("description"),
                taskType = TaskType.valueOf(o.reqString("taskType")),
                expectedAmountPaise = o.optLong("expectedAmountPaise"),
                currencyCode = o.reqString("currencyCode"),
                priority = TaskPriority.valueOf(o.reqString("priority")),
                defaultCategoryId = o.optString("defaultCategoryId"),
                frequency = RecurrenceFrequency.valueOf(o.reqString("frequency")),
                interval = o.reqInt("interval"),
                startDate = LocalDate.parse(o.reqString("startDate")),
                nextOccurrence = LocalDate.parse(o.reqString("nextOccurrence")),
                endDate = o.optString("endDate")?.let(LocalDate::parse),
                timezone = o.reqString("timezone"),
                enabled = o.reqBoolean("enabled"),
                reminderDaysBefore = o.optInt("reminderDaysBefore"),
            )
        }

        val moneyTasks = dataObj.reqArray("moneyTasks").map { el ->
            val o = el.jsonObject
            MoneyTaskEntity(
                id = o.reqString("id"),
                title = o.reqString("title"),
                description = o.reqString("description"),
                taskType = TaskType.valueOf(o.reqString("taskType")),
                expectedAmountPaise = o.optLong("expectedAmountPaise"),
                currencyCode = o.reqString("currencyCode"),
                dueDate = LocalDate.parse(o.reqString("dueDate")),
                reminderAtMillis = o.optLong("reminderAtMillis"),
                reminderDaysBefore = o.optInt("reminderDaysBefore"),
                useExactAlarm = o.reqBoolean("useExactAlarm"),
                lastRemindedStage = o.optString("lastRemindedStage"),
                priority = TaskPriority.valueOf(o.reqString("priority")),
                workflowStatus = TaskWorkflowStatus.valueOf(o.reqString("workflowStatus")),
                recurrenceRuleId = o.optString("recurrenceRuleId"),
                occurrenceKey = o.optString("occurrenceKey"),
                defaultCategoryId = o.optString("defaultCategoryId"),
                completedAt = o.optLong("completedAt"),
                archivedAt = o.optLong("archivedAt"),
                createdAt = o.reqLong("createdAt"),
                updatedAt = o.reqLong("updatedAt"),
            )
        }

        val taskPayments = dataObj.reqArray("taskPayments").map { el ->
            val o = el.jsonObject
            TaskPaymentEntity(
                id = o.reqString("id"),
                taskId = o.reqString("taskId"),
                transactionId = o.reqString("transactionId"),
                allocatedAmountPaise = o.reqLong("allocatedAmountPaise"),
                createdAt = o.reqLong("createdAt"),
            )
        }

        val budgets = dataObj.reqArray("budgets").map { el ->
            val o = el.jsonObject
            BudgetEntity(
                id = o.reqString("id"),
                categoryId = o.reqString("categoryId"),
                limitPaise = o.reqLong("limitPaise"),
                currencyCode = o.reqString("currencyCode"),
                period = BudgetPeriod.valueOf(o.reqString("period")),
                startDate = LocalDate.parse(o.reqString("startDate")),
                rolloverPolicy = RolloverPolicy.valueOf(o.reqString("rolloverPolicy")),
            )
        }

        val savingsGoals = dataObj.reqArray("savingsGoals").map { el ->
            val o = el.jsonObject
            SavingsGoalEntity(
                id = o.reqString("id"),
                title = o.reqString("title"),
                targetPaise = o.reqLong("targetPaise"),
                currencyCode = o.reqString("currencyCode"),
                deadline = o.optString("deadline")?.let(LocalDate::parse),
                status = GoalStatus.valueOf(o.reqString("status")),
            )
        }

        val goalAllocations = dataObj.reqArray("goalAllocations").map { el ->
            val o = el.jsonObject
            GoalAllocationEntity(
                id = o.reqString("id"),
                goalId = o.reqString("goalId"),
                amountPaise = o.reqLong("amountPaise"),
                linkedTransactionId = o.optString("linkedTransactionId"),
                createdAt = o.reqLong("createdAt"),
            )
        }

        val prefsObj = dataObj.getValue("reminderPreferences").jsonObject
        val reminderPrefs = ReminderPreferences(
            remindersEnabled = prefsObj.reqBoolean("remindersEnabled"),
            overdueRemindersEnabled = prefsObj.reqBoolean("overdueRemindersEnabled"),
            hideAmountsInNotifications = prefsObj.reqBoolean("hideAmountsInNotifications"),
        )

        MoneyTaskBackupPayload(
            archiveVersion = archiveVersion,
            schemaVersion = schemaVersion,
            createdAtEpochMillis = createdAt,
            schemaMetadata = schemaMetadata,
            accounts = accounts,
            categories = categories,
            importBatches = importBatches,
            transactions = transactions,
            recurringRules = recurringRules,
            moneyTasks = moneyTasks,
            taskPayments = taskPayments,
            budgets = budgets,
            savingsGoals = savingsGoals,
            goalAllocations = goalAllocations,
            reminderPreferences = reminderPrefs,
        )
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableString(key: String, value: String?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableLong(key: String, value: Long?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableInt(key: String, value: Int?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun JsonObject.reqArray(key: String): JsonArray = getValue(key).jsonArray
    private fun JsonObject.reqString(key: String): String {
        val p = getValue(key).jsonPrimitive
        require(p.isString) { "Expected string for $key" }
        return p.content
    }

    private fun JsonObject.optString(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return el.jsonPrimitive.content
    }

    private fun JsonObject.reqLong(key: String): Long = getValue(key).jsonPrimitive.long
    private fun JsonObject.optLong(key: String): Long? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return el.jsonPrimitive.long
    }

    private fun JsonObject.reqInt(key: String): Int = getValue(key).jsonPrimitive.int
    private fun JsonObject.optInt(key: String): Int? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return el.jsonPrimitive.int
    }

    private fun JsonObject.reqBoolean(key: String): Boolean = getValue(key).jsonPrimitive.boolean
}
