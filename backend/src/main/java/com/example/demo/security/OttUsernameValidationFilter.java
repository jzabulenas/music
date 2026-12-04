package com.example.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects malformed or oversized emails on `/ott/generate` before Spring Security
 * creates a database row or the success handler sends mail.
 *
 * The endpoint is public, so anyone can POST any `username` value. Without this
 * filter a too-long value fails at token persistence (the `one_time_tokens.username`
 * column caps at 255 characters) and surfaces as a 500, and a syntactically invalid
 * address either 500s inside `JavaMail` or gets mailed as guaranteed-dead weight.
 * A cheap 400 here is also one more layer behind whatever rate limiting the reverse
 * proxy enforces.
 */
@Component
class OttUsernameValidationFilter extends OncePerRequestFilter {

  // Matches `users.email VARCHAR(255)`, the widest storage the value reaches.
  private static final int MAX_EMAIL_LENGTH = 255;

  // Deliberately loose: the goal is rejecting obvious garbage (whitespace, control
  // characters, missing separators) rather than full RFC 5322 conformance. Blocking
  // whitespace also blocks CRLF header-injection attempts.
  private static final Pattern EMAIL = Pattern.compile(
    "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"
  );

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    // Scoped exactly to the endpoint Spring Security's OTT support reads: anything
    // else, including other requests that merely carry a `username` parameter,
    // passes through untouched.
    boolean isOttGenerate =
      "POST".equals(request.getMethod()) &&
      "/ott/generate".equals(request.getRequestURI());

    if (!isOttGenerate) {
      chain.doFilter(request, response);

      return;
    }

    String username = request.getParameter("username");

    if (username == null || !isValid(username)) {
      response.sendError(HttpServletResponse.SC_BAD_REQUEST);

      return;
    }

    chain.doFilter(request, response);
  }

  private boolean isValid(String username) {
    return (
      !username.isBlank() &&
      username.length() <= MAX_EMAIL_LENGTH &&
      EMAIL.matcher(username).matches()
    );
  }
}
