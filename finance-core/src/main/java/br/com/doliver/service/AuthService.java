package br.com.doliver.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.doliver.database.entity.CredentialEntity;
import br.com.doliver.database.entity.PersonEntity;
import br.com.doliver.database.entity.RefreshTokenEntity;
import br.com.doliver.database.repository.CredentialRepository;
import br.com.doliver.database.repository.impl.PersonSpringDataRepository;
import br.com.doliver.domain.Person;
import br.com.doliver.service.exception.InvalidCredentialsException;
import br.com.doliver.service.exception.LoginAlreadyExistsException;
import br.com.doliver.service.password.PasswordHasher;

@Slf4j
@Service
public class AuthService {

    private static final int MIN_PASSWORD_BYTES = 12;

    private static final int MAX_PASSWORD_BYTES = 72;

    private static final int MAX_LOGIN_LENGTH = 150;

    private static final int MAX_NAME_LENGTH = 50;

    private final PersonSpringDataRepository personRepository;

    private final CredentialRepository credentialRepository;

    private final RefreshTokenManager refreshTokenManager;

    private final PasswordHasher passwordHasher;

    private final String dummyPasswordHash;

    public AuthService(
        final PersonSpringDataRepository personRepository,
        final CredentialRepository credentialRepository,
        final RefreshTokenManager refreshTokenManager,
        final PasswordHasher passwordHasher) {
        this.personRepository = personRepository;
        this.credentialRepository = credentialRepository;
        this.refreshTokenManager = refreshTokenManager;
        this.passwordHasher = passwordHasher;
        this.dummyPasswordHash = passwordHasher.hash(UUID.randomUUID().toString());
    }

    @Transactional
    public Person register(final String name, final String login, final String rawPassword) {
        final String normalizedLogin = normalizeLogin(login);
        final String normalizedName = normalizeName(name);
        validatePassword(rawPassword);

        if (this.credentialRepository.existsByLogin(normalizedLogin)) {
            throw new LoginAlreadyExistsException();
        }

        final PersonEntity person = new PersonEntity(UUID.randomUUID(), normalizedName, LocalDateTime.now());
        final PersonEntity savedPerson = this.personRepository.save(person);

        final CredentialEntity credential = new CredentialEntity(
            savedPerson.getId(),
            normalizedLogin,
            this.passwordHasher.hash(rawPassword),
            true
        );

        try {
            this.credentialRepository.save(credential);
        } catch (DataIntegrityViolationException e) {
            log.error("msg=login already exists, login={}", normalizedLogin);
            throw new LoginAlreadyExistsException(e);
        }

        log.info("msg=credential created, personCode={}, login={}", savedPerson.getCode(), normalizedLogin);
        return savedPerson;
    }

    @Transactional
    public AuthSession login(final String login, final String rawPassword) {
        final String normalizedLogin = normalizeLogin(login);
        final Optional<CredentialEntity> credentialOptional = this.credentialRepository.findByLogin(normalizedLogin);

        if (credentialOptional.isEmpty()) {
            this.passwordHasher.matches(Objects.toString(rawPassword, ""), this.dummyPasswordHash);
            throw new InvalidCredentialsException();
        }

        final CredentialEntity credential = credentialOptional.get();
        final boolean passwordMatches = this.passwordHasher.matches(
            Objects.toString(rawPassword, ""),
            credential.getPasswordHash()
        );
        if (!credential.isActive() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        final PersonEntity person = this.personRepository.findById(credential.getPersonId())
            .orElseThrow(InvalidCredentialsException::new);

        log.info("msg=login succeeded, personCode={}, login={}", person.getCode(), normalizedLogin);
        return issueSession(credential, person, UUID.randomUUID().toString());
    }

    @Transactional
    public Optional<AuthSession> refresh(final String rawRefreshToken) {
        final Optional<RefreshTokenEntity> tokenOptional = this.refreshTokenManager.findForUpdate(rawRefreshToken);
        if (tokenOptional.isEmpty()) {
            return Optional.empty();
        }

        final RefreshTokenEntity current = tokenOptional.get();
        final LocalDateTime now = LocalDateTime.now();

        if (Objects.nonNull(current.getRevocationDate())) {
            this.refreshTokenManager.revokeFamily(current.getFamily());
            log.warn("msg=refresh token reuse detected, family={}", current.getFamily());
            return Optional.empty();
        }

        if (!current.getExpiration().isAfter(now)) {
            return Optional.empty();
        }

        final Optional<CredentialEntity> credentialOptional = this.credentialRepository.findById(current.getCredentialId());
        if (credentialOptional.isEmpty()) {
            this.refreshTokenManager.revokeFamily(current.getFamily());
            return Optional.empty();
        }

        final CredentialEntity credential = credentialOptional.get();
        if (!credential.isActive()) {
            this.refreshTokenManager.revokeFamily(current.getFamily());
            return Optional.empty();
        }

        final Optional<PersonEntity> personOptional = this.personRepository.findById(credential.getPersonId());
        if (personOptional.isEmpty()) {
            this.refreshTokenManager.revokeFamily(current.getFamily());
            return Optional.empty();
        }

        this.refreshTokenManager.revoke(current);
        return Optional.of(issueSession(credential, personOptional.get(), current.getFamily()));
    }

    @Transactional
    public void logout(final String rawRefreshToken) {
        this.refreshTokenManager.findForUpdate(rawRefreshToken)
            .ifPresent(this.refreshTokenManager::revoke);
    }

    private AuthSession issueSession(
        final CredentialEntity credential,
        final PersonEntity person,
        final String family) {

        final String rawRefreshToken = this.refreshTokenManager.issue(credential.getId(), family);
        return new AuthSession(person.getCode().toString(), rawRefreshToken);
    }

    private String normalizeLogin(final String login) {
        if (Objects.isNull(login) || login.isBlank()) {
            throw new IllegalArgumentException("login can't be null or empty");
        }

        final String normalized = login.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_LOGIN_LENGTH) {
            throw new IllegalArgumentException("login can't be longer than " + MAX_LOGIN_LENGTH);
        }

        return normalized;
    }

    private String normalizeName(final String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException("name can't be null or empty");
        }

        final String normalized = name.trim();
        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("name can't be longer than " + MAX_NAME_LENGTH);
        }

        return normalized;
    }

    private void validatePassword(final String rawPassword) {
        if (Objects.isNull(rawPassword)) {
            throw new IllegalArgumentException("password can't be null");
        }

        final int length = rawPassword.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_PASSWORD_BYTES || length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException(
                "password must have between " + MIN_PASSWORD_BYTES + " and " + MAX_PASSWORD_BYTES + " bytes"
            );
        }
    }
}
