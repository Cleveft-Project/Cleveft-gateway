# Cleveft-gateway

The single entry point to the Cleveft backend. Every client request arrives
here on port `8080` and is routed to one of five microservices — nothing else
is exposed to the network.

Built with Spring Cloud Gateway (reactive, Netty) on Spring Boot 3.3.5, Java 21.

## Routes

| Inbound path                                    | Target service        | Default port |
| ----------------------------------------------- | --------------------- | ------------ |
| `/api/auth/**`                                   | auth-service          | 8084         |
| `/api/v1/transcriptions/**`                      | transcription-service | 8082         |
| `/api/v1/query/**`, `/api/v1/conversations/**`   | query-service         | 8081         |
| `/api/v1/examprep/**`                            | examprep-service      | 8085         |
| `/api/v1/collab/**`                              | collab-service        | 8086         |

Each target is overridable by environment variable — `AUTH_SERVICE_URL`,
`TRANSCRIPTION_SERVICE_URL`, `QUERY_SERVICE_URL`, `EXAMPREP_SERVICE_URL`,
`COLLAB_SERVICE_URL` — which is how the same image works both on a developer's
machine and inside the compose network.

## Authentication

Tokens are validated here, not by each service, using a custom
`JwtAuthenticationFilter`. There is no OAuth2 resource server involved: the auth
service signs HS256 tokens and the gateway verifies them against the same
shared secret.

`JWT_SECRET` **must be byte-identical** to `cleveft.jwt.secret` in
`Cleveft-auth-service`, or every authenticated request returns 401. Anything
shorter than 32 bytes is rejected by the HS256 signer at startup.

Everything requires a valid bearer token except these public paths:

```
/api/auth/signup
/api/auth/signin
/api/auth/refresh
/api/auth/status
/actuator/**
```

## Rate limiting

`RateLimitFilter` applies a per-client token bucket, on by default.

| Variable              | Default | Meaning                       |
| --------------------- | ------- | ----------------------------- |
| `RATE_LIMIT_ENABLED`  | `true`  | Turn the filter off entirely  |
| `RATE_LIMIT_CAPACITY` | `120`   | Bucket size                   |
| `RATE_LIMIT_REFILL`   | `120`   | Tokens restored per minute    |

Rejected requests carry a `Retry-After` header.

## CORS

The Expo dev client runs on `localhost:8081`/`8083` in a browser and on an
arbitrary LAN IP on a physical device, so origins are matched by **pattern**
rather than listed exhaustively. Override with
`CORS_ALLOWED_ORIGIN_PATTERNS`; `*` is fine locally, pin it before deploying.

One subtlety worth knowing: the auth service carries its own CORS config so it
can be hit directly during development. Proxied through here, that would set
the CORS headers twice and the browser rejects duplicated values even when they
match — so a `DedupeResponseHeader` default filter retains the first of each.

## Timeouts and body size

Lecture audio is streamed through to the transcription service. `max-in-memory-size`
caps only what the gateway buffers (8MB), not the upload size. The HTTP client
allows a 120s response timeout, because the initial upload round trip has to
survive even though the client subsequently polls for status.

## Running it

With the rest of the stack:

```bash
cd ../cleveft-infra
docker compose --profile services up -d --build
```

On its own:

```bash
mvn spring-boot:run
```

Health and route introspection are exposed at `/actuator/health`,
`/actuator/info` and `/actuator/gateway`.
