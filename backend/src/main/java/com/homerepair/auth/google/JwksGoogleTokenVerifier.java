package com.homerepair.auth.google;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Verifies Google ID tokens locally: RS256 signature against Google's published keys (cached by
 * Nimbus), issuer, audience (our client ID) and expiry. No Google API call per login beyond the
 * occasional key refresh.
 */
@Component
public class JwksGoogleTokenVerifier implements GoogleTokenVerifier {

  private static final Logger log = LoggerFactory.getLogger(JwksGoogleTokenVerifier.class);
  static final String JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
  private static final Set<String> ISSUERS =
      Set.of("accounts.google.com", "https://accounts.google.com");

  private final GoogleProperties properties;
  private final NimbusJwtDecoder decoder;

  public JwksGoogleTokenVerifier(GoogleProperties properties) {
    this.properties = properties;
    this.decoder = NimbusJwtDecoder.withJwkSetUri(JWKS_URI).build();
    OAuth2TokenValidator<Jwt> issuerAndAudience =
        jwt -> {
          boolean issuerOk =
              jwt.getIssuer() != null && ISSUERS.contains(jwt.getIssuer().toString());
          List<String> audience = jwt.getAudience();
          boolean audienceOk = audience != null && audience.contains(properties.clientId());
          return issuerOk && audienceOk
              ? OAuth2TokenValidatorResult.success()
              : OAuth2TokenValidatorResult.failure(
                  new OAuth2Error("invalid_token", "Wrong issuer or audience", null));
        };
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuerAndAudience));
  }

  @Override
  public GoogleIdentity verify(String idToken) {
    if (!properties.enabled()) {
      throw new ApiException(ErrorCode.GOOGLE_LOGIN_UNAVAILABLE);
    }
    try {
      Jwt jwt = decoder.decode(idToken);
      String email = jwt.getClaimAsString("email");
      if (jwt.getSubject() == null || email == null) {
        throw new ApiException(ErrorCode.GOOGLE_TOKEN_INVALID);
      }
      return new GoogleIdentity(
          jwt.getSubject(),
          email,
          Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
          jwt.getClaimAsString("name"));
    } catch (BadJwtException | IllegalArgumentException ex) {
      throw new ApiException(ErrorCode.GOOGLE_TOKEN_INVALID);
    } catch (JwtException ex) {
      // E.g. Google's key endpoint could not be reached.
      log.warn("Google ID token could not be verified", ex);
      throw new ApiException(ErrorCode.GOOGLE_LOGIN_UNAVAILABLE);
    }
  }
}
