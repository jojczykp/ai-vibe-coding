package org.alterbit.smarttasks.domain.repository

import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import java.util.UUID

interface AiLogRepository {
    suspend fun save(log: AiPrioritizationLog): AiPrioritizationLog
    suspend fun findByTaskId(taskId: UUID): List<AiPrioritizationLog>
}

