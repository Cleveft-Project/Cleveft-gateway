package com.cleveft.gateway.filters;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Request/response access log with timing, tagged by the authenticated user
 * where one is present. Runs last so the recorded status is the real one.
 */
@Component
public class LoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long start = System.nanoTime();
        String method = String.valueOf(exchange.getRequest().getMethod());
        String path = exchange.getRequest().getURI().getPath();

        return chain.filter(exchange).doFinally(signal -> {
            long millis = (System.nanoTime() - start) / 1_000_000;
            Object status = exchange.getResponse().getStatusCode();
            String user = exchange.getRequest().getHeaders()
                    .getFirst(JwtAuthenticationFilter.USER_ID_HEADER);

            log.info("{} {} -> {} ({}ms){}",
                    method, path, status, millis,
                    user == null ? "" : " user=" + user);
        });
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
