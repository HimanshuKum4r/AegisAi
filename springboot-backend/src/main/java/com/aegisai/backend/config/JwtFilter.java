package com.aegisai.backend.config;

/**
 * DEPRECATED: This class is replaced by com.aegisai.backend.security.JwtAuthFilter
 * which properly validates JWT signatures, checks token blacklists, and loads
 * user details from the database. This class is retained only for reference.
 *
 * Do NOT annotate with @Component — the authoritative filter is JwtAuthFilter.
 */
public class JwtFilter {
    // Intentionally empty — superseded by JwtAuthFilter
}
