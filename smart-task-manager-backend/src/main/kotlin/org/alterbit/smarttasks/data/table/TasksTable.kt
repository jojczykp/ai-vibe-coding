package org.alterbit.smarttasks.data.table

import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.date
import org.jetbrains.exposed.sql.javatime.timestamp
import org.postgresql.util.PGobject

object TasksTable : Table("tasks") {
    val id = uuid("id").autoGenerate()
    val userId = uuid("user_id").references(UsersTable.id)
    val categoryId = uuid("category_id").references(CategoriesTable.id).nullable()
    val title = varchar("title", 255)
    val description = text("description").nullable()
    val status = customEnumeration(
        name = "status",
        sql = "task_status",
        fromDb = { TaskStatus.valueOf(it as String) },
        toDb = { pgEnum("task_status", it.name) }
    ).default(TaskStatus.TODO)
    val priority = customEnumeration(
        name = "priority",
        sql = "task_priority",
        fromDb = { TaskPriority.valueOf(it as String) },
        toDb = { pgEnum("task_priority", it.name) }
    ).default(TaskPriority.MEDIUM)
    val aiPriorityScore = double("ai_priority_score").nullable()
    val dueDate = date("due_date").nullable()
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(id)

    private fun pgEnum(typeName: String, value: String) = PGobject().apply {
        type = typeName
        this.value = value
    }
}
