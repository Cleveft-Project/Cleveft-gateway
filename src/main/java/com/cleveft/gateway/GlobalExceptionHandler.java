package com.cleveft.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns gateway-level failures into the same JSON error envelope the services
 * return, so the mobile client never has to special-case "the gateway broke".
 *
 * <p>The previous implementation collapsed everything to a bare 500 with an
 * empty body, which made a downstream service being offline indistinguishable
 * from a genuine bug.
 */
@Component
@Order(-2)
public class GlobalExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ObjectMapper objectMapper;

    public GlobalExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(ex);
        }

        HttpStatus status = resolveStatus(ex);
        String message = resolveMessage(status, ex);

        if (status.is5xxServerError()) {
            log.error("Gateway error routing {}: {}", exchange.getRequest().getURI().getPath(), ex.toString());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", exchange.getRequest().getURI().getPath());
        body.put("timestamp", OffsetDateTime.now().toString());

        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        try {
            DataBuffer buffer = response.bufferFactory()
                    .wrap(objectMapper.writeValueAsBytes(body));
            return response.writeWith(Mono.just(buffer));
        } catch (Exception serialisationFailure) {
            DataBuffer fallback = response.bufferFactory()
                    .wrap("{\"message\":\"Unexpected gateway error\"}".getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(fallback));
        }
    }

    private HttpStatus resolveStatus(Throwable ex) {
        if (ex instanceof ResponseStatusException rse) {
            HttpStatus resolved = HttpStatus.resolve(rse.getStatusCode().value());
            return resolved == null ? HttpStatus.INTERNAL_SERVER_ERROR : resolved;
        }
        // A refused connection means the target microservice is down, not that
        // the client sent something wrong.
        if (ex instanceof java.net.ConnectException || ex.getCause() instanceof java.net.ConnectException) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private String resolveMessage(HttpStatus status, Throwable ex) {
        if (status == HttpStatus.SERVICE_UNAVAILABLE) {
            return "That part of Cleveft is temporarily unavailable. Please try again shortly.";
        }
        if (status == HttpStatus.NOT_FOUND) {
            return "No route matches that request.";
        }
        if (status.is4xxClientError() && ex instanceof ResponseStatusException rse) {
            return rse.getReason() == null ? status.getReasonPhrase() : rse.getReason();
        }
        return "Something went wrong on our end.";
    }
}
