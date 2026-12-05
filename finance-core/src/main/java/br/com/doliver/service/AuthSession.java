package br.com.doliver.service;

/**
 * Resultado de uma autenticação ou rotação de refresh token.
 */
public record AuthSession(String personCode, String refreshToken) {

}
