package com.moneytask.app.core.database

import androidx.room.TypeConverter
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
import java.time.LocalDate

class DatabaseTypeConverters {

    @TypeConverter
    fun localDateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

    @TypeConverter fun fromAccountType(v: AccountType): String = v.name
    @TypeConverter fun toAccountType(v: String): AccountType = AccountType.valueOf(v)

    @TypeConverter fun fromCategoryType(v: CategoryType): String = v.name
    @TypeConverter fun toCategoryType(v: String): CategoryType = CategoryType.valueOf(v)

    @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name
    @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromPaymentMethod(v: PaymentMethod): String = v.name
    @TypeConverter fun toPaymentMethod(v: String): PaymentMethod = PaymentMethod.valueOf(v)

    @TypeConverter fun fromTaskType(v: TaskType): String = v.name
    @TypeConverter fun toTaskType(v: String): TaskType = TaskType.valueOf(v)

    @TypeConverter fun fromTaskPriority(v: TaskPriority): String = v.name
    @TypeConverter fun toTaskPriority(v: String): TaskPriority = TaskPriority.valueOf(v)

    @TypeConverter fun fromTaskWorkflowStatus(v: TaskWorkflowStatus): String = v.name
    @TypeConverter fun toTaskWorkflowStatus(v: String): TaskWorkflowStatus = TaskWorkflowStatus.valueOf(v)

    @TypeConverter fun fromRecurrenceFrequency(v: RecurrenceFrequency): String = v.name
    @TypeConverter fun toRecurrenceFrequency(v: String): RecurrenceFrequency = RecurrenceFrequency.valueOf(v)

    @TypeConverter fun fromBudgetPeriod(v: BudgetPeriod): String = v.name
    @TypeConverter fun toBudgetPeriod(v: String): BudgetPeriod = BudgetPeriod.valueOf(v)

    @TypeConverter fun fromRolloverPolicy(v: RolloverPolicy): String = v.name
    @TypeConverter fun toRolloverPolicy(v: String): RolloverPolicy = RolloverPolicy.valueOf(v)

    @TypeConverter fun fromGoalStatus(v: GoalStatus): String = v.name
    @TypeConverter fun toGoalStatus(v: String): GoalStatus = GoalStatus.valueOf(v)

    @TypeConverter fun fromImportStatus(v: ImportStatus): String = v.name
    @TypeConverter fun toImportStatus(v: String): ImportStatus = ImportStatus.valueOf(v)
}
