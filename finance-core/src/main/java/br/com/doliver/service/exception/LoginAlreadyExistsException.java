package br.com.doliver.service.exception;

public class LoginAlreadyExistsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LoginAlreadyExistsException() {
        super("login already exists");
    }

    public LoginAlreadyExistsException(final Throwable cause) {
        super("login already exists", cause);
    }

}
