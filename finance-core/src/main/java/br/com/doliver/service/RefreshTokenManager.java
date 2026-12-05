package br.com.doliver.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.doliver.database.entity.RefreshTokenEntity;
import br.com.doliver.database.repository.RefreshTokenRepository;

@Slf4j
@Service
public class RefreshTokenManager {

    private static final int REFRESH_TOKEN_BYTES = 32;

    private static final long CLEANUP_RETENTION_DAYS = 30;

    private final RefreshTokenRepository repository;

    private final SecureRandom secureRandom = new SecureRandom();

    private final Duration refreshTtl;

    public RefreshTokenManager(
        final RefreshTokenRepository repository,
        @Value("${security.jwt.refresh-ttl:PT168H}") final Duration refreshTtl) {
        this.repository = repository;
        this.refreshTtl = refreshTtl;
    }

    @Transactional
    public String issue(final Long credentialId, final String family) {
        final String rawToken = generate();
        final LocalDateTime expiration = LocalDateTime.now().plus(this.refreshTtl);
        this.repository.save(new RefreshTokenEntity(hash(rawToken), family, credentialId, expiration));
        return rawToken;
    }

    @Transactional
    public Optional<RefreshTokenEntity> findForUpdate(final String rawToken) {
        if (Objects.isNull(rawToken) || rawToken.isBlank()) {
            return Optional.empty();
        }
        return this.repository.findByTokenHashForUpdate(hash(rawToken));
    }

    @Transactional
    public void revoke(final RefreshTokenEntity token) {
        if (Objects.isNull(token.getRevocationDate())) {
            token.setRevocationDate(LocalDateTime.now());
            this.repository.save(token);
        }
    }

    @Transactional
    public void revokeFamily(final String family) {
        this.repository.revokeFamily(family, LocalDateTime.now());
    }

    @Transactional
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanupExpiredTokens() {
        final LocalDateTime limit = LocalDateTime.now().minusDays(CLEANUP_RETENTION_DAYS);
        final long removed = this.repository.deleteByExpirationBefore(limit);
        log.info("msg=expired refresh tokens removed, count={}", removed);
    }

    private String generate() {
        final byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        this.secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(final String rawToken) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
