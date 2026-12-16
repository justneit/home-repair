package com.homerepair.auth.google;

/** Verifies Google ID tokens obtained by the frontend through Google Identity Services. */
public interface GoogleTokenVerifier {

  /**
   * @throws com.homerepair.common.exception.ApiException GOOGLE_LOGIN_UNAVAILABLE when not
   *     configured, GOOGLE_TOKEN_INVALID when the token is not a valid Google ID token for this
   *     application
   */
  GoogleIdentity verify(String idToken);
}
