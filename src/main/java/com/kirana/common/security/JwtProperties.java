package com.kirana.common.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.security.jwt")
@Validated
public record JwtProperties(
        @NotBlank @Size(min = 32) String secret,
        @NotBlank String issuer,
        @Positive long accessTokenTtlSeconds,
        @Positive long refreshTokenTtlSeconds
) {
    @ConstructorBinding
    public JwtProperties {
    }

    public JwtProperties(String secret, String issuer, long accessTokenTtlSeconds) {
        this(secret, issuer, accessTokenTtlSeconds, 604800L);
    }
}
