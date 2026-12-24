package com.example.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces a per-email cooldown on `POST /ott/generate`: at most one magic link per
 * address per `app.ott.cooldown` window.
 *
 * The endpoint is public and CSRF-exempt, so without a cooldown anyone could turn the
 * app into an email-bombing relay through the configured SMTP account. The reverse
 * proxy rate-limits per client IP; this filter rate-limits per recipient, so rotating
 * IPs does not bypass it.
 *
 * The slot is claimed atomically before the token is generated: a conditional `UPDATE`
 * for known addresses, `INSERT IGNORE` for first-time ones. Concurrent requests for
 * the same address therefore cannot both pass. The claim is recorded even when sending
 * the email later fails - a user retrying inside the window gets a 429 instead of a
 * second attempt, which is the defensive trade-off.
 *
 * Runs after `OttUsernameValidationFilter`, so malformed addresses never reach the
 * cooldown table.
 */
@Component
class OttGenerationCooldownFilter extends OncePerRequestFilter {

  private final JdbcTemplate jdbcTemplate;
  private final Duration cooldown;

  OttGenerationCooldownFilter(
    JdbcTemplate jdbcTemplate,
    @Value("${app.ott.cooldown:60s}") Duration cooldown
  ) {
    this.jdbcTemplate = jdbcTemplate;
    this.cooldown = cooldown;
  }

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    boolean isOttGenerate =
      "POST".equals(request.getMethod()) &&
      "/ott/generate".equals(request.getRequestURI());

    // A zero or negative cooldown disables the check (used by tests that need rapid
    // repeated requests for one address).
    if (
      !isOttGenerate || this.cooldown.isNegative() || this.cooldown.isZero()
    ) {
      chain.doFilter(request, response);

      return;
    }

    String username = request.getParameter("username");

    // `OttUsernameValidationFilter` runs first and rejects missing or malformed
    // values, so null here means that filter is not in the chain: fail open and let
    // the generation filter produce its own error rather than blocking sign-in.
    if (username == null) {
      chain.doFilter(request, response);

      return;
    }

    if (!this.tryClaim(username)) {
      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      // Conservative: the full window rather than the exact remainder. Computing the
      // remainder would need a follow-up SELECT on the rejection path, and the header
      // is advisory only.
      response.setHeader(
        "Retry-After",
        String.valueOf(this.cooldown.toSeconds())
      );

      return;
    }

    chain.doFilter(request, response);
  }

  // Atomically records a generation attempt for `username`, returning true when the
  // cooldown window had already elapsed or the address was seen for the first time.
  private boolean tryClaim(String username) {
    Instant now = Instant.now();

    int updated = this.jdbcTemplate.update(
      """
      UPDATE ott_generation_cooldown
      SET last_generated_at = ?
      WHERE username = ? AND last_generated_at <= ?
      """,
      Timestamp.from(now),
      username,
      Timestamp.from(now.minus(this.cooldown))
    );

    if (updated == 1) {
      return true;
    }

    // No row was updated: this is a first request, an address still inside its
    // cooldown, or a lost race against a concurrent claim. `INSERT IGNORE` avoids
    // a duplicate-key error for an existing row, so `inserted` is 1 only when this
    // request creates the row.
    int inserted = this.jdbcTemplate.update(
      "INSERT IGNORE INTO ott_generation_cooldown (username, last_generated_at) VALUES (?, ?)",
      username,
      Timestamp.from(now)
    );

    return inserted == 1;
  }
}
