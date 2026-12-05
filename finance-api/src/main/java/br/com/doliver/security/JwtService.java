package br.com.doliver.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final JwtEncoder encoder;

    private final String issuer;

    private final Duration accessTtl;

    public JwtService(
        final JwtEncoder encoder,
        @Value("${security.jwt.issuer:finance-api}") final String issuer,
        @Value("${security.jwt.access-ttl:PT15M}") final Duration accessTtl) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.accessTtl = accessTtl;
    }

    public String createAccessToken(final String personCode) {
        final Instant now = Instant.now();
        final JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(this.issuer)
            .audience(List.of(this.issuer))
            .subject(personCode)
            .issuedAt(now)
            .expiresAt(now.plus(this.accessTtl))
            .id(UUID.randomUUID().toString())
            .claim("typ", "access")
            .build();

        final JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return this.encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenTtlSeconds() {
        return this.accessTtl.toSeconds();
    }
}
