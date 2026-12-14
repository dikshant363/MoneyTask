package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.GoalStatus
import java.time.LocalDate

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "target_paise")
    val targetPaise: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'")
    val currencyCode: String = "INR",
    @ColumnInfo(name = "deadline")
    val deadline: LocalDate? = null,
    @ColumnInfo(name = "status", defaultValue = "'ACTIVE'")
    val status: GoalStatus = GoalStatus.ACTIVE,
)
