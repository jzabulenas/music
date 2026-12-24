package com.example.demo.security;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.ott.JdbcOneTimeTokenService;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.ott.GenerateOneTimeTokenFilter;
import org.springframework.security.web.session.DisableEncodeUrlFilter;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
class SecurityConfig {

  @Value("${app.base-url}")
  private String baseUrl;

  @Value("${app.cors.allowed-origins}")
  private String allowedOrigins;

  @Bean
  SecurityFilterChain securityFilterChain(
    HttpSecurity http,
    MagicLinkSuccessHandler magicLinkSuccessHandler,
    SlidingSessionCookieFilter slidingSessionCookieFilter,
    OttUsernameValidationFilter ottUsernameValidationFilter,
    OttGenerationCooldownFilter ottGenerationCooldownFilter
  ) throws Exception {
    http
      .addFilterBefore(slidingSessionCookieFilter, DisableEncodeUrlFilter.class)
      // Order on `/ott/generate` matters: validation rejects malformed addresses
      // before the cooldown filter claims a slot for them, and both run before
      // Spring Security generates the token. Anchoring each filter to the next one
      // keeps the order explicit.
      .addFilterBefore(
        ottGenerationCooldownFilter,
        GenerateOneTimeTokenFilter.class
      )
      .addFilterBefore(
        ottUsernameValidationFilter,
        OttGenerationCooldownFilter.class
      )
      .authorizeHttpRequests(auth ->
        auth
          .requestMatchers("/ott/generate", "/login/ott", "/error")
          .permitAll()
          .anyRequest()
          .authenticated()
      )
      .oneTimeTokenLogin(ott ->
        ott
          .tokenGenerationSuccessHandler(magicLinkSuccessHandler)
          .successHandler(
            new SimpleUrlAuthenticationSuccessHandler(
              this.baseUrl + "/app/artists"
            )
          )
      )
      .logout(logout ->
        logout
          .logoutUrl("/logout")
          .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler())
          .invalidateHttpSession(true)
          .deleteCookies("SESSION")
      )
      .csrf(csrf ->
        csrf
          .spa()
          // `/ott/generate` and `/login/ott` carry their own proof: the single-use
          // token itself. `/logout` needs no exemption - the SPA sends the
          // `X-XSRF-TOKEN` header via Angular's built-in CSRF support, and keeping
          // logout CSRF-protected prevents a hostile page from logging a user out.
          .ignoringRequestMatchers("/ott/generate", "/login/ott")
      )
      .cors(cors -> cors.configurationSource(corsConfigurationSource()));

    return http.build();
  }

  @Bean
  JdbcOneTimeTokenService oneTimeTokenService(JdbcTemplate jdbcTemplate) {
    return new JdbcOneTimeTokenService(jdbcTemplate);
  }

  @Bean
  CookieSerializer cookieSerializer(
    @Value("${spring.session.timeout}") Duration sessionTimeout
  ) {
    DefaultCookieSerializer serializer = new DefaultCookieSerializer();
    serializer.setCookieMaxAge((int) sessionTimeout.toSeconds());

    // Without an explicit value no `SameSite` attribute is sent at all, so browsers
    // pick their own default. `Lax` also matches the magic-link flow: the form POST
    // to `/login/ott` originates from the app's own page, so the cookie is sent.
    // The `Secure` attribute is deliberately not forced here: when unset, the
    // serializer derives it from `request.isSecure()`, which becomes true behind
    // Nginx once `X-Forwarded-Proto` is forwarded and
    // `server.forward-headers-strategy` is set - while local HTTP runs stay unaffected.
    serializer.setSameSite("Lax");

    return serializer;
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(List.of(this.allowedOrigins.split(",")));
    config.setAllowedMethods(List.of("GET", "POST", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("*"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source =
      new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);

    return source;
  }
}
