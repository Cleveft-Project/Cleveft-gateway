# Cleveft Gateway

The API gateway for Cleveft, built with Spring Cloud Gateway. It routes requests
from the mobile app to the backend services, validates access tokens, and
applies CORS and rate limiting.

## Routes

| Path | Service | Target variable |
| --- | --- | --- |
| `/api/auth/**` | [Auth](https://github.com/Cleveft-Project/Cleveft-auth-service) | `AUTH_SERVICE_URL` |
| `/api/v1/transcriptions/**` | [Transcription](https://github.com/Cleveft-Project/cleveft-transcription-service) | `TRANSCRIPTION_SERVICE_URL` |
| `/api/v1/query/**`, `/api/v1/conversations/**` | [Query](https://github.com/Cleveft-Project/cleveft-query-service) | `QUERY_SERVICE_URL` |
| `/api/v1/examprep/**` | [Exam Prep](https://github.com/Cleveft-Project/cleveft-examprep-service) | `EXAMPREP_SERVICE_URL` |
| `/api/v1/collab/**` | [Collab](https://github.com/Cleveft-Project/cleveft-collab-service) | `COLLAB_SERVICE_URL` |

> [!IMPORTANT]
> Do not add a route for `/internal/**`. The services use those endpoints to
> call each other, and they do not authenticate the caller.

## Authentication

The gateway verifies the JWT on each request and passes the user's identity to
the target service in the `X-User-Id`, `X-User-Email` and `X-User-Role` headers.
Any copies of these headers sent by the client are removed first. Services trust
the headers and do not parse tokens themselves, so they should not be reachable
from outside the network.

Requests with a missing or invalid token receive a `401` response, with the
reason in the `X-Auth-Error` header.

These paths do not require a token:

- `/api/auth/signup`
- `/api/auth/signin`
- `/api/auth/refresh`
- `/api/auth/status`
- `/api/auth/forgot-password`
- `/api/auth/verify-code`
- `/api/auth/reset-password`
- `/actuator/**`

## Rate limiting

Requests are limited with a token bucket per access token, or per IP address when
no token is sent. Clients over the limit receive a `429` response with a
`Retry-After` header. Counters are held in memory, so each gateway instance
enforces its own limit.

## Configuration

| Variable | Default | Description |
| --- | --- | --- |
| `JWT_SECRET` | Placeholder | Token signing key. Must match the auth service and be at least 32 bytes. |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Local and LAN origins | Comma-separated origin patterns. Set explicitly in production. |
| `RATE_LIMIT_ENABLED` | `true` | Enables rate limiting. |
| `RATE_LIMIT_CAPACITY` | `120` | Maximum burst size, in requests. |
| `RATE_LIMIT_REFILL` | `120` | Requests restored per minute. |
| `SERVER_PORT` | `8080` | Port the gateway listens on. |

Each service URL in the routes table defaults to that service's port on
`localhost`.

## Running locally

You need Java 21 and Maven.

```bash
mvn spring-boot:run
```

The gateway starts on <http://localhost:8080>. Check it with:

```bash
curl http://localhost:8080/actuator/health
```

To start the whole backend instead, see [`cleveft-infra`](https://github.com/Cleveft-Project/cleveft-infra).

## License

Copyright © 2026 The Cleveft Project. Licensed under the
[GNU Affero General Public License v3.0](LICENSE).
