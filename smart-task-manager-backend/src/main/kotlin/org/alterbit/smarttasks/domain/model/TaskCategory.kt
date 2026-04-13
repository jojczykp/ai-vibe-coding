package org.alterbit.smarttasks.domain.model

import java.time.Instant
import java.util.UUID

data class TaskCategory(
    val id: UUID,
    val userId: UUID,
    val name: String,
    val colorHex: String?,
    val createdAt: Instant,
)

