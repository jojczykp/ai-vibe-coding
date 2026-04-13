package org.alterbit.smarttasks.domain.model

import java.time.Instant
import java.util.UUID

data class AiPrioritizationLog(
    val id: UUID,
    val taskId: UUID,
    val userId: UUID,
    val inputSnapshot: String,
    val scoreOutput: Double,
    val reasoning: String?,
    val modelVersion: String,
    val triggeredAt: Instant,
)

