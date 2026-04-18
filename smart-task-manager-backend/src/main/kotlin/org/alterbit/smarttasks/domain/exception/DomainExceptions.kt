package org.alterbit.smarttasks.domain.exception

/** Thrown when a task is not found (or not owned by the requesting user). Maps to HTTP 404. */
class TaskNotFoundException(message: String = "Task not found") : RuntimeException(message)

/** Thrown when a category is not found. Maps to HTTP 404. */
class CategoryNotFoundException(message: String = "Category not found") : RuntimeException(message)

/** Thrown when a user is not found. Maps to HTTP 404. */
class UserNotFoundException(message: String = "User not found") : RuntimeException(message)

/**
 * Thrown when a category is referenced but not owned by the user (e.g. assigning a foreign category to a task).
 * Maps to HTTP 404 to avoid leaking existence information.
 * Extends [IllegalStateException] so existing unit tests using `shouldThrow<IllegalStateException>` continue to pass.
 */
class CategoryNotOwnedException(message: String = "Category not found") : IllegalStateException(message)

/**
 * Thrown when a category name already exists for the user.
 * Maps to HTTP 409. Extends [IllegalStateException] so existing tests continue to pass.
 */
class CategoryAlreadyExistsException(message: String = "Category name already exists") : IllegalStateException(message)

/**
 * Thrown when attempting to register with an already-used email address.
 * Maps to HTTP 409. Extends [IllegalStateException] so existing tests continue to pass.
 */
class EmailAlreadyRegisteredException(message: String = "Email already registered") : IllegalStateException(message)

/** Thrown when login credentials are invalid. Maps to HTTP 401. */
class InvalidCredentialsException(message: String = "Invalid credentials") : RuntimeException(message)

/**
 * Thrown when an AI-prioritization rate limit is exceeded.
 * Maps to HTTP 429. Extends [IllegalStateException] so existing tests continue to pass.
 */
class RateLimitExceededException(message: String) : IllegalStateException(message)

/**
 * Thrown when client-supplied input violates a validation rule.
 * Maps to HTTP 400. Extends [IllegalArgumentException] so existing tests continue to pass.
 */
class InvalidInputException(message: String) : IllegalArgumentException(message)
