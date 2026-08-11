package com.aegisai.backend.security;

import com.aegisai.backend.domain.entity.ApiKey;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.repository.ApiKeyRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * API Key authentication filter — enables programmatic access via X-API-Key header.
 *
 * Flow:
 * 1. Extract key from X-API-Key header
 * 2. Hash the key and look up in database
 * 3. Verify key is active and not expired
 * 4. Set authentication context with key owner's authorities
 * 5. Set tenantId, apiKeyId on request attributes
 *
 * This filter runs AFTER the JwtAuthFilter. If JWT already authenticated
 * the request, this filter is a no-op.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private static final String API_KEY_HEADER = "X-API-Key";

    private final ApiKeyRepository apiKeyRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // Skip if already authenticated via JWT
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String apiKeyValue = request.getHeader(API_KEY_HEADER);
        if (!StringUtils.hasText(apiKeyValue)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            String keyHash = RefreshTokenService.sha256(apiKeyValue);
            apiKeyRepository.findByKeyHash(keyHash).ifPresent(apiKey -> {
                if (apiKey.isActive()) {
                    User owner = apiKey.getUser();

                    // Defense-in-depth: the key must be bound to the same tenant as its
                    // owner. If the data is inconsistent, do not authenticate.
                    if (apiKey.getTenant() == null || owner.getTenant() == null
                            || !apiKey.getTenant().getId().equals(owner.getTenant().getId())) {
                        log.warn("API key {} tenant binding mismatch — rejecting", apiKey.getKeyPrefix());
                        return;
                    }

                    // Canonical identifiers always come from the DB user record.
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    owner,
                                    null,
                                    owner.getAuthorities()
                            );
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    request.setAttribute("tenantId", owner.getTenant().getId());
                    request.setAttribute("userId", owner.getId());
                    request.setAttribute("userEmail", owner.getEmail());
                    request.setAttribute("apiKeyId", apiKey.getId());

                    // Update last used timestamp asynchronously
                    apiKey.setLastUsedAt(java.time.Instant.now());
                    apiKeyRepository.save(apiKey);

                    log.debug("Authenticated via API key: {}", apiKey.getKeyPrefix() + "...");
                } else {
                    log.debug("API key present but not active/expired: {}", apiKey.getKeyPrefix() + "...");
                }
            });
        } catch (Exception e) {
            log.debug("API key authentication error: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }
}
