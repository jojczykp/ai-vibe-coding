package org.alterbit.smarttasks.service

import org.alterbit.smarttasks.domain.model.User
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.mindrot.jbcrypt.BCrypt
import java.util.UUID

class UserService(private val userRepository: UserRepository) {

    suspend fun register(email: String, password: String, displayName: String): User {
        require(email.contains('@')) { "Invalid email address" }
        require(password.length >= 8) { "Password must be at least 8 characters" }
        require(displayName.isNotBlank()) { "Display name must not be blank" }
        check(userRepository.findByEmail(email) == null) { "Email already registered" }
        val passwordHash = BCrypt.hashpw(password, BCrypt.gensalt(12))
        return userRepository.create(email, passwordHash, displayName)
    }

    suspend fun authenticate(email: String, password: String): User? {
        val user = userRepository.findByEmail(email) ?: return null
        return if (BCrypt.checkpw(password, user.passwordHash)) user else null
    }

    suspend fun getById(id: UUID): User? = userRepository.findById(id)

    suspend fun update(id: UUID, displayName: String): User? {
        require(displayName.isNotBlank()) { "Display name must not be blank" }
        return userRepository.update(id, displayName)
    }

    suspend fun delete(id: UUID): Boolean = userRepository.delete(id)
}

