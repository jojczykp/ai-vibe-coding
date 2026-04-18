package org.alterbit.smarttasks.service

import org.alterbit.smarttasks.domain.exception.EmailAlreadyRegisteredException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.model.User
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.mindrot.jbcrypt.BCrypt
import java.util.UUID

private const val BCRYPT_WORK_FACTOR = 12
private const val MAX_DISPLAY_NAME_LENGTH = 100

class UserService(private val userRepository: UserRepository) {

    suspend fun register(email: String, password: String, displayName: String): User {
        if (!email.contains('@')) throw InvalidInputException("Invalid email address")
        if (password.length < 8) throw InvalidInputException("Password must be at least 8 characters")
        if (displayName.isBlank()) throw InvalidInputException("Display name must not be blank")
        if (displayName.length > MAX_DISPLAY_NAME_LENGTH) {
            throw InvalidInputException("Display name must not exceed $MAX_DISPLAY_NAME_LENGTH characters")
        }
        if (userRepository.findByEmail(email) != null) throw EmailAlreadyRegisteredException()
        val passwordHash = BCrypt.hashpw(password, BCrypt.gensalt(BCRYPT_WORK_FACTOR))
        return userRepository.create(email, passwordHash, displayName)
    }

    suspend fun authenticate(email: String, password: String): User? {
        val user = userRepository.findByEmail(email) ?: return null
        return if (BCrypt.checkpw(password, user.passwordHash)) user else null
    }

    suspend fun getById(id: UUID): User? = userRepository.findById(id)

    suspend fun update(id: UUID, displayName: String): User? {
        if (displayName.isBlank()) throw InvalidInputException("Display name must not be blank")
        if (displayName.length > MAX_DISPLAY_NAME_LENGTH) {
            throw InvalidInputException("Display name must not exceed $MAX_DISPLAY_NAME_LENGTH characters")
        }
        return userRepository.update(id, displayName)
    }

    suspend fun delete(id: UUID): Boolean = userRepository.delete(id)
}

