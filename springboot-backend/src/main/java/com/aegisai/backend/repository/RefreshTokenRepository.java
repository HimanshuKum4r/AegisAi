package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Query("SELECT r FROM RefreshToken r WHERE r.user.id = :userId AND r.isRevoked = false")
    List<RefreshToken> findAllByUserIdAndIsRevokedFalse(@Param("userId") UUID userId);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.isRevoked = true WHERE r.user.id = :userId")
    void revokeAllByUserId(@Param("userId") UUID userId);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.isRevoked = true WHERE r.tokenHash = :tokenHash")
    void revokeByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Atomically marks a refresh token as revoked ONLY if it is still currently valid.
     * Returns the number of rows updated (1 = this request won the rotation race,
     * 0 = the token was already revoked/expired — i.e. reuse).
     */
    @Modifying
    @Query("UPDATE RefreshToken r SET r.isRevoked = true, r.lastUsedAt = :now " +
            "WHERE r.tokenHash = :tokenHash AND r.isRevoked = false AND r.expiresAt > :now")
    int revokeIfActive(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :now OR r.isRevoked = true")
    void deleteExpiredAndRevoked(@Param("now") Instant now);

    @Query("SELECT COUNT(r) FROM RefreshToken r WHERE r.user.id = :userId AND r.isRevoked = false")
    long countByUserIdAndIsRevokedFalse(@Param("userId") UUID userId);
}
