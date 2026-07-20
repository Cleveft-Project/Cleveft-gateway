# Cleveft API Gateway

An edge routing and security proxy built with **Spring Cloud Gateway** and **Spring Security WebFlux**. This service acts as the single, centralized entry point for the Cleveft microservices architecture, managing cross-cutting concerns like reverse proxy routing, path mapping, and stateless security protocols.

## 🛠️ Tech Stack
* **Framework:** Spring Boot 3.3.x
* **Routing:** Spring Cloud Gateway (Reactive Netty)
* **Security:** Spring Security WebFlux (Stateless, JWT OAuth2 Resource Server enabled)

## 🌐 Architecture & Route Mapping
The gateway runs on port `8080` and dynamically forwards incoming traffic to the internal microservice cluster based on path predicates:

| Route ID | Inbound Path Pattern | Target Local URI | Purpose |
| :--- | :--- | :--- | :--- |
| `auth-service` | `/api/auth/**` | `http://localhost:8084` | User identity, registration, & sign-in |
| `query-service` | `/api/v1/query/**` | `http://localhost:8081` | Core RAG engine & academic query pipelines |

## 🚀 Getting Started

### Prerequisites
* Java 21+ / JDK 25
* Apache Maven 3.x

### Configuration
The routing topology and security rules are maintained in `src/main/resources/application.yml`. CSRF protection is disabled for stateless REST operations, and the `/api/auth/**` path is configured to permit unauthenticated token acquisition.

### Running the Application
```bash
# Navigate to the directory and run using Maven
cd Cleveft-gateway
mvn clean spring-boot:run