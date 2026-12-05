package br.com.doliver.service.password;

/**
 * Porta de hash de senha usada pelo domínio.
 */
public interface PasswordHasher {

    /**
     * Gera o hash de uma senha.
     */
    String hash(String rawPassword);

    /**
     * Compara uma senha com um hash.
     */
    boolean matches(String rawPassword, String passwordHash);

}
