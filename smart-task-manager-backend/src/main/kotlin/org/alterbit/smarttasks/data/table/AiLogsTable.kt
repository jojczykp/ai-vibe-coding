package org.alterbit.smarttasks.data.table

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object AiLogsTable : Table("ai_prioritization_logs") {
    val id = uuid("id").autoGenerate()
    val taskId = uuid("task_id").references(TasksTable.id)
    val userId = uuid("user_id").references(UsersTable.id)
    val inputSnapshot = text("input_snapshot")   // stored as JSONB text
    val scoreOutput = double("score_output")
    val reasoning = text("reasoning").nullable()
    val modelVersion = varchar("model_version", 100)
    val triggeredAt = timestamp("triggered_at")

    override val primaryKey = PrimaryKey(id)
}

