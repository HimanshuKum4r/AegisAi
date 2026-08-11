package com.aegisai.backend.security;

import com.aegisai.backend.domain.entity.RefreshToken;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository);
        ReflectionTestUtils.setField(service, "refreshTokenExpiryDays", 30);
        ReflectionTestUtils.setField(service, "maxActiveRefreshTokens", 10);
    }

    private User user() {
        return User.builder().id(UUID.randomUUID()).email("u@x.com").build();
    }

    private RefreshToken activeToken(User user, String hash) {
        return RefreshToken.builder()
                .user(user)
                .tokenHash(hash)
                .isRevoked(false)
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .createdAt(Instant.now())
                .build();
    }

    @Test
    void createRefreshToken_storesHashOnlyAndReturnsRaw() {
        User user = user();

        String raw = service.createRefreshToken(user, "agent", "1.2.3.4");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        RefreshToken saved = captor.getValue();

        assertThat(saved.getTokenHash()).isNotEqualTo(raw);
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.sha256(raw));
        assertThat(saved.getUser()).isEqualTo(user);
    }

    @Test
    void rotateRefreshToken_revokesOldAndIssuesNew() {
        User user = user();
        String raw = "some-raw-refresh-token";
        String hash = RefreshTokenService.sha256(raw);

        when(repository.findByTokenHash(hash)).thenReturn(Optional.of(activeToken(user, hash)));
        when(repository.revokeIfActive(eq(hash), any())).thenReturn(1);

        RefreshTokenService.RotationResult result = service.rotateRefreshToken(raw, "agent", "1.2.3.4");

        assertThat(result.user()).isEqualTo(user);
        assertThat(result.refreshToken()).isNotBlank();
        verify(repository).revokeIfActive(eq(hash), any());
    }

    @Test
    void rotateRefreshToken_revokedTokenIsReuseAndRevokesAllSessions() {
        User user = user();
        String raw = "reused-refresh-token";
        String hash = RefreshTokenService.sha256(raw);

        RefreshToken revoked = activeToken(user, hash);
        revoked.setRevoked(true);
        when(repository.findByTokenHash(hash)).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.rotateRefreshToken(raw, "agent", "1.2.3.4"))
                .isInstanceOf(RefreshTokenService.RefreshTokenException.class)
                .hasMessageContaining("revoked");

        verify(repository).revokeAllByUserId(user.getId());
    }

    @Test
    void rotateRefreshToken_lostRotationRaceIsTreatedAsReuse() {
        User user = user();
        String raw = "race-refresh-token";
        String hash = RefreshTokenService.sha256(raw);

        when(repository.findByTokenHash(hash)).thenReturn(Optional.of(activeToken(user, hash)));
        when(repository.revokeIfActive(eq(hash), any())).thenReturn(0);

        assertThatThrownBy(() -> service.rotateRefreshToken(raw, "agent", "1.2.3.4"))
                .isInstanceOf(RefreshTokenService.RefreshTokenException.class);

        verify(repository).revokeAllByUserId(user.getId());
    }

    @Test
    void validateRefreshToken_rejectsRevokedToken() {
        User user = user();
        String raw = "unknown";
        String hash = RefreshTokenService.sha256(raw);

        when(repository.findByTokenHash(hash)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.validateRefreshToken(raw))
                .isInstanceOf(RefreshTokenService.RefreshTokenException.class);
    }

    @Test
    void enforceMaxActiveSessions_revokesOldestOnly() {
        User user = user();
        List<RefreshToken> sessions = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            RefreshToken t = activeToken(user, "hash-" + i);
            t.setCreatedAt(Instant.now().minus(12 - i, ChronoUnit.MINUTES));
            sessions.add(t);
        }
        when(repository.findAllByUserIdAndIsRevokedFalse(user.getId())).thenReturn(sessions);

        service.enforceMaxActiveSessions(user.getId(), 10);

        verify(repository).revokeByTokenHash("hash-0");
        verify(repository).revokeByTokenHash("hash-1");
        verify(repository, never()).revokeByTokenHash("hash-2");
    }

    @Test
    void revokeRefreshToken_revokesByHash() {
        String raw = "logout-me";
        service.revokeRefreshToken(raw);
        verify(repository).revokeByTokenHash(RefreshTokenService.sha256(raw));
    }
}