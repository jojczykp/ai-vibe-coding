package org.alterbit.smarttasks.unit.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotBeEmpty
import org.alterbit.smarttasks.service.AuthService
import org.alterbit.smarttasks.unit.TEST_JWT_CONFIG
import org.alterbit.smarttasks.unit.aUser
import java.time.Instant

class AuthServiceTest : DescribeSpec({

    val service = AuthService(TEST_JWT_CONFIG)

    describe("createToken") {

        it("should return a signed JWT when user is valid") {
            val user = aUser()
            val token = service.createToken(user)

            token.shouldNotBeEmpty()
        }

        it("should embed userId claim in the token") {
            val user = aUser()
            val token = service.createToken(user)

            val decoded = JWT.require(Algorithm.HMAC256(TEST_JWT_CONFIG.secret))
                .withIssuer(TEST_JWT_CONFIG.issuer)
                .withAudience(TEST_JWT_CONFIG.audience)
                .build()
                .verify(token)

            decoded.getClaim("userId").asString() shouldBe user.id.toString()
        }

        it("should set correct issuer and audience in the token") {
            val user = aUser()
            val token = service.createToken(user)

            val decoded = JWT.decode(token)
            decoded.issuer shouldBe TEST_JWT_CONFIG.issuer
            decoded.audience.first() shouldBe TEST_JWT_CONFIG.audience
        }

        it("should set expiry equal to expirySeconds from config") {
            val before = Instant.now()
            val user = aUser()
            val token = service.createToken(user)
            val after = Instant.now()

            val decoded = JWT.decode(token)
            val expiry = decoded.expiresAt.toInstant()

            val minExpiry = before.plusSeconds(TEST_JWT_CONFIG.expirySeconds)
            val maxExpiry = after.plusSeconds(TEST_JWT_CONFIG.expirySeconds)

            expiry shouldNotBe null
            // Allow 5 seconds clock skew
            assert(expiry >= minExpiry.minusSeconds(5)) {
                "Token expires too soon: $expiry < $minExpiry"
            }
            assert(expiry <= maxExpiry.plusSeconds(5)) {
                "Token expires too late: $expiry > $maxExpiry"
            }
        }

        it("should produce a different token for each user") {
            val user1 = aUser()
            val user2 = aUser()

            val token1 = service.createToken(user1)
            val token2 = service.createToken(user2)

            token1 shouldNotBe token2
        }
    }

    describe("tokenExpiresAt") {

        it("should return an Instant approximately expirySeconds in the future") {
            val before = Instant.now()
            val expiry = service.tokenExpiresAt()
            val after = Instant.now()

            val minExpiry = before.plusSeconds(TEST_JWT_CONFIG.expirySeconds)
            val maxExpiry = after.plusSeconds(TEST_JWT_CONFIG.expirySeconds)

            assert(expiry >= minExpiry.minusSeconds(1)) {
                "Expiry too soon: $expiry < $minExpiry"
            }
            assert(expiry <= maxExpiry.plusSeconds(1)) {
                "Expiry too late: $expiry > $maxExpiry"
            }
        }

        it("should return a future Instant") {
            val expiry = service.tokenExpiresAt()
            assert(expiry.isAfter(Instant.now())) {
                "tokenExpiresAt() returned a past Instant: $expiry"
            }
        }
    }
})
