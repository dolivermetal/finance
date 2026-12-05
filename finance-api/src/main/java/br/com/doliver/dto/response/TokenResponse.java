package br.com.doliver.dto.response;

import lombok.Getter;
import lombok.ToString;

@Getter
@ToString
public class TokenResponse {

    private final String accessToken;

    private final String tokenType;

    private final long expiresIn;

    public TokenResponse(final String accessToken, final long expiresIn) {
        this.accessToken = accessToken;
        this.tokenType = "Bearer";
        this.expiresIn = expiresIn;
    }
}
