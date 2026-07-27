package com.cleveft.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Gateway-owned configuration.
 *
 * @param jwt       token verification settings; the secret must match the auth service
 * @param publicPaths ant-style paths that bypass authentication entirely
 * @param rateLimit per-client request throttling
 */
@ConfigurationProperties(prefix = "cleveft")
public record GatewayProperties(
        Jwt jwt,
        List<String> publicPaths,
        RateLimit rateLimit
) {

    public record Jwt(String secret, String issuer) {
        public Jwt {
            if (secret == null || secret.getBytes().length < 32) {
                throw new IllegalStateException(
                        "cleveft.jwt.secret must be set and at least 32 bytes long, and must match "
                                + "the value configured in Cleveft-auth-service.");
            }
            if (issuer == null || issuer.isBlank()) {
                issuer = "cleveft-auth-service";
            }
        }
    }

    /**
     * @param capacity     burst size — how many requests a client may fire at once
     * @param refillPerMinute tokens added back per minute, i.e. the sustained rate
     */
    public record RateLimit(boolean enabled, int capacity, int refillPerMinute) {
        public RateLimit {
            if (capacity <= 0) {
                capacity = 120;
            }
            if (refillPerMinute <= 0) {
                refillPerMinute = 120;
            }
        }
    }
}
