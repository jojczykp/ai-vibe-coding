package org.alterbit.smarttasks.dto

import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(val status: String)

@Serializable
data class ReadyResponse(val status: String, val database: String)

@Serializable
data class ErrorResponse(val error: String, val message: String, val timestamp: String)
