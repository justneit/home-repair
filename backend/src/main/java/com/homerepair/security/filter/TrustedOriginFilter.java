package com.homerepair.security.filter;

import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.handler.SecurityErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * CSRF protection for the cookie-authenticated auth endpoints (register, login, refresh, logout).
 *
 * <p>State-changing requests to {@code /api/v1/auth/**} must carry an {@code Origin} (or, as a
 * fallback, {@code Referer}) header naming a trusted frontend origin or the API's own origin
 * (Swagger UI). Browsers always send {@code Origin} on cross-origin and same-origin POST requests
 * and scripts cannot forge it, so a page on another origin cannot make the browser use the refresh
 * cookie. This complements the {@code SameSite} attribute of the refresh cookie.
 */
public class TrustedOriginFilter extends OncePerRequestFilter {

  private static final String PROTECTED_PREFIX = "/api/v1/auth/";
  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

  private final Set<String> trustedOrigins;
  private final SecurityErrorWriter errorWriter;
  private final UrlPathHelper urlPathHelper = new UrlPathHelper();

  public TrustedOriginFilter(List<String> trustedOrigins, SecurityErrorWriter errorWriter) {
    this.trustedOrigins = Set.copyOf(trustedOrigins);
    this.errorWriter = errorWriter;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return SAFE_METHODS.contains(request.getMethod())
        || !urlPathHelper.getPathWithinApplication(request).startsWith(PROTECTED_PREFIX);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String origin = requestOrigin(request);
    if (origin == null || !(trustedOrigins.contains(origin) || origin.equals(ownOrigin(request)))) {
      errorWriter.write(response, ErrorCode.INVALID_ORIGIN);
      return;
    }
    chain.doFilter(request, response);
  }

  private static String requestOrigin(HttpServletRequest request) {
    String origin = request.getHeader(HttpHeaders.ORIGIN);
    if (origin != null) {
      return "null".equals(origin) ? null : origin;
    }
    String referer = request.getHeader(HttpHeaders.REFERER);
    if (referer == null) {
      return null;
    }
    try {
      URI uri = URI.create(referer);
      if (uri.getScheme() == null || uri.getHost() == null) {
        return null;
      }
      return format(uri.getScheme(), uri.getHost(), uri.getPort());
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static String ownOrigin(HttpServletRequest request) {
    return format(request.getScheme(), request.getServerName(), request.getServerPort());
  }

  private static String format(String scheme, String host, int port) {
    boolean defaultPort =
        port == -1
            || ("http".equalsIgnoreCase(scheme) && port == 80)
            || ("https".equalsIgnoreCase(scheme) && port == 443);
    return scheme.toLowerCase() + "://" + host.toLowerCase() + (defaultPort ? "" : ":" + port);
  }
}
