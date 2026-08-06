<div align="center">

# 🚪 Cleveft Gateway

**The single entry point to the Cleveft backend.**

Every client request arrives here and is routed to one of five microservices.
Nothing else is exposed to the network.

<br/>

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2023.0.3-6DB33F?style=flat-square&logo=spring&logoColor=white)
![JWT](https://img.shields.io/badge/JWT-HS256-000000?style=flat-square&logo=jsonwebtokens&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)
![Port](https://img.shields.io/badge/Port-8080-6C757D?style=flat-square)

</div>

---

## 🧭 Route fan-out

```mermaid
flowchart LR
    C["📱 Cleveft app"] --> G["🚪 Gateway :8080"]
    G -->|"/api/auth/**"| A["🔐 Auth :8084"]
    G -->|"/api/v1/transcriptions/**"| T["🎙️ Transcription :8082"]
    G -->|"/api/v1/query/**<br/>/api/v1/conversations/**"| Q["💬 Query :8081"]
    G -->|"/api/v1/examprep/**"| E["📝 Exam Prep :8085"]
    G -->|"/api/v1/collab/**"| S["🤝 Collab :8086"]
```

| Inbound path | Service | Override with |
| :--- | :--- | :--- |
| `/api/auth/**` | auth | `AUTH_SERVICE_URL` |
| `/api/v1/transcriptions/**` | transcription | `TRANSCRIPTION_SERVICE_URL` |
| `/api/v1/query/**`, `/api/v1/conversations/**` | query | `QUERY_SERVICE_URL` |
| `/api/v1/examprep/**` | exam prep | `EXAMPREP_SERVICE_URL` |
| `/api/v1/collab/**` | collab | `COLLAB_SERVICE_URL` |

Every target is an environment variable, which is how one image works both on a
developer's machine and inside the compose network.

> [!IMPORTANT]
> **`/internal/**` is deliberately absent from that table.** Four services expose
> internal routes — per-user activity counts for the circle board, and the
> cascading deletes that erase an account — and none of them authenticate a
> caller, because they trust the network they sit on. They are reachable from
> inside the compose network and from nowhere else. Adding a gateway route to
> `/internal` would put an unauthenticated "delete this user" endpoint on the
> public internet.

---

## 🔒 Authentication

Tokens are validated **here**, once, by a custom `JwtAuthenticationFilter` — not
by each service individually.

> [!IMPORTANT]
> There is no OAuth2 resource server involved. The auth service signs HS256
> tokens and this gateway verifies them against the same shared secret, so
> `JWT_SECRET` must be byte-identical in both.

Everything requires a valid bearer token except:

```
/api/auth/signup
/api/auth/signin
/api/auth/refresh
/api/auth/status
/actuator/**
```

---

## 🛡️ Rate limiting

`RateLimitFilter` applies a per-client token bucket, on by default. Rejected
requests carry a `Retry-After` header.

| Variable | Default | Meaning |
| :--- | :--- | :--- |
| `RATE_LIMIT_ENABLED` | `true` | Turn the filter off entirely |
| `RATE_LIMIT_CAPACITY` | `120` | Bucket size |
| `RATE_LIMIT_REFILL` | `120` | Tokens restored per minute |

---

## 🌐 CORS

The Expo dev client runs on `localhost:8081`/`8083` in a browser and on an
arbitrary LAN IP on a physical device, so origins are matched by **pattern**
rather than listed exhaustively. Override with `CORS_ALLOWED_ORIGIN_PATTERNS`;
`*` is fine locally, pin it before deploying.

<details>
<summary><b>Why a DedupeResponseHeader filter is applied to every route</b></summary>

<br/>

The auth service carries its own CORS config so it can be hit directly during
development. Proxied through here, that sets the CORS headers **twice** — and a
browser rejects a header with duplicate values even when both values match. A
`DedupeResponseHeader` default filter retains the first of each, applied to all
routes so this cannot resurface as other services grow their own CORS config.

</details>

---

## ⏱️ Timeouts and body size

| Setting | Value | Why |
| :--- | :--- | :--- |
| `max-in-memory-size` | `8MB` | Caps what the gateway *buffers*, not the upload size |
| `connect-timeout` | `5s` | |
| `response-timeout` | `120s` | The initial lecture upload round trip has to survive, even though the client then polls for status |

---

## 🚀 Running it

**With the full stack**

```bash
cd ../cleveft-infra
docker compose --profile services up -d --build
```

**On its own**

```bash
mvn spring-boot:run
```

Health and route introspection are exposed at `/actuator/health`,
`/actuator/info` and `/actuator/gateway`.

---

## 📄 Licence

Copyright © 2026 The Cleveft Project

Licensed under the **GNU Affero General Public License v3.0**. You are free to
use, study, modify and redistribute this software. If you run a modified version
as a network service, you must offer its source to the people using it — see
section 13 of [`LICENSE`](LICENSE) for the exact obligation.

Cleveft is licensed this way deliberately: it stays open to anyone who wants to
learn from it or build on it, and closed to anyone who wants to take it
proprietary.

<div align="center">
<sub>Part of the <a href="https://github.com/Cleveft-Project">Cleveft</a> platform</sub>
</div>
