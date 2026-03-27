# AviationZone

ICAO airport lookup microservice: exposes `GET /api/v1/airports/{icao}`, calls an upstream AviationAPI-compatible HTTP service, and returns airport metadata plus optional chart references.

---

## Requirements

| Requirement | Notes |
|-------------|--------|
| **Java** | **17+** (LTS) |
| **Maven** | **3.9+** (or build/run via **Docker** only) |
| **Network** | Outbound HTTPS to your configured upstream (default: AviationAPI host) |
| **Optional** | `AVIATION_API_KEY` and/or `AVIATION_API_BEARER` if the upstream requires auth |

---

## Setup and run

### 1. Get the code

Open a terminal in the project root (directory that contains `pom.xml`).

### 2. Optional: upstream credentials

If your provider requires authentication:

```bash
export AVIATION_API_KEY=your-key
# or
export AVIATION_API_BEARER=your-token
```

Bearer wins over API key when both are set. Header names are configurable (see **Configuration**).

### 3. Run (development)

```bash
mvn spring-boot:run
```

Wait until the log shows Tomcat started. Default port is **8080**.

### 4. Smoke test

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/actuator/health
```

Expect **200**. Example lookup:

```bash
curl -s http://localhost:8080/api/v1/airports/KATL | head -c 400
```

Stop the app with **Ctrl+C** in the terminal where it is running.

If every ICAO returns **404** or an error JSON, the upstream often needs credentials—set step 2 and retry.

### 5. Build a runnable JAR

```bash
mvn clean package
java -jar target/aviation-zone.jar
```

Skip tests during build: `mvn clean package -DskipTests`.

### 6. Docker

```bash
docker build -t aviation-zone .
docker run --rm -p 8080:8080 -e AVIATION_API_KEY=your-key aviation-zone
```

---

## Configuration

Environment variables map into `application.yml` (Spring relaxed binding):

| Property | Description |
|----------|-------------|
| `aviation.aviation-api.base-url` | Upstream root URL (default `https://api-v2.aviationapi.com`) |
| `aviation.aviation-api.path-template` | Path segment (default `/v2/charts`). |
| `aviation.aviation-api.query-template` | Query string appended to the path (default `airport={icao}&airac=0`). Only `{icao}` is substituted, **lowercase** (AviationAPI v2 charts convention). Set to empty to use **path-only** mode: then `path-template` must include `{icao}` (uppercased in the path). |
| `aviation.aviation-api.api-key` | Optional; env **`AVIATION_API_KEY`** |
| `aviation.aviation-api.bearer-token` | Optional; env **`AVIATION_API_BEARER`** (takes precedence over API key when set) |
| `aviation.aviation-api.api-key-header` | Header name for API key (default `X-API-Key`) |
| `aviation.aviation-api.connect-timeout-ms` / `read-timeout-ms` | HTTP timeouts (read timeout is set higher for large chart JSON in `application.yml`) |

**Resilience** (retry, circuit breaker) is under `resilience4j` in `application.yml`. Resilience4j uses fixed property names; see comments in that file. In short: **`failure-rate-threshold`** is the percentage (0–100) of failed calls in the sliding window (after **`minimum-number-of-calls`**) before the circuit can open; **`sliding-window-size`** is how many recent calls are kept.

If your upstream uses a different URL shape, adjust **`path-template`** / **`query-template`** and auth-related properties.

**If the host responds but lookups return 404:** AviationAPI v2 charts expects **`GET /v2/charts?airport=katl&airac=0`**, not `/v2/charts/KATL`. Keep the default **`query-template`** so the request matches the real API.

---

## API (quick reference)

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/v1/airports/{icao}` | Four-letter ICAO (case-insensitive), e.g. `KJFK` |
| `GET` | `/actuator/health` | Health (circuit breaker info when enabled) |
| `GET` | `/actuator/prometheus` | Prometheus scrape endpoint |
| `GET` | `/actuator/metrics` | Actuator metrics JSON |

Example:

```bash
curl -s http://localhost:8080/api/v1/airports/KJFK | jq .
```

**Response shape:** flat airport fields (`icao`, `iata`, `name`, `city`, `region`, `country`, `military`, …) plus optional **`charts`**: object whose keys are provider categories (`airport_diagram`, `general`, …) and values are arrays of chart rows (`chart_name`, `pdf_name`, `pdf_url`, `did_change`, …). Unknown upstream categories are preserved.

---

## Project details

### What it does

The service is **stateless**: it validates ICAO (four Latin letters), calls **`AirportInformationProvider`**, maps the result to HTTP JSON, and records metrics. It does **not** hard-code one vendor’s JSON shape everywhere—parsing is isolated in **`AviationApiJsonParser`**, which tolerates common field aliases (`icao_ident`, `faa_ident`, etc.) and JSON **error envelopes** such as `{"status":"error","status_code":"404",...}`.

### Technology stack

- **Spring Boot 3** (Maven), **Java 17**
- **Lombok** on config and domain helpers; API DTOs use **Java records** where appropriate
- **Resilience4j** — retry + circuit breaker on the outbound `aviationApi` client
- **Spring `RestClient`** for HTTP
- **Actuator + Micrometer Prometheus** — health, metrics, Prometheus scrape
- **WireMock** in tests (no live upstream in CI)

### Architecture (flow)

`AirportController` → `AirportLookupService` → `AirportInformationProvider` → **`AviationApiAirportProvider`** (RestClient + **`AviationApiJsonParser`**) → optional Resilience4j → Micrometer + logs.


### Layering

| Layer | Role |
|-------|------|
| **Domain** | `Airport`, `AirportLookupPayload`, `ChartEntry`, `ChartsBundle`; port **`AirportInformationProvider`** |
| **Application** | **`AirportLookupService`** — normalize/validate ICAO, call provider, record metrics |
| **Infrastructure** | **`AviationApiAirportProvider`** — RestClient, resilience annotations, error mapping |
| **API** | **`AirportController`**, DTOs (`AirportResponse`, `ChartReferenceResponse`, `ErrorResponse`), **`GlobalExceptionHandler`** |

Swapping providers = new implementation of **`AirportInformationProvider`** + configuration, not a controller rewrite.

### Resilience behavior

- **HTTP timeouts** — `SimpleClientHttpRequestFactory` on the `RestClient` bean (`AviationClientConfiguration`).
- **Retry** — `resilience4j.retry.instances.aviationApi` for network failures and **`UpstreamTransientException`** (e.g. upstream **5xx**).
- **Circuit breaker** — same `aviationApi` instance; when open, **`findByIcaoFallback`** runs and surfaces **`UpstreamUnavailableException`** → **503**.
- **429** — mapped to **`UpstreamRateLimitedException`** → **429**, with optional **`Retry-After`**.

Retries apply to configured exceptions and network issues—not to **404** / **400** outcomes.

### Observability

- **`AirportLookupMetrics`** — Micrometer counter `aviation.airport.lookup` tagged by **`outcome`**: `success`, `not_found`, `invalid_icao`, `upstream_failure`. Counters are **pre-registered** at startup so all series exist for Prometheus/Grafana.
- In **Prometheus**, the exported name uses **`_total`** and dots become underscores: e.g. **`aviation_airport_lookup_total{outcome="success"}`**.
- **`success`** increments only when the API returns **200** with airport data; upstream **404** increments **`not_found`**.

**Actuator JSON example:**

```bash
curl -s "http://localhost:8080/actuator/metrics/aviation.airport.lookup?tag=outcome:success"
```

**Prometheus scrape (local):**

```bash
curl -s http://localhost:8080/actuator/prometheus | grep aviation_airport_lookup
```

### Metrics and Grafana (optional)

Scrape URL: `http://localhost:8080/actuator/prometheus` (adjust host/port in production).

1. **Prometheus** — add a job, e.g. `metrics_path: /actuator/prometheus`, `targets` pointing at this service.
2. **Grafana** — add Prometheus as a data source; use **Explore** with PromQL such as:
   - `aviation_airport_lookup_total{outcome="success"}`
   - `rate(aviation_airport_lookup_total{outcome="success"}[5m])`
   - `sum by (outcome) (rate(aviation_airport_lookup_total[5m]))`

### Tests

```bash
mvn test
```

**`AirportIntegrationTest`** starts **WireMock**, sets **`aviation.aviation-api.base-url`** via **`@DynamicPropertySource`**, stubs **`GET /v2/charts`** with query params **`airport`** + **`airac`**, and exercises success, upstream **404**, and invalid ICAO. No real network dependency for tests.

### Error handling

| Situation | HTTP | Response hint |
|-----------|------|----------------|
| Invalid ICAO (not 4 letters) | **400** | `error: invalid_icao` |
| Unknown airport upstream | **404** | |
| Upstream rate limit | **429** | `retryAfter` when present |
| Timeouts, repeated 5xx, circuit open | **503** | `error: upstream_unavailable` |


### Assumptions

- **ICAO-only** lookup; IATA-only search is out of scope.
- Upstream **may require** an API key and **may change** URL patterns—address via configuration.
- AviationAPI public docs may vary; the client tolerates common JSON variants and error envelopes.

### Deliverables

- Maven project with **`Dockerfile`** (build JAR in image, run on JRE).
- This README: setup first, then project internals.

### AI-assisted code

Parts of the layout, Spring configuration, and HTTP/resilience wiring were produced with AI tooling and then reviewed for compilation, tests, and Java 17 compatibility.

# AviationZone
