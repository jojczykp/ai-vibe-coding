package org.alterbit.smarttasks.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import org.alterbit.smarttasks.config.JwtConfig
import org.alterbit.smarttasks.domain.model.User
import java.time.Instant
import java.util.Date

/**
 * Responsible for minting JWT access tokens.
 * Keeping this logic out of the route layer keeps the route thin and makes token creation testable.
 */
class AuthService(private val jwtConfig: JwtConfig) {

    /**
     * Creates a signed JWT access token for the given [user].
     *
     * The token includes the following claims:
     * - `iss` (issuer) — from [JwtConfig.issuer]
     * - `aud` (audience) — from [JwtConfig.audience]
     * - `userId` — the user's UUID as a string; extracted on every authenticated request by
     *   [org.alterbit.smarttasks.plugins.userId]
     * - `exp` (expiry) — `now + JwtConfig.expirySeconds`
     *
     * The token is signed with HMAC-256 using [JwtConfig.secret].
     *
     * @return the compact, URL-safe JWT string suitable for use as a Bearer token.
     */
    fun createToken(user: User): String {
        val expiresAt = Instant.now().plusSeconds(jwtConfig.expirySeconds)
        return JWT.create()
            .withIssuer(jwtConfig.issuer)
            .withAudience(jwtConfig.audience)
            .withClaim("userId", user.id.toString())
            .withExpiresAt(Date.from(expiresAt))
            .sign(Algorithm.HMAC256(jwtConfig.secret))
    }

    /**
     * Returns the expiry [Instant] for a newly issued token (now + [JwtConfig.expirySeconds]).
     */
    fun tokenExpiresAt(): Instant = Instant.now().plusSeconds(jwtConfig.expirySeconds)
}
