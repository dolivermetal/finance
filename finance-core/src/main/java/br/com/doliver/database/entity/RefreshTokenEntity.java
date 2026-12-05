package br.com.doliver.database.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import br.com.doliver.domain.RefreshToken;

@Getter
@Setter
@ToString(exclude = "tokenHash")
@Entity
@Table(name = "refresh_token",
    indexes = {
        @Index(name = "refresh_token_pk", columnList = "idt_refresh_token", unique = true),
        @Index(name = "refresh_token_ix01", columnList = "idt_credential, cod_family")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "refresh_token_uk01", columnNames = "cod_token_hash")
    }
)
@NoArgsConstructor
public class RefreshTokenEntity implements RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "idt_refresh_token", nullable = false, unique = true)
    private Long id;

    @Column(name = "cod_token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "cod_family", nullable = false, length = 40)
    private String family;

    @Column(name = "idt_credential", nullable = false)
    private Long credentialId;

    @Column(name = "dat_expiration", nullable = false)
    private LocalDateTime expiration;

    @Column(name = "dat_revocation")
    private LocalDateTime revocationDate;

    @CreationTimestamp
    @Column(name = "dat_creation", nullable = false)
    private LocalDateTime creationDate;

    public RefreshTokenEntity(final RefreshToken refreshToken) {
        this.id = refreshToken.getId();
        this.tokenHash = refreshToken.getTokenHash();
        this.family = refreshToken.getFamily();
        this.credentialId = refreshToken.getCredentialId();
        this.expiration = refreshToken.getExpiration();
        this.revocationDate = refreshToken.getRevocationDate();
        this.creationDate = refreshToken.getCreationDate();

        this.validate();
    }

    public RefreshTokenEntity(
        final String tokenHash,
        final String family,
        final Long credentialId,
        final LocalDateTime expiration) {
        this.tokenHash = tokenHash;
        this.family = family;
        this.credentialId = credentialId;
        this.expiration = expiration;

        this.validate();
    }

    private void validate() {
        validateTokenHash();
        validateFamily();
        validateCredentialId();
        validateExpiration();
    }

    private void validateTokenHash() {
        if (Objects.isNull(this.tokenHash) || this.tokenHash.isEmpty()) {
            throw new IllegalArgumentException("tokenHash can't be null or empty");
        }
    }

    private void validateFamily() {
        if (Objects.isNull(this.family) || this.family.isEmpty()) {
            throw new IllegalArgumentException("family can't be null or empty");
        }
    }

    private void validateCredentialId() {
        if (Objects.isNull(this.credentialId)) {
            throw new IllegalArgumentException("credentialId can't be null");
        }
    }

    private void validateExpiration() {
        if (Objects.isNull(this.expiration)) {
            throw new IllegalArgumentException("expiration can't be null");
        }
    }
}
