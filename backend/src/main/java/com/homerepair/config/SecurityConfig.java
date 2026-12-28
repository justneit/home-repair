package com.homerepair.config;

import com.homerepair.auth.config.AuthProperties;
import com.homerepair.security.filter.JwtAuthenticationFilter;
import com.homerepair.security.filter.TrustedOriginFilter;
import com.homerepair.security.handler.RestAccessDeniedHandler;
import com.homerepair.security.handler.RestAuthenticationEntryPoint;
import com.homerepair.security.handler.SecurityErrorWriter;
import com.homerepair.security.jwt.JwtService;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.worker.security.ApprovedWorkerAuthorizationManager;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless JWT security.
 *
 * <ul>
 *   <li>API requests authenticate with {@code Authorization: Bearer <access token>}.
 *   <li>Role rules are explicit; ADMIN does not inherit CUSTOMER or WORKER access.
 *   <li>Worker service-provider endpoints additionally require an APPROVED verification ({@link
 *       ApprovedWorkerAuthorizationManager}).
 *   <li>Anything not listed is denied.
 * </ul>
 *
 * <p>CSRF: Spring's CSRF token mechanism is not used. Bearer tokens are never attached by the
 * browser automatically, so bearer-authenticated endpoints are not CSRF-prone. The only
 * cookie-authenticated endpoints are {@code POST /api/v1/auth/**}; they are protected by {@link
 * TrustedOriginFilter} (strict Origin validation) together with the SameSite refresh cookie, which
 * is scoped to {@code Path=/api/v1/auth}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  private static final String[] API_DOCS = {
    "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
  };

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtService jwtService,
      UserRepository users,
      SecurityErrorWriter errorWriter,
      RestAuthenticationEntryPoint authenticationEntryPoint,
      RestAccessDeniedHandler accessDeniedHandler,
      ApprovedWorkerAuthorizationManager approvedWorker,
      @Value("${app.cors.allowed-origins}") List<String> allowedOrigins)
      throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(exceptions ->
            exceptions
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler))
        .addFilterBefore(
            new TrustedOriginFilter(allowedOrigins, errorWriter),
            UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(
            new JwtAuthenticationFilter(jwtService, users),
            UsernamePasswordAuthenticationFilter.class)
        .authorizeHttpRequests(auth ->
            auth.dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                .permitAll()
                // Only served when springdoc is enabled (dev profile).
                .requestMatchers(API_DOCS)
                .permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/register",
                    "/api/v1/auth/register/worker",
                    "/api/v1/auth/email-verification/send",
                    "/api/v1/auth/email-verification/verify",
                    "/api/v1/auth/google",
                    "/api/v1/auth/google/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/logout")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/register/worker/requirements")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me")
                .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/realtime")
                .permitAll()
                // VNPay calls the IPN server-to-server; it is authenticated by its HMAC signature.
                .requestMatchers(HttpMethod.GET, "/api/v1/payments/vnpay/ipn")
                .permitAll()
                .requestMatchers("/api/v1/payments/**")
                .authenticated()
                .requestMatchers("/api/v1/chat/**", "/api/v1/notifications/**")
                .authenticated()
                .requestMatchers("/api/v1/customer/**")
                .hasRole("CUSTOMER")
                .requestMatchers(
                    HttpMethod.GET, "/api/v1/service-categories", "/api/v1/service-areas")
                .permitAll()
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/workers",
                    "/api/v1/workers/{id}/reviews",
                    "/api/v1/workers/{id}/reputation",
                    "/api/v1/workers/{id}/reviews/photos/{photo}",
                    "/api/v1/workers/{id}",
                    "/api/v1/workers/{id}/photo",
                    "/api/v1/workers/{id}/portfolio/{itemId}/photo")
                .permitAll()
                .requestMatchers(
                    "/api/v1/worker/profile/manage", "/api/v1/worker/profile/manage/**")
                .hasRole("WORKER")
                // Other service-provider functions require effective approval.
                .requestMatchers("/api/v1/worker/verification", "/api/v1/worker/verification/**")
                .hasRole("WORKER")
                // The wallet stays reachable after a suspension so debts can be repaid and
                // balances withdrawn.
                .requestMatchers(
                    "/api/v1/worker/wallet", "/api/v1/worker/wallet/**", "/api/v1/worker/earnings")
                .hasRole("WORKER")
                .requestMatchers("/api/v1/worker/**")
                .access(approvedWorker)
                .requestMatchers("/api/v1/admin/**")
                .hasRole("ADMIN")
                .anyRequest()
                .denyAll())
        .build();
  }

  @Bean
  PasswordEncoder passwordEncoder(AuthProperties properties) {
    return new BCryptPasswordEncoder(properties.bcryptStrength());
  }

  /**
   * Email/password authentication. Account status is checked only after the password matched, so a
   * wrong password never reveals that an account is inactive or suspended.
   */
  @Bean
  AuthenticationManager authenticationManager(
      UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder);
    provider.setPreAuthenticationChecks(user -> {});
    provider.setPostAuthenticationChecks(user -> {
      if (!user.isAccountNonLocked()) {
        throw new LockedException("Account is suspended");
      }
      if (!user.isEnabled()) {
        throw new DisabledException("Account is inactive");
      }
    });
    return new ProviderManager(provider);
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(
      @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
    if (allowedOrigins.stream().anyMatch(origin -> origin.contains("*"))) {
      throw new IllegalStateException(
          "APP_CORS_ALLOWED_ORIGINS must list explicit origins; wildcards are not allowed with"
              + " credentials");
    }
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(allowedOrigins);
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
