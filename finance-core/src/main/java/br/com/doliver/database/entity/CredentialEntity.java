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
import org.hibernate.annotations.UpdateTimestamp;

import br.com.doliver.domain.Credential;

@Getter
@Setter
@ToString(exclude = "passwordHash")
@Entity
@Table(name = "credential",
    indexes = {
        @Index(name = "credential_pk", columnList = "idt_credential", unique = true)
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "credential_uk01", columnNames = "des_login"),
        @UniqueConstraint(name = "credential_uk02", columnNames = "idt_person")
    }
)
@NoArgsConstructor
public class CredentialEntity implements Credential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "idt_credential", nullable = false, unique = true)
    private Long id;

    @Column(name = "idt_person", nullable = false)
    private Long personId;

    @Column(name = "des_login", nullable = false, length = 150)
    private String login;

    @Column(name = "des_password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "ind_active", nullable = false, length = 1)
    private String active;

    @CreationTimestamp
    @Column(name = "dat_creation", nullable = false)
    private LocalDateTime creationDate;

    @UpdateTimestamp
    @Column(name = "dat_update", nullable = false)
    private LocalDateTime updateDate;

    public CredentialEntity(final Credential credential) {
        this.id = credential.getId();
        this.personId = credential.getPersonId();
        this.login = credential.getLogin();
        this.passwordHash = credential.getPasswordHash();
        this.active = credential.isActive() ? "Y" : "N";
        this.creationDate = credential.getCreationDate();
        this.updateDate = credential.getUpdateDate();

        this.validate();
        this.generateDefaultValues();
    }

    public CredentialEntity(
        final Long personId,
        final String login,
        final String passwordHash,
        final boolean active) {
        this.personId = personId;
        this.login = login;
        this.passwordHash = passwordHash;
        this.active = active ? "Y" : "N";

        this.validate();
    }

    @Override
    public boolean isActive() {
        return "Y".equals(this.active);
    }

    private void validate() {
        if (Objects.isNull(this.personId)) {
            throw new IllegalArgumentException("personId can't be null");
        }

        if (Objects.isNull(this.login) || this.login.isEmpty()) {
            throw new IllegalArgumentException("login can't be null or empty");
        }

        if (Objects.isNull(this.passwordHash) || this.passwordHash.isEmpty()) {
            throw new IllegalArgumentException("passwordHash can't be null or empty");
        }
    }

    private void generateDefaultValues() {
        if (Objects.isNull(this.active)) {
            this.active = "Y";
        }
    }
}
