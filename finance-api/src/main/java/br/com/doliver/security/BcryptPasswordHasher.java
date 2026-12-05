package br.com.doliver.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import br.com.doliver.service.password.PasswordHasher;

@Component
public class BcryptPasswordHasher implements PasswordHasher {

    private static final int BCRYPT_STRENGTH = 12;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(BCRYPT_STRENGTH);

    @Override
    public String hash(final String rawPassword) {
        return this.encoder.encode(rawPassword);
    }

    @Override
    public boolean matches(final String rawPassword, final String passwordHash) {
        return this.encoder.matches(rawPassword, passwordHash);
    }

}
