package com.homerepair.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access-token settings ({@code app.jwt.*}).
 *
 * @param secret Base64-encoded HMAC key of at least 256 bits; supplied via {@code JWT_SECRET}
 * @param issuer value of the {@code iss} claim
 * @param audience value of the {@code aud} claim
 * @param accessTokenExpirationSeconds access token lifetime
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(
    String secret, String issuer, String audience, long accessTokenExpirationSeconds) {}
