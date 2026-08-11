package com.aegisai.backend.security;

import com.aegisai.backend.domain.entity.RefreshToken;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService {

    private static final int TOKEN_BYTE_LENGTH = 64;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${aegis.security.jwt.refresh-token-expiry-days}")
    private int refreshTokenExpiryDays;

    @Value("${aegis.security.jwt.max-active-refresh-tokens:10}")
    private int maxActiveRefreshTokens;

    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * Creates a new refresh token for a user.
     * The raw token is returned to the client; only its SHA-256 hash is stored.
     * If the user already has too many active sessions, the oldest are revoked.
     *
     * @return raw (unhashed) refresh token string — returned once, never stored
     */
    @Transactional
    public String createRefreshToken(User user, String deviceInfo, String ipAddress) {
        String rawToken = generateSecureToken();
        String tokenHash = sha256(rawToken);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .deviceInfo(deviceInfo)
                .ipAddress(ipAddress)
                .expiresAt(Instant.now().plus(refreshTokenExpiryDays, ChronoUnit.DAYS))
                .build();

        refreshTokenRepository.save(refreshToken);
        enforceMaxActiveSessions(user.getId(), maxActiveRefreshTokens);
        log.debug("Refresh token created for user {}", user.getId());
        return rawToken;
    }

    /**
     * Validates and rotates a refresh token.
     * <p>
     * The operation is atomic: the old token is revoked via a single conditional
     * UPDATE, so a concurrent double-use of the same token cannot produce two
     * live tokens. If the token is reused after rotation (replay), ALL refresh
     * tokens for the user are revoked as a defensive measure.
     *
     * @return result containing the authenticated user and the new raw refresh token
     * @throws RefreshTokenException if token is invalid, expired, or revoked
     */
    @Transactional
    public RotationResult rotateRefreshToken(String rawToken, String deviceInfo, String ipAddress) {
        String tokenHash = sha256(rawToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new RefreshTokenException("Invalid refresh token"));

        if (!stored.isValid()) {
            // Token was already revoked or expired — this is reuse. Revoke all sessions.
            log.warn("Refresh token reuse detected for user {} — revoking all sessions", stored.getUser().getId());
            refreshTokenRepository.revokeAllByUserId(stored.getUser().getId());
            throw new RefreshTokenException("Refresh token has been revoked or expired. Please log in again.");
        }

        // Atomically revoke the old token. Returns 0 if another request already consumed it.
        int revoked = refreshTokenRepository.revokeIfActive(tokenHash, Instant.now());
        if (revoked == 0) {
            // Lost the rotation race — another request used this token concurrently. Treat as reuse.
            log.warn("Refresh token rotation race detected for user {} — revoking all sessions", stored.getUser().getId());
            refreshTokenRepository.revokeAllByUserId(stored.getUser().getId());
            throw new RefreshTokenException("Refresh token has been revoked or expired. Please log in again.");
        }

        // Issue new token
        String newToken = createRefreshToken(stored.getUser(), deviceInfo, ipAddress);
        return new RotationResult(stored.getUser(), newToken);
    }

    /**
     * Validates a refresh token without rotating it.
     * Used for /auth/logout and similar non-rotating operations.
     */
    @Transactional(readOnly = true)
    public User validateRefreshToken(String rawToken) {
        String tokenHash = sha256(rawToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new RefreshTokenException("Invalid refresh token"));

        if (!stored.isValid()) {
            throw new RefreshTokenException("Refresh token has been revoked or expired");
        }

        return stored.getUser();
    }

    /**
     * Revokes a specific refresh token (logout from current device).
     */
    @Transactional
    public void revokeRefreshToken(String rawToken) {
        String tokenHash = sha256(rawToken);
        refreshTokenRepository.revokeByTokenHash(tokenHash);
    }

    /**
     * Revokes ALL refresh tokens for a user (logout from all devices).
     */
    @Transactional
    public void revokeAllRefreshTokens(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId);
    }

    /**
     * Revokes the oldest active refresh tokens once the user exceeds the allowed
     * number of concurrent sessions.
     */
    @Transactional
    public void enforceMaxActiveSessions(UUID userId, int maxSessions) {
        if (maxSessions <= 0) {
            return;
        }
        var activeSessions = refreshTokenRepository.findAllByUserIdAndIsRevokedFalse(userId);
        if (activeSessions.size() > maxSessions) {
            int excess = activeSessions.size() - maxSessions;
            activeSessions.stream()
                    .sorted(java.util.Comparator.comparing(RefreshToken::getCreatedAt))
                    .limit(excess)
                    .forEach(t -> refreshTokenRepository.revokeByTokenHash(t.getTokenHash()));
            log.info("Revoked {} oldest session(s) for user {} (max {})", excess, userId, maxSessions);
        }
    }

    /**
     * Scheduled cleanup: removes expired and revoked tokens.
     * Runs daily at 3 AM to prevent table bloat.
     */
    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        refreshTokenRepository.deleteExpiredAndRevoked(Instant.now());
        log.info("Cleaned up expired/revoked refresh tokens");
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /**
     * Result of a successful refresh-token rotation.
     */
    public record RotationResult(User user, String refreshToken) {
    }

    public static class RefreshTokenException extends RuntimeException {
        public RefreshTokenException(String message) {
            super(message);
        }
    }
}