package com.moneytask.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit non-destructive Room database migrations.
 * All DDL statements match Room's exported schema JSON exactly.
 */
object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Preserve existing v1 schema_metadata rows and add all 10 Phase 4 tables & indexes.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `account_type` TEXT NOT NULL, `currency_code` TEXT NOT NULL DEFAULT 'INR', `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `archived_at` INTEGER, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_accounts_archived_at` ON `accounts` (`archived_at`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category_type` TEXT NOT NULL, `icon_key` TEXT NOT NULL, `color_key` TEXT NOT NULL, `is_default` INTEGER NOT NULL, `archived_at` INTEGER, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_categories_category_type_archived_at` ON `categories` (`category_type`, `archived_at`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `import_batches` (`id` TEXT NOT NULL, `source` TEXT NOT NULL, `imported_at` INTEGER NOT NULL, `record_count` INTEGER NOT NULL, `import_status` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `transaction_type` TEXT NOT NULL, `amount_paise` INTEGER NOT NULL, `currency_code` TEXT NOT NULL DEFAULT 'INR', `account_id` TEXT, `from_account_id` TEXT, `to_account_id` TEXT, `category_id` TEXT, `payment_method` TEXT NOT NULL DEFAULT 'OTHER', `upi_reference` TEXT, `description` TEXT NOT NULL DEFAULT '', `transaction_date` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `voided_at` INTEGER, `transfer_group_id` TEXT, `import_batch_id` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`from_account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`to_account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`import_batch_id`) REFERENCES `import_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_transaction_date` ON `transactions` (`transaction_date`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_account_id_voided_at` ON `transactions` (`account_id`, `voided_at`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_from_account_id_voided_at` ON `transactions` (`from_account_id`, `voided_at`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_to_account_id_voided_at` ON `transactions` (`to_account_id`, `voided_at`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_category_id_voided_at` ON `transactions` (`category_id`, `voided_at`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_transfer_group_id` ON `transactions` (`transfer_group_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_import_batch_id` ON `transactions` (`import_batch_id`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL DEFAULT '', `task_type` TEXT NOT NULL, `expected_amount_paise` INTEGER, `currency_code` TEXT NOT NULL DEFAULT 'INR', `priority` TEXT NOT NULL DEFAULT 'MEDIUM', `default_category_id` TEXT, `frequency` TEXT NOT NULL, `interval` INTEGER NOT NULL DEFAULT 1, `start_date` INTEGER NOT NULL, `next_occurrence` INTEGER NOT NULL, `end_date` INTEGER, `timezone` TEXT NOT NULL, `enabled` INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(`id`), FOREIGN KEY(`default_category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recurring_rules_enabled_next_occurrence` ON `recurring_rules` (`enabled`, `next_occurrence`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recurring_rules_default_category_id` ON `recurring_rules` (`default_category_id`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `money_tasks` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL DEFAULT '', `task_type` TEXT NOT NULL, `expected_amount_paise` INTEGER, `currency_code` TEXT NOT NULL DEFAULT 'INR', `due_date` INTEGER NOT NULL, `reminder_at_millis` INTEGER, `use_exact_alarm` INTEGER NOT NULL DEFAULT 0, `priority` TEXT NOT NULL DEFAULT 'MEDIUM', `workflow_status` TEXT NOT NULL DEFAULT 'PENDING', `recurrence_rule_id` TEXT, `occurrence_key` TEXT, `default_category_id` TEXT, `completed_at` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`recurrence_rule_id`) REFERENCES `recurring_rules`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`default_category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_money_tasks_workflow_status_due_date` ON `money_tasks` (`workflow_status`, `due_date`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_money_tasks_recurrence_rule_id` ON `money_tasks` (`recurrence_rule_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_money_tasks_default_category_id` ON `money_tasks` (`default_category_id`)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_money_tasks_occurrence_key` ON `money_tasks` (`occurrence_key`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `task_payments` (`id` TEXT NOT NULL, `task_id` TEXT NOT NULL, `transaction_id` TEXT NOT NULL, `allocated_amount_paise` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`task_id`) REFERENCES `money_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`transaction_id`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_payments_task_id` ON `task_payments` (`task_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_payments_transaction_id` ON `task_payments` (`transaction_id`)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_payments_task_id_transaction_id` ON `task_payments` (`task_id`, `transaction_id`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `budgets` (`id` TEXT NOT NULL, `category_id` TEXT NOT NULL, `limit_paise` INTEGER NOT NULL, `currency_code` TEXT NOT NULL DEFAULT 'INR', `period` TEXT NOT NULL, `start_date` INTEGER NOT NULL, `rollover_policy` TEXT NOT NULL DEFAULT 'NONE', PRIMARY KEY(`id`), FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_category_id_period_start_date` ON `budgets` (`category_id`, `period`, `start_date`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `savings_goals` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `target_paise` INTEGER NOT NULL, `currency_code` TEXT NOT NULL DEFAULT 'INR', `deadline` INTEGER, `status` TEXT NOT NULL DEFAULT 'ACTIVE', PRIMARY KEY(`id`))",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `goal_allocations` (`id` TEXT NOT NULL, `goal_id` TEXT NOT NULL, `amount_paise` INTEGER NOT NULL, `linked_transaction_id` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`goal_id`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`linked_transaction_id`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_goal_allocations_goal_id` ON `goal_allocations` (`goal_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_goal_allocations_linked_transaction_id` ON `goal_allocations` (`linked_transaction_id`)",
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `transactions` ADD COLUMN `void_reason` TEXT")
            db.execSQL("ALTER TABLE `transactions` ADD COLUMN `replaced_by_transaction_id` TEXT")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_replaced_by_transaction_id` ON `transactions` (`replaced_by_transaction_id`)",
            )
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `money_tasks` ADD COLUMN `reminder_days_before` INTEGER")
            db.execSQL("ALTER TABLE `money_tasks` ADD COLUMN `last_reminded_stage` TEXT")
            db.execSQL("ALTER TABLE `money_tasks` ADD COLUMN `archived_at` INTEGER")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_money_tasks_archived_at` ON `money_tasks` (`archived_at`)",
            )
            db.execSQL("ALTER TABLE `recurring_rules` ADD COLUMN `reminder_days_before` INTEGER")
        }
    }
}
