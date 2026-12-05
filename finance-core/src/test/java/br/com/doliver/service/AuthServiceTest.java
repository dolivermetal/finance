package br.com.doliver.service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import br.com.doliver.database.entity.CredentialEntity;
import br.com.doliver.database.entity.PersonEntity;
import br.com.doliver.database.entity.RefreshTokenEntity;
import br.com.doliver.database.repository.CredentialRepository;
import br.com.doliver.database.repository.impl.PersonSpringDataRepository;
import br.com.doliver.domain.Person;
import br.com.doliver.service.exception.InvalidCredentialsException;
import br.com.doliver.service.exception.LoginAlreadyExistsException;
import br.com.doliver.service.password.PasswordHasher;

class AuthServiceTest {

    private static final String LOGIN = "user@test.com";

    private static final String PASSWORD = "test-password-123";

    private static final String NAME = "Nome";

    private static final String HASH_PREFIX = "hash:";

    private PersonSpringDataRepository personRepository;

    private CredentialRepository credentialRepository;

    private RefreshTokenManager refreshTokenManager;

    private AuthService service;

    @BeforeEach
    void setup() {
        this.personRepository = Mockito.mock(PersonSpringDataRepository.class);
        this.credentialRepository = Mockito.mock(CredentialRepository.class);
        this.refreshTokenManager = Mockito.mock(RefreshTokenManager.class);
        this.service = new AuthService(
            this.personRepository,
            this.credentialRepository,
            this.refreshTokenManager,
            new FakePasswordHasher()
        );
    }

    @Test
    @DisplayName("Deve registrar pessoa e credencial")
    void shouldRegister() {
        Mockito.when(this.credentialRepository.existsByLogin(LOGIN)).thenReturn(false);
        Mockito.when(this.personRepository.save(Mockito.any(PersonEntity.class)))
            .thenAnswer(invocation -> {
                final PersonEntity person = invocation.getArgument(0);
                person.setId(1L);
                return person;
            });

        final Person person = this.service.register(NAME, LOGIN, PASSWORD);

        Assertions.assertAll(
            () -> Assertions.assertEquals(NAME, person.getName(), "Nome deve ser preservado"),
            () -> Assertions.assertNotNull(person.getCode(), "Código deve ser gerado"),
            () -> Mockito.verify(this.credentialRepository).save(Mockito.any(CredentialEntity.class))
        );
    }

    @Test
    @DisplayName("Deve rejeitar login duplicado")
    void shouldRejectDuplicatedLogin() {
        Mockito.when(this.credentialRepository.existsByLogin(LOGIN)).thenReturn(true);

        Assertions.assertAll(
            () -> Assertions.assertThrows(
                LoginAlreadyExistsException.class,
                () -> this.service.register(NAME, LOGIN, PASSWORD)
            ),
            () -> Mockito.verify(this.personRepository, Mockito.never()).save(Mockito.any(PersonEntity.class))
        );
    }

    @Test
    @DisplayName("Deve autenticar com credencial ativa")
    void shouldLogin() {
        final CredentialEntity credential = Fixtures.credential(1L);
        Mockito.when(this.credentialRepository.findByLogin(LOGIN)).thenReturn(Optional.of(credential));
        Mockito.when(this.personRepository.findById(1L)).thenReturn(Optional.of(Fixtures.person()));
        Mockito.when(this.refreshTokenManager.issue(Mockito.eq(1L), Mockito.anyString()))
            .thenReturn("issued-refresh-token");

        final AuthSession session = this.service.login(LOGIN, PASSWORD);

        Assertions.assertAll(
            () -> Assertions.assertEquals("issued-refresh-token", session.refreshToken(), "Refresh deve ser emitido"),
            () -> Assertions.assertNotNull(session.personCode(), "Código da pessoa deve existir"),
            () -> Mockito.verify(this.refreshTokenManager).issue(Mockito.eq(1L), Mockito.anyString())
        );
    }

    @Test
    @DisplayName("Deve rejeitar senha inválida")
    void shouldRejectInvalidPassword() {
        final CredentialEntity credential = Fixtures.credential(1L);
        Mockito.when(this.credentialRepository.findByLogin(LOGIN)).thenReturn(Optional.of(credential));

        Assertions.assertThrows(InvalidCredentialsException.class, () -> this.service.login(LOGIN, "wrong-password-123"));
    }

    @Test
    @DisplayName("Deve rotacionar refresh token")
    void shouldRotateRefreshToken() {
        final String rawToken = "raw-refresh-token";
        final RefreshTokenEntity current = Fixtures.refreshToken(rawToken, null);
        Mockito.when(this.refreshTokenManager.findForUpdate(rawToken)).thenReturn(Optional.of(current));
        Mockito.when(this.credentialRepository.findById(1L)).thenReturn(Optional.of(Fixtures.credential(1L)));
        Mockito.when(this.personRepository.findById(1L)).thenReturn(Optional.of(Fixtures.person()));
        Mockito.when(this.refreshTokenManager.issue(Mockito.eq(1L), Mockito.anyString()))
            .thenReturn("rotated-refresh-token");

        final Optional<AuthSession> session = this.service.refresh(rawToken);

        Assertions.assertAll(
            () -> Assertions.assertTrue(session.isPresent(), "Sessão deve ser renovada"),
            () -> Assertions.assertEquals("rotated-refresh-token", session.get().refreshToken(), "Novo refresh deve ser emitido"),
            () -> Mockito.verify(this.refreshTokenManager).revoke(current)
        );
    }

    @Test
    @DisplayName("Deve revogar família ao detectar reuso")
    void shouldRevokeFamilyOnReuse() {
        final String rawToken = "raw-refresh-token";
        final RefreshTokenEntity current = Fixtures.refreshToken(rawToken, LocalDateTime.now());
        Mockito.when(this.refreshTokenManager.findForUpdate(rawToken)).thenReturn(Optional.of(current));

        final Optional<AuthSession> session = this.service.refresh(rawToken);

        Assertions.assertAll(
            () -> Assertions.assertFalse(session.isPresent(), "Sessão não deve ser renovada"),
            () -> Mockito.verify(this.refreshTokenManager).revokeFamily(current.getFamily())
        );
    }

    @Test
    @DisplayName("Deve revogar refresh token no logout")
    void shouldLogout() {
        final String rawToken = "raw-refresh-token";
        final RefreshTokenEntity current = Fixtures.refreshToken(rawToken, null);
        Mockito.when(this.refreshTokenManager.findForUpdate(rawToken)).thenReturn(Optional.of(current));

        this.service.logout(rawToken);

        Mockito.verify(this.refreshTokenManager).revoke(current);
    }

    private static final class Fixtures {

        static PersonEntity person() {
            final PersonEntity person = new PersonEntity();
            person.setId(1L);
            person.setCode(UUID.randomUUID());
            person.setName(NAME);
            person.setCreationDate(LocalDateTime.now());
            return person;
        }

        static CredentialEntity credential(final Long personId) {
            final CredentialEntity credential = new CredentialEntity();
            credential.setId(1L);
            credential.setPersonId(personId);
            credential.setLogin(LOGIN);
            credential.setPasswordHash(HASH_PREFIX + PASSWORD);
            credential.setActive("Y");
            return credential;
        }

        static RefreshTokenEntity refreshToken(final String rawToken, final LocalDateTime revocationDate) {
            final RefreshTokenEntity token = new RefreshTokenEntity();
            token.setTokenHash(HASH_PREFIX + rawToken);
            token.setFamily("family");
            token.setCredentialId(1L);
            token.setExpiration(LocalDateTime.now().plusDays(7));
            token.setRevocationDate(revocationDate);
            return token;
        }
    }

    private static final class FakePasswordHasher implements PasswordHasher {

        @Override
        public String hash(final String rawPassword) {
            return HASH_PREFIX + rawPassword;
        }

        @Override
        public boolean matches(final String rawPassword, final String passwordHash) {
            return this.hash(rawPassword).equals(passwordHash);
        }
    }
}
