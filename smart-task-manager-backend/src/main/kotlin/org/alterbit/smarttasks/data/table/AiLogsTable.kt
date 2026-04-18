package org.alterbit.smarttasks.data.table

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.json.jsonb

object AiLogsTable : Table("ai_prioritization_logs") {
    val id = uuid("id").autoGenerate()
    val taskId = uuid("task_id").references(TasksTable.id)
    val userId = uuid("user_id").references(UsersTable.id)
    /** Stored as JSONB; the value is a pre-serialised JSON object representing the task snapshot. */
    val inputSnapshot = jsonb("input_snapshot", serialize = { it }, deserialize = { it })
    val scoreOutput = double("score_output")
    val reasoning = text("reasoning").nullable()
    val modelVersion = varchar("model_version", 100)
    val triggeredAt = timestamp("triggered_at")

    override val primaryKey = PrimaryKey(id)
}

