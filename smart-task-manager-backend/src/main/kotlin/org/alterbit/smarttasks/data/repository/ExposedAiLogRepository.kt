package org.alterbit.smarttasks.data.repository

import org.alterbit.smarttasks.data.table.AiLogsTable
import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import org.alterbit.smarttasks.domain.repository.AiLogRepository
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import java.util.UUID

class ExposedAiLogRepository : AiLogRepository {

    override suspend fun save(log: AiPrioritizationLog): AiPrioritizationLog = newSuspendedTransaction {
        AiLogsTable.insert {
            it[id] = log.id
            it[taskId] = log.taskId
            it[userId] = log.userId
            it[inputSnapshot] = log.inputSnapshot
            it[scoreOutput] = log.scoreOutput
            it[reasoning] = log.reasoning
            it[modelVersion] = log.modelVersion
            it[triggeredAt] = log.triggeredAt
        }
        log
    }

    override suspend fun findByTaskId(taskId: UUID): List<AiPrioritizationLog> = newSuspendedTransaction {
        AiLogsTable.selectAll()
            .where { AiLogsTable.taskId eq taskId }
            .map {
                AiPrioritizationLog(
                    id = it[AiLogsTable.id],
                    taskId = it[AiLogsTable.taskId],
                    userId = it[AiLogsTable.userId],
                    inputSnapshot = it[AiLogsTable.inputSnapshot],
                    scoreOutput = it[AiLogsTable.scoreOutput],
                    reasoning = it[AiLogsTable.reasoning],
                    modelVersion = it[AiLogsTable.modelVersion],
                    triggeredAt = it[AiLogsTable.triggeredAt],
                )
            }
    }
}

