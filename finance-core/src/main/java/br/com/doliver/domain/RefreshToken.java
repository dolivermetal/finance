package br.com.doliver.domain;

import java.time.LocalDateTime;

/**
 * Refresh token persistido de forma opaca e hasheada.
 */
public interface RefreshToken {

    /**
     * ID único de identificação.
     */
    Long getId();

    /**
     * Hash SHA-256 do token.
     */
    String getTokenHash();

    /**
     * Família do token, mantida entre rotações.
     */
    String getFamily();

    /**
     * ID da credencial dona do token.
     */
    Long getCredentialId();

    /**
     * Data de expiração.
     */
    LocalDateTime getExpiration();

    /**
     * Data de revogação, se houver.
     */
    LocalDateTime getRevocationDate();

    /**
     * Data de cadastro.
     */
    LocalDateTime getCreationDate();

}
