# OrderFlow

[![CI](https://github.com/gopichandreddy007/orderflow-microservices/actions/workflows/ci.yml/badge.svg)](https://github.com/gopichandreddy007/orderflow-microservices/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-b07219)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-event--driven-231f20)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)

Event-driven order processing built as two Spring Boot microservices that talk to each other through Apache Kafka. A customer places an order, the inventory service reserves stock (all or nothing), and the order is confirmed or rejected, without the services ever calling each other directly.

## Architecture

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant O as order-service :8081
    participant K as Kafka
    participant I as inventory-service :8082
    participant ODB as orders DB
    participant IDB as inventory DB

    C->>O: POST /api/auth/token
    O-->>C: JWT (HS256, roles claim)
    C->>O: POST /api/orders (Bearer JWT)
    O->>ODB: save order (PENDING)
    O-->>C: 201 Created, status PENDING
    O->>K: OrderCreatedEvent → orders.created (after commit)
    K->>I: OrderCreatedEvent
    I->>IDB: lock rows, check every line, reserve stock, record result
    I->>K: InventoryResultEvent → inventory.results (after commit)
    K->>O: InventoryResultEvent
    O->>ODB: order → CONFIRMED (with total) or REJECTED (with reason)
    C->>O: GET /api/orders/{id}
```

| Service | Owns | Publishes | Consumes |
|---|---|---|---|
| **order-service** | orders, order lines, JWT issuing | `orders.created` | `inventory.results` |
| **inventory-service** | product catalog, stock, processed orders | `inventory.results` | `orders.created` |

Each service has its own PostgreSQL database and its own copy of the event contracts, so they share a JSON schema and nothing else.

## What it demonstrates

- **Microservices with event-driven communication**: Apache Kafka topics keyed by order id, so events for one order stay in order on one partition.
- **No phantom events**: events are sent with `@TransactionalEventListener(AFTER_COMMIT)`, so Kafka never sees an order that was rolled back. The producer uses `acks=all` and idempotence.
- **Idempotent consumers**: inventory records each processed order id. A redelivered message re-sends the stored result instead of reserving stock twice, and the order service ignores duplicate results.
- **All-or-nothing stock reservation under concurrency**: `SELECT … FOR UPDATE` row locks (pessimistic locking) during reservation, plus `@Version` optimistic locking on admin stock edits, so stock can't be oversold.
- **Failure handling**: `DefaultErrorHandler` retries twice and then sends the record to a dead-letter topic (`<topic>.DLT`). `ErrorHandlingDeserializer` keeps a malformed message from blocking the partition.
- **Spring Security with JWT**: a stateless OAuth2 resource server. The order service issues HS256 tokens and both services validate them. Role-based access: customers see only their own orders (and get 404, not 403, for others'), and admins manage the catalog.
- **REST API design**: validation with Bean Validation, RFC 9457 `ProblemDetail` errors, `201 Created` with a `Location` header, paging and sorting, and OpenAPI/Swagger UI.
- **Database migrations with Flyway**, Hibernate schema validation, and indexes for the main query paths.
- **Testing**: 25 tests across unit tests (JUnit 5, Mockito), web-layer tests (`@WebMvcTest` with Spring Security Test), JPA tests on the real Flyway schema (`@DataJpaTest`), and integration tests against an embedded Kafka broker (`@EmbeddedKafka`, Awaitility).
- **Docker and CI/CD**: a multi-stage, non-root Docker image, Docker Compose for the whole stack, and a GitHub Actions pipeline that runs the tests and then an end-to-end smoke test against the real containers.

## Tech stack

Java 17 · Spring Boot 3.5 · Spring Web · Spring Data JPA / Hibernate · Spring Security (OAuth2 Resource Server, JWT) · Spring for Apache Kafka · PostgreSQL 16 · Flyway · springdoc-openapi · JUnit 5 · Mockito · H2 · Embedded Kafka · Docker · Docker Compose · GitHub Actions · Maven

## Run it

**Everything in Docker** (needs Docker only):

```bash
docker compose up -d --build
bash scripts/smoke-test.sh     # optional: places orders and checks the results end to end
```

**Services from your IDE** (needs JDK 17). Start the infrastructure, then run each service:

```bash
docker compose up -d postgres kafka
KAFKA_BOOTSTRAP_SERVERS=localhost:29092 ./mvnw -pl order-service spring-boot:run
KAFKA_BOOTSTRAP_SERVERS=localhost:29092 ./mvnw -pl inventory-service spring-boot:run
```

**Tests** (no Docker needed: they use H2 and an embedded Kafka broker):

```bash
./mvnw verify
```

Swagger UI: http://localhost:8081/swagger-ui.html (orders) and http://localhost:8082/swagger-ui.html (inventory)

## Try the API

Demo users: `alice` / `customer123`, `bob` / `customer123` (customers) and `admin` / `admin123`. They're for local use only; set `JWT_SECRET` and the `DEMO_*_PASSWORD` variables anywhere else.

```bash
# 1. Get a token
TOKEN=$(curl -s -X POST localhost:8081/api/auth/token -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"customer123"}' | jq -r .accessToken)

# 2. Browse the catalog (public)
curl -s localhost:8082/api/products | jq

# 3. Place an order: it comes back PENDING
curl -s -X POST localhost:8081/api/orders -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"lines":[{"sku":"KB-001","quantity":2},{"sku":"MS-002","quantity":1}]}' | jq

# 4. A moment later it is CONFIRMED with a total, or REJECTED with a reason
curl -s localhost:8081/api/orders -H "Authorization: Bearer $TOKEN" | jq
```

| Method | Endpoint | Access |
|---|---|---|
| `POST` | `/api/auth/token` | public |
| `POST` | `/api/orders` | authenticated |
| `GET` | `/api/orders/{id}` | owner or ADMIN |
| `GET` | `/api/orders?page=0&size=20` | own orders (ADMIN: all) |
| `GET` | `/api/products`, `/api/products/{sku}` | public |
| `POST` | `/api/products` | ADMIN |
| `PATCH` | `/api/products/{sku}/stock` | ADMIN |

## Project structure

```
orderflow-microservices/
├── order-service/          orders API, JWT issuing, Kafka producer/consumer
│   └── src/main/java/.../order/{api,auth,config,domain,event,messaging}
├── inventory-service/      catalog API, stock reservation, Kafka producer/consumer
│   └── src/main/java/.../inventory/{api,config,domain,event,messaging}
├── docker-compose.yml      PostgreSQL, Kafka (KRaft), both services
├── Dockerfile              multi-stage build shared by both services
├── scripts/smoke-test.sh   end-to-end checks used by CI
└── .github/workflows/ci.yml
```

## Next steps

- Transactional outbox, so an event survives a crash between the database commit and the Kafka send
- API gateway with centralised auth, and an identity provider (Keycloak) in place of the demo users
- Distributed tracing with OpenTelemetry, and metrics dashboards with Prometheus and Grafana
- Kubernetes manifests / Helm chart
