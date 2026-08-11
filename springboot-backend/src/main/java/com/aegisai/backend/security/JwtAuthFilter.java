package com.aegisai.backend.security;

import com.aegisai.backend.domain.entity.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * JWT authentication filter — executed once per request.
 *
 * Flow:
 * 1. Extract Bearer token from Authorization header
 * 2. Check token is not blacklisted in Redis
 * 3. Validate JWT signature, expiry, and that it is an ACCESS token
 * 4. Load user from database and re-verify tenant binding
 * 5. Set authentication in SecurityContext
 * 6. Set tenantId and userId as request attributes (from the DB user, not untrusted claims)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final TokenBlacklistService tokenBlacklistService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        final String authHeader = request.getHeader("Authorization");

        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        final String jwt = authHeader.substring(7);

        try {
            // 1. Check blacklist (revoked tokens) — fail closed
            if (tokenBlacklistService.isBlacklisted(jwt)) {
                log.debug("Request rejected — token is blacklisted");
                filterChain.doFilter(request, response);
                return;
            }

            // 2. Validate JWT signature + expiry
            if (!jwtService.isTokenValid(jwt)) {
                log.debug("Request rejected — invalid JWT");
                filterChain.doFilter(request, response);
                return;
            }

            // 3. Enforce token kind: only ACCESS tokens authenticate API requests
            if (!JwtService.TOKEN_TYPE_ACCESS.equals(jwtService.extractTokenType(jwt))) {
                log.debug("Request rejected — token is not an access token");
                filterChain.doFilter(request, response);
                return;
            }

            // 4. Extract claims (used only for cross-checks; final context comes from DB)
            final String email = jwtService.extractEmail(jwt);
            final UUID tokenTenantId = jwtService.extractTenantId(jwt);
            final UUID tokenUserId = jwtService.extractUserId(jwt);

            // 5. Only authenticate if not already authenticated
            if (StringUtils.hasText(email) &&
                SecurityContextHolder.getContext().getAuthentication() == null) {

                UserDetails userDetails = userDetailsService.loadUserByUsername(email);

                if (userDetails.isEnabled() && userDetails.isAccountNonLocked()) {
                    User user = (User) userDetails;

                    // 6. Tenant binding: reject tokens whose tenant/user claims no longer
                    //    match the canonical DB state (e.g., after tenant migration).
                    boolean tenantBound = user.getTenant() != null
                            && tokenTenantId.equals(user.getTenant().getId())
                            && tokenUserId.equals(user.getId());

                    if (!tenantBound) {
                        log.warn("JWT tenant/user binding mismatch — rejecting request for '{}'", email);
                        filterChain.doFilter(request, response);
                        return;
                    }

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails,
                                    null,
                                    userDetails.getAuthorities()
                            );
                    authentication.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request)
                    );
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    // Use canonical DB identifiers (never raw claims) for downstream tenant scoping
                    request.setAttribute("tenantId", user.getTenant().getId());
                    request.setAttribute("userId", user.getId());
                    request.setAttribute("userEmail", user.getEmail());
                }
            }
        } catch (Exception e) {
            log.debug("JWT processing error: {}", e.getMessage());
            // Don't throw — let the request continue unauthenticated
        }

        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/api/v1/auth/login") ||
               path.startsWith("/api/v1/auth/register") ||
               path.startsWith("/api/v1/auth/refresh") ||
               path.startsWith("/api/v1/auth/forgot-password") ||
               path.startsWith("/api/v1/auth/reset-password") ||
               path.startsWith("/actuator/health") ||
               path.startsWith("/actuator/prometheus");
    }
}