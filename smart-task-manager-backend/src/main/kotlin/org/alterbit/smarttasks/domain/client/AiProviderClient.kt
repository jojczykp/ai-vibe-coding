package org.alterbit.smarttasks.domain.client

import org.alterbit.smarttasks.domain.model.Task
import java.util.UUID

/**
 * Result returned by the AI provider for a single task scoring request.
 *
 * @property taskId   The task that was scored.
 * @property score    Priority score in the range [0.0, 100.0].
 * @property reasoning Optional human-readable explanation of the score.
 */
data class AiScoreResult(
    val taskId: UUID,
    val score: Double,
    val reasoning: String?,
)

/**
 * Domain interface for an AI provider that scores a list of tasks.
 * Implementations live in the `data/ai` layer and are injected via Koin.
 */
interface AiProviderClient {
    /**
     * Requests priority scores for each task in [tasks] on behalf of [userId].
     *
     * @return A list of [AiScoreResult] — one entry per task for which a score was obtained.
     *         Tasks that could not be scored are omitted from the result.
     */
    suspend fun score(tasks: List<Task>, userId: UUID): List<AiScoreResult>
}
