package com.cleveft.gateway.filters;

import com.cleveft.gateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Per-client token-bucket throttle.
 *
 * <p>Deliberately in-memory: Spring Cloud Gateway's built-in
 * {@code RequestRateLimiter} needs Redis, and standing up Redis purely to rate
 * limit a single-instance gateway is not a trade worth making here. If the
 * gateway is ever scaled horizontally this must move to a shared store, since
 * each instance currently keeps its own counters.
 *
 * <p>Clients are keyed by authenticated user where possible and by remote
 * address otherwise, so one student on a shared campus NAT cannot exhaust the
 * quota for everyone behind it once signed in.
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final long NANOS_PER_MINUTE = 60_000_000_000L;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final boolean enabled;
    private final int capacity;
    private final int refillPerMinute;

    public RateLimitFilter(GatewayProperties properties) {
        GatewayProperties.RateLimit config = properties.rateLimit();
        this.enabled = config != null && config.enabled();
        this.capacity = config == null ? 120 : config.capacity();
        this.refillPerMinute = config == null ? 120 : config.refillPerMinute();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled || HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }

        String clientKey = resolveClientKey(exchange);
        Bucket bucket = buckets.computeIfAbsent(clientKey, key -> new Bucket(capacity));

        if (!bucket.tryConsume(capacity, refillPerMinute)) {
            log.warn("Rate limit exceeded for {} on {}", clientKey, exchange.getRequest().getURI().getPath());
            exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            exchange.getResponse().getHeaders().add(HttpHeaders.RETRY_AFTER, "60");
            return exchange.getResponse().setComplete();
        }

        return chain.filter(exchange);
    }

    /**
     * Prefers the bearer token over the socket address. The token has not been
     * verified at this point — that happens in {@link JwtAuthenticationFilter} —
     * so this value is only ever used as a bucket key, never as an identity.
     */
    private String resolveClientKey(ServerWebExchange exchange) {
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return "token:" + Integer.toHexString(authHeader.hashCode());
        }

        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        return "ip:" + (remote == null ? "unknown" : remote.getAddress().getHostAddress());
    }

    @Override
    public int getOrder() {
        return -200;
    }

    /**
     * Without this the bucket map is an unbounded leak: every distinct IP that
     * ever hits the gateway would keep an entry forever. A bucket that has sat
     * idle long enough to be back at full capacity carries no information.
     */
    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    void evictIdleBuckets() {
        long cutoff = System.nanoTime() - TimeUnit.MINUTES.toNanos(15);
        int before = buckets.size();
        buckets.entrySet().removeIf(entry -> entry.getValue().isIdleSince(cutoff));

        int evicted = before - buckets.size();
        if (evicted > 0) {
            log.debug("Evicted {} idle rate-limit buckets ({} remaining)", evicted, buckets.size());
        }
    }

    /**
     * Lazily-refilled token bucket. Tokens are computed from elapsed time on
     * access rather than by a background scheduler, so idle buckets cost nothing.
     */
    private static final class Bucket {

        private final AtomicLong tokens;
        private final AtomicLong lastRefillNanos;

        Bucket(int initialTokens) {
            this.tokens = new AtomicLong(initialTokens);
            this.lastRefillNanos = new AtomicLong(System.nanoTime());
        }

        synchronized boolean tryConsume(int capacity, int refillPerMinute) {
            long now = System.nanoTime();
            long elapsed = now - lastRefillNanos.get();

            if (elapsed > 0) {
                long refill = (elapsed * refillPerMinute) / NANOS_PER_MINUTE;
                if (refill > 0) {
                    tokens.set(Math.min(capacity, tokens.get() + refill));
                    lastRefillNanos.set(now);
                }
            }

            if (tokens.get() <= 0) {
                return false;
            }
            tokens.decrementAndGet();
            return true;
        }

        synchronized boolean isIdleSince(long cutoffNanos) {
            return lastRefillNanos.get() < cutoffNanos;
        }
    }
}
