package com.homerepair.security.filter;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.security.jwt.JwtService;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates requests carrying {@code Authorization: Bearer <access token>}. Stateless: the
 * customer and worker access tokens are checked against the account session version.
 *
 * <p>An invalid token does not abort the request; it is left unauthenticated so that public
 * endpoints keep working, and the reason is recorded for the entry point if the endpoint requires
 * authentication.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  public static final String TOKEN_ERROR_ATTRIBUTE =
      JwtAuthenticationFilter.class.getName() + ".TOKEN_ERROR";
  private static final String BEARER_PREFIX = "Bearer ";

  private final JwtService jwtService;

  private final UserRepository users;

  public JwtAuthenticationFilter(JwtService jwtService, UserRepository users) {
    this.jwtService = jwtService;
    this.users = users;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
      String token = header.substring(BEARER_PREFIX.length()).trim();
      try {
        AuthenticatedUser principal = jwtService.parseAccessToken(token);
        if ((principal.role() == Role.CUSTOMER || principal.role() == Role.WORKER)
            && users.findSessionVersion(principal.id()).orElse(-1L) != principal.sessionVersion()) {
          throw new ApiException(ErrorCode.INVALID_TOKEN);
        }
        var authentication =
            UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(principal.role().authority())));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
      } catch (ApiException ex) {
        SecurityContextHolder.clearContext();
        request.setAttribute(TOKEN_ERROR_ATTRIBUTE, ex.getErrorCode());
      }
    }
    chain.doFilter(request, response);
  }
}
