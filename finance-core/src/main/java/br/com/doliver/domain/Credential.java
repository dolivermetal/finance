package br.com.doliver.domain;

import java.time.LocalDateTime;

/**
 * Credencial de acesso vinculada a uma pessoa.
 */
public interface Credential {

    /**
     * ID único de identificação.
     */
    Long getId();

    /**
     * ID da pessoa dona da credencial.
     */
    Long getPersonId();

    /**
     * Login normalizado.
     */
    String getLogin();

    /**
     * Hash da senha.
     */
    String getPasswordHash();

    /**
     * Indica se a credencial está ativa.
     */
    boolean isActive();

    /**
     * Data de cadastro.
     */
    LocalDateTime getCreationDate();

    /**
     * Data da última atualização.
     */
    LocalDateTime getUpdateDate();

}
