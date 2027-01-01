package com.supplytrace.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.supplytrace.modules.identity.infrastructure.SessionValidationFilter;
import com.supplytrace.shared.ratelimit.RateLimitFilter;
import com.supplytrace.shared.web.SecurityProblemWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({AuthProperties.class, RateLimitProperties.class})
public class SecurityConfiguration {
  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  JwtEncoder jwtEncoder(AuthProperties p) {
    return new NimbusJwtEncoder(
        new ImmutableSecret<>(
            new SecretKeySpec(p.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
  }

  @Bean
  JwtDecoder jwtDecoder(AuthProperties p) {
    var decoder =
        NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(p.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("supply-trace"));
    return decoder;
  }

  @Bean
  FilterRegistrationBean<SessionValidationFilter> disableServletSessionFilter(
      SessionValidationFilter filter) {
    var registration = new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  FilterRegistrationBean<RateLimitFilter> disableServletRateLimitFilter(RateLimitFilter filter) {
    var registration = new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      SessionValidationFilter sessionFilter,
      RateLimitFilter rateLimitFilter,
      SecurityProblemWriter errors)
      throws Exception {
    var unauthorized =
        (org.springframework.security.web.AuthenticationEntryPoint)
            (request, response, error) -> errors.write(response, HttpStatus.UNAUTHORIZED);
    var forbidden =
        (org.springframework.security.web.access.AccessDeniedHandler)
            (request, response, error) -> errors.write(response, HttpStatus.FORBIDDEN);
    return http.cors(org.springframework.security.config.Customizer.withDefaults())
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        HttpMethod.GET,
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/api/v1/public/trace/**")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/v1/auth/register",
                        "/api/v1/auth/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/verify-email/request",
                        "/api/v1/auth/verify-email/preview",
                        "/api/v1/auth/verify-email/confirm",
                        "/api/v1/auth/password-reset/request",
                        "/api/v1/auth/password-reset/preview",
                        "/api/v1/auth/password-reset/confirm")
                    .permitAll()
                    .requestMatchers("/ws", "/ws/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .oauth2ResourceServer(
            o ->
                o.jwt(
                        j ->
                            j.jwtAuthenticationConverter(
                                jwt -> new JwtAuthenticationToken(jwt, List.of())))
                    .authenticationEntryPoint(unauthorized)
                    .accessDeniedHandler(forbidden))
        .addFilterAfter(sessionFilter, BearerTokenAuthenticationFilter.class)
        .addFilterAfter(rateLimitFilter, SessionValidationFilter.class)
        .exceptionHandling(
            e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
        .build();
  }
}
