package com.homerepair.auth.google;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

class JwksGoogleTokenVerifierTest {

  @Test
  void isUnavailableWithoutClientId() {
    JwksGoogleTokenVerifier verifier = new JwksGoogleTokenVerifier(new GoogleProperties(" "));

    assertThatThrownBy(() -> verifier.verify("anything"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.GOOGLE_LOGIN_UNAVAILABLE);
  }

  @Test
  void rejectsMalformedTokens() {
    JwksGoogleTokenVerifier verifier =
        new JwksGoogleTokenVerifier(new GoogleProperties("client.apps.googleusercontent.com"));

    for (String token : new String[] {"not-a-jwt", "a.b.c", "eyJhbGciOiJub25lIn0.e30."}) {
      assertThatThrownBy(() -> verifier.verify(token))
          .isInstanceOf(ApiException.class)
          .extracting(ex -> ((ApiException) ex).getErrorCode())
          .isEqualTo(ErrorCode.GOOGLE_TOKEN_INVALID);
    }
  }
}
