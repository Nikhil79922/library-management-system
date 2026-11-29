# Library Management System — Project Architecture & Monitoring Plan

## 1. Project Overview

**Project:** Library Management System  
**Backend:** Java 21 + Spring Boot  
**Framework:** Spring Boot 4.x  
**Database:** PostgreSQL  
**Database Client:** pgAdmin  
**Build Tool:** Maven  
**Containerization:** Docker + Docker Compose  
**Monitoring:** Prometheus + Grafana  
**Logging:** SLF4J + Logback  
**Metrics:** Spring Boot Actuator + Micrometer

### Current Infrastructure

| Component | Technology | Status |
|---|---|---|
| Backend | Spring Boot | Implemented |
| Database | PostgreSQL | Running locally |
| Database management | pgAdmin | Available |
| API documentation | Springdoc / Swagger | Implemented |
| Authentication | Spring Security + JWT | Implemented |
| Rate limiting | Redis-backed rate limiter | Implemented |
| Logging | SLF4J + Logback | Implemented |
| Request correlation | MDC request ID | Implemented |
| User context logging | MDC user ID | Implemented |
| Metrics instrumentation | Actuator + Micrometer | Configured |
| Metrics collection | Prometheus | Planned |
| Dashboards | Grafana | Planned |
| Centralized logging | Loki | Future |
| Distributed tracing | OpenTelemetry + Tempo | Future |

---

# 2. Recommended Project Structure

Preserve the existing Java package structure. Add monitoring configuration at the project root.

```text
library-management/
│
├── .idea/
├── .mvn/
│
├── docs/
│
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com.nikkssy.library_management/
│   │   │       │
│   │   │       ├── aspects/
│   │   │       ├── config/
│   │   │       ├── controllers/
│   │   │       ├── dto/
│   │   │       ├── entity/
│   │   │       ├── exception/
│   │   │       ├── init/
│   │   │       ├── mapper/
│   │   │       ├── model/
│   │   │       ├── repository/
│   │   │       ├── security/
│   │   │       ├── services/
│   │   │       ├── specification/
│   │   │       │
│   │   │       └── LibraryManagementApplication.java
│   │   │
│   │   └── resources/
│   │       ├── application.yml
│   │       └── application-dev.yml
│   │
│   └── test/
│
├── monitoring/
│   │
│   ├── prometheus/
│   │   └── prometheus.yml
│   │
│   └── grafana/
│       ├── provisioning/
│       └── dashboards/
│
├── target/
│
├── docker-compose.yml
├── .env
├── .gitignore
├── pom.xml
├── mvnw
└── mvnw.cmd
```

## 3. Directory Responsibilities

| Directory / File | Responsibility |
|---|---|
| `src/main/java` | Backend application source code |
| `aspects/` | Logging aspects and execution-time tracking |
| `config/` | Spring configuration, security, rate limiting |
| `controllers/` | REST API endpoints |
| `dto/` | Request and response objects |
| `entity/` | JPA entities |
| `exception/` | Custom exceptions and global exception handling |
| `mapper/` | Entity-to-DTO mapping |
| `repository/` | Database operations |
| `security/` | JWT and OAuth2 security components |
| `services/` | Business logic |
| `specification/` | Dynamic JPA specifications |
| `resources/` | Application configuration |
| `docs/` | Architecture and API documentation |
| `monitoring/prometheus/` | Prometheus scraping configuration |
| `monitoring/grafana/` | Grafana provisioning and dashboards |
| `docker-compose.yml` | Docker service orchestration |
| `.env` | Environment-specific configuration |

---

# 4. Monitoring Architecture

## 4.1 Component Architecture

```mermaid
flowchart TD

    A["Spring Boot Application :8081"]
    B["Spring Boot Actuator"]
    C["Micrometer"]
    D["Prometheus :9090"]
    E["Grafana :3000"]

    A --> B
    B --> C

    D -->|"Scrapes metrics"| C
    E -->|"PromQL queries"| D

    F["PostgreSQL - Local"]
    A <-->|"Database queries"| F
```

### Component Responsibilities

**Spring Boot Application**
- Executes business operations.
- Handles HTTP requests.
- Interacts with PostgreSQL.
- Produces application metrics.

**Spring Boot Actuator**
- Exposes application health information.
- Exposes application metrics.
- Provides the Prometheus endpoint.

**Micrometer**
- Instruments application metrics.
- Provides a vendor-neutral metrics facade.
- Exposes metrics in Prometheus format through its registry.

**Prometheus**
- Scrapes application metrics.
- Stores time-series data.
- Supports PromQL queries.
- Provides metric data to Grafana.

**Grafana**
- Connects to Prometheus as a data source.
- Visualizes application performance.
- Provides dashboards and alerting capabilities.

---

# 5. Local Development and Docker Architecture

## 5.1 Initial Deployment Architecture

PostgreSQL will continue running locally. We will not migrate the database into Docker during the initial monitoring implementation.

```mermaid
flowchart TB

    subgraph MAC["MacBook - Local Development"]
        
        APP["Spring Boot Application :8081"]
        DB["PostgreSQL - Local Installation"]
        PG["pgAdmin"]

        subgraph DOCKER["Docker Environment"]
            PROM["Prometheus :9090"]
            GRAF["Grafana :3000"]
        end

        APP <-->|"JDBC"| DB
        PG -->|"Database Management"| DB

        PROM -->|"Scrape /actuator/prometheus"| APP
        GRAF -->|"Query Metrics"| PROM

    end
```

### Initial Component Configuration

| Component | Port | Execution |
|---|---:|---|
| Spring Boot | 8081 | Local |
| PostgreSQL | Existing configured port | Local |
| pgAdmin | Existing configured port | Local |
| Prometheus | 9090 | Docker |
| Grafana | 3000 | Docker |

### Docker Networking

Because Spring Boot runs directly on macOS while Prometheus runs inside Docker, Prometheus will use:

```text
host.docker.internal:8081
```

If Spring Boot is containerized later, the Prometheus target will change to the Spring Boot Docker Compose service name.

---

# 6. Monitoring Configuration

## 6.1 Existing Maven Dependencies

Already configured:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>

<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
</dependency>
```

No additional Prometheus dependency is required for the initial integration.

## 6.2 Existing Actuator Configuration

Current application configuration:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus

  endpoint:
    health:
      show-details: always
```

Production configuration should restrict health details and protect management endpoints.

## 6.3 Prometheus Configuration

File:

```text
monitoring/prometheus/prometheus.yml
```

Configuration:

```yaml
global:
  scrape_interval: 15s
  evaluation_interval: 15s

scrape_configs:
  - job_name: "library-management"
    metrics_path: "/actuator/prometheus"
    scrape_interval: 5s

    static_configs:
      - targets:
          - "host.docker.internal:8081"
```

### Configuration Explanation

| Property | Purpose |
|---|---|
| `scrape_interval` | Default metric collection interval |
| `evaluation_interval` | Prometheus rule evaluation interval |
| `job_name` | Application identification |
| `metrics_path` | Spring Boot Prometheus endpoint |
| `targets` | Application address accessible from Prometheus |

---

# 7. Docker Compose Configuration

File:

```text
docker-compose.yml
```

Initial Prometheus service:

```yaml
services:

  prometheus:
    image: prom/prometheus:latest
    container_name: library-prometheus
    restart: unless-stopped

    ports:
      - "9090:9090"

    volumes:
      - ./monitoring/prometheus/prometheus.yml:/etc/prometheus/prometheus.yml:ro
      - prometheus_data:/prometheus

    command:
      - "--config.file=/etc/prometheus/prometheus.yml"
      - "--storage.tsdb.path=/prometheus"

volumes:
  prometheus_data:
```

Important:
- Merge this service into the existing Compose file.
- Do not duplicate the `services` or `volumes` sections.
- Pin a tested Prometheus image version rather than keeping `latest` for reproducible deployments.
- Configure Docker log rotation where appropriate.

### Start Prometheus

```bash
docker compose up -d prometheus
```

Check containers:

```bash
docker ps
```

---

# 8. Prometheus Verification

## Prometheus Dashboard

```text
http://localhost:9090
```

## Targets

```text
http://localhost:9090/targets
```

Expected status:

```text
library-management    UP
```

## Spring Boot Health

```bash
curl http://localhost:8081/actuator/health
```

## Prometheus Metrics

```bash
curl http://localhost:8081/actuator/prometheus
```

Example metric names:

```text
jvm_memory_used_bytes
jvm_memory_max_bytes
jvm_gc_pause_seconds
process_cpu_usage
http_server_requests_seconds_count
http_server_requests_seconds_sum
```

The exact metrics depend on application instrumentation and activity.

## Example PromQL Queries

HTTP request count:

```promql
http_server_requests_seconds_count
```

Request rate over five minutes:

```promql
sum(rate(http_server_requests_seconds_count[5m]))
```

JVM memory usage:

```promql
jvm_memory_used_bytes
```

CPU usage:

```promql
process_cpu_usage
```

HTTP request duration:

```promql
rate(http_server_requests_seconds_sum[5m])
/
rate(http_server_requests_seconds_count[5m])
```

These are initial exploration queries. Production dashboards should use suitable labels and aggregations.

---

# 9. Grafana Architecture

Grafana will be added after Prometheus is successfully collecting application metrics.

### Grafana Configuration

| Property | Value |
|---|---|
| Container | Grafana |
| Port | 3000 |
| Data source | Prometheus |
| Data source URL | `http://prometheus:9090` |
| Dashboard storage | Provisioned dashboards |

Important: Inside Docker, Grafana must use the Prometheus container's service name, not `localhost:9090`.

### Planned Dashboard Panels

**Application Performance**
- Total HTTP requests.
- Requests per second.
- Average response time.
- HTTP 4xx and 5xx rates.
- Slowest endpoints.

**JVM Monitoring**
- Heap memory usage.
- Non-heap memory usage.
- Garbage collection.
- Thread count.

**Database Monitoring**
- HikariCP active connections.
- Idle connections.
- Pending connection requests.
- Connection pool utilization.

**System Monitoring**
- CPU usage.
- Process uptime.
- JVM uptime.
- Thread activity.

**Business Metrics**
- Book creation count.
- User registration count.
- Successful login count.
- Failed authentication count.
- Rate-limit events.

---

# 10. Future Observability Architecture

After Prometheus and Grafana are working, expand the monitoring stack.

```mermaid
flowchart TB

    APP["Spring Boot Application"]

    subgraph OBS["Observability Stack - Docker"]
        PROM["Prometheus"]
        LOKI["Grafana Loki"]
        TEMPO["Grafana Tempo"]
        GRAF["Grafana"]
    end

    APP -->|"Metrics - Micrometer"| PROM
    APP -->|"Application Logs"| LOKI
    APP -->|"Traces - OpenTelemetry"| TEMPO

    GRAF --> PROM
    GRAF --> LOKI
    GRAF --> TEMPO
```

### Future Components

| Component | Responsibility |
|---|---|
| Prometheus | Metrics collection and storage |
| Grafana | Monitoring dashboards |
| Loki | Centralized log aggregation |
| OpenTelemetry | Application instrumentation and telemetry |
| Tempo | Distributed trace storage |

### Why Add These?

**Loki**
- Centralized application log collection.
- Search logs by request ID.
- Investigate application exceptions.
- Correlate logs across application instances.

**OpenTelemetry**
- Capture distributed traces.
- Understand request execution across components.
- Identify slow operations and dependencies.

**Tempo**
- Store and query distributed traces.
- Connect trace information with Grafana dashboards.

---

# 11. Logging and Monitoring Correlation

The application already has MDC-based request and user context.

Example:

```text
[requestId] [userId] [level] [logger] - message
```

Example log:

```text
[req-A123] [USER-101] INFO BookService - Fetching book
```

### Context Responsibilities

| Context | Purpose |
|---|---|
| `requestId` | Identifies an individual HTTP request |
| `userId` | Identifies the authenticated application user |
| `traceId` | Identifies a distributed trace when tracing is integrated |

Important:
- MDC is thread-local by default.
- Asynchronous execution requires context propagation.
- Avoid high-cardinality metric labels such as user ID and request ID.
- Use request IDs and user IDs in logs and traces, not as Prometheus metric labels.

---

# 12. Implementation Roadmap

## Phase 1 — Prometheus

- [x] Add Actuator dependency.
- [x] Add Micrometer Prometheus registry.
- [x] Expose `/actuator/prometheus`.
- [ ] Create `monitoring/prometheus/prometheus.yml`.
- [ ] Add Prometheus to Docker Compose.
- [ ] Start Prometheus container.
- [ ] Verify Prometheus target status is UP.
- [ ] Execute initial PromQL queries.

## Phase 2 — Grafana

- [ ] Add Grafana to Docker Compose.
- [ ] Configure Prometheus data source.
- [ ] Verify data source connectivity.
- [ ] Create Spring Boot dashboard.
- [ ] Create JVM dashboard.
- [ ] Create database connection pool dashboard.
- [ ] Save dashboard provisioning configuration.

## Phase 3 — Custom Metrics

- [ ] Book creation counter.
- [ ] User registration counter.
- [ ] Authentication success/failure counters.
- [ ] Rate-limit event counter.
- [ ] Business operation timers.

## Phase 4 — Centralized Logging

- [ ] Add Loki.
- [ ] Configure Docker log collection.
- [ ] Connect Loki to Grafana.
- [ ] Search logs using request IDs.
- [ ] Build error-log dashboard.

## Phase 5 — Distributed Tracing

- [ ] Integrate OpenTelemetry instrumentation.
- [ ] Add Tempo.
- [ ] Capture HTTP traces.
- [ ] Trace database operations.
- [ ] Correlate traces with application logs.

## Phase 6 — Alerting

- [ ] Application downtime alert.
- [ ] High HTTP 5xx rate alert.
- [ ] High API latency alert.
- [ ] JVM memory alert.
- [ ] Database connection pool saturation alert.
- [ ] Rate-limit spike alert.

---

# 13. Important Production Considerations

1. Secure Actuator endpoints.
2. Do not expose internal health details publicly.
3. Never log passwords, OTPs, JWTs or refresh tokens.
4. Do not use user IDs or request IDs as Prometheus metric labels.
5. Configure retention for Prometheus data and centralized logs.
6. Configure persistent Docker volumes.
7. Use environment variables or a secrets manager for credentials.
8. Pin container image versions.
9. Restrict monitoring services to trusted networks.
10. Establish performance baselines before defining alert thresholds.

---

# 14. Current Implementation Goal

**Immediate objective:**

Complete Prometheus + Grafana locally using Docker.

Keep:
- Spring Boot running locally.
- PostgreSQL running locally.
- pgAdmin running as currently configured.

Run:
- Prometheus inside Docker.
- Grafana inside Docker.

Once this works, expand to Loki and Tempo.

**Implementation principle:** Complete and verify one component before introducing the next. Avoid unnecessary infrastructure complexity during the learning phase.
