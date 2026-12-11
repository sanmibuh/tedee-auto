[![Latest release](https://img.shields.io/github/v/release/sanmibuh/tedee-auto?sort=semver)](https://github.com/sanmibuh/tedee-auto/releases/latest)
[![Coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fsanmibuh%2Ftedee-auto%2Fcoverage-data%2Fcoverage-badge.json)](https://sanmibuh.github.io/tedee-auto/coverage/)
[![Mutation score](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fsanmibuh%2Ftedee-auto%2Fcoverage-data%2Fmutation-badge.json)](https://sanmibuh.github.io/tedee-auto/mutation/)
[![Native image](https://github.com/sanmibuh/tedee-auto/actions/workflows/native.yml/badge.svg)](https://github.com/sanmibuh/tedee-auto/actions/workflows/native.yml)

Backend service that automates a [Tedee](https://tedee.com) smart lock — built with Spring Boot and compiled to a GraalVM native image.

## Requirements

- Java 25 (`openjdk-25.0.3+tzdata2026b`) — managed via [jenv](https://www.jenv.be), version pinned in `.java-version`
- Maven wrapper included (`./mvnw`)
- Docker (for native image build)

## Development setup

Install the required JDK, register it with jenv, and rehash:

```bash
jenv add <path-to-jdk>   # register openjdk-25.0.3+tzdata2026b
jenv rehash              # .java-version drives version selection automatically
```

If using [OpenCode](https://opencode.ai) as AI assistant, install the Java LSP for real-time diagnostics:

```bash
brew install jdtls
```

## Quick start

```bash
make build    # compile
make run      # apply pending migrations and start the application locally
make test     # run tests + coverage report
make pitest   # run mutation tests (incremental)
make execute-migration  # apply db/changelog to ./data/tedee.mv.db with the Liquibase Maven plugin (DB_DIR=<dir> to change it)
make db-drop  # delete the local development database
make create-migration  # run execute-migration, then generate a changeset from the JPA entity changes
```

Or directly with Maven:

```bash
./mvnw verify
```

## Tech stack

| Concern            | Choice                         |
|--------------------|--------------------------------|
| Runtime            | Java 25 / GraalVM Native Image |
| Framework          | Spring Boot 4.1                |
| Architecture       | Hexagonal (Ports & Adapters)   |
| Design             | DDD + CQRS                     |
| Tests              | JUnit 5 · JaCoCo · PITest      |
| Architecture tests | ArchUnit                       |
| Container registry | GitHub Container Registry      |

## CI

Every pull request (non-draft) runs:

1. Build and tests
2. JaCoCo coverage report — diff vs `main`
3. PITest mutation testing (incremental) — diff vs `main`

Results are posted as a comment on the PR. Baseline metrics are stored in the orphan branch `coverage-data`.

On merge to `main`, the updated metrics and PITest history are saved back to `coverage-data`, and the JaCoCo and PITest HTML reports are published to [GitHub Pages](https://sanmibuh.github.io/tedee-auto/) (linked from the coverage and mutation badges above).

## Incremental mutation testing

`make pitest` is the canonical local command for mutation testing and mirrors the CI incremental strategy. It:

1. fetches the orphan `coverage-data` branch,
2. restores its `pitest-history.bin` into `.pit/history-input.bin`,
3. runs `./mvnw test-compile pitest:mutationCoverage -B`, reusing that history so PITest only re-evaluates changed code,
4. leaves the fresh history in `.pit/history-output.bin` for inspection.

The history contract is identical between local and CI: the file is stored as `pitest-history.bin` on `coverage-data`, consumed as `.pit/history-input.bin` and produced as `.pit/history-output.bin`. On merge to `main`, CI copies the new `.pit/history-output.bin` back to `coverage-data:pitest-history.bin`, which becomes the baseline for the next local or CI run.

On the first run — or whenever `coverage-data` is missing, cannot be fetched, or does not yet contain a usable `pitest-history.bin` — `make pitest` prints that it is running a full baseline and evaluates every mutant. This is the deliberate, documented fallback; it is never silent.

## Deployment

The service is published as a GraalVM native image to the GitHub Container Registry: `ghcr.io/sanmibuh/tedee-auto/tedee-automation`. Browse all published versions on the [package page](https://github.com/sanmibuh/tedee-auto/pkgs/container/tedee-auto%2Ftedee-automation) and the corresponding changelogs under [Releases](https://github.com/sanmibuh/tedee-auto/releases).

The container's working directory is `/home/nonroot`, so Spring Boot automatically picks up `./config/application.yml`. Mount your config directory (read-only) at `/home/nonroot/config`, a writable directory at `/var/log/tedee` for the rolling log files, and a writable directory at `/home/nonroot/data` for the H2 database file.

The database schema is owned by Liquibase and applied by a separate, ephemeral migration image (`ghcr.io/sanmibuh/tedee-auto/tedee-automation-migrations`) that runs to completion before the application starts. The application only validates the schema and never changes it. Both images share every release tag.

### 1. Prepare the host

All examples below use `/srv/tedee-auto` as the base host path. Replace every occurrence with your own path (config file, Compose volumes and the `tail` command must all point to the same base). If you don't have root, pick a base under your home directory (e.g. `$HOME/tedee-auto`) instead.

```bash
# Creating directories under a system path such as /srv requires root; drop sudo
# if you use a user-writable base path.
sudo mkdir -p /srv/tedee-auto/config /srv/tedee-auto/logs /srv/tedee-auto/data

# The distroless image runs as the non-root user (UID/GID 65532); the log and
# data directories must be owned by it. The migration container runs as the same
# UID. chown always needs elevated privileges.
sudo chown -R 65532:65532 /srv/tedee-auto/logs /srv/tedee-auto/data
```

Then create `/srv/tedee-auto/config/application.yml` with the content from the next step (edit it with `sudo` if the directory is root-owned).

### 2. `config/application.yml`

```yaml
spring:
  web:
    # Locale for user-facing messages and notifications (e.g. en, es).
    locale: en

logging:
  file:
    name: /var/log/tedee/tedee-automation.log
  logback:
    rollingpolicy:
      file-name-pattern: /var/log/tedee/tedee-automation-%d{yyyy-MM-dd}.%i.log.gz
      max-file-size: 10MB
      max-history: 30
      total-size-cap: 500MB
      clean-history-on-start: true

sanmibuh:
  # Human-friendly timezone for scheduler cron expressions and log timestamps.
  # The JVM stays in UTC internally; use a region id so DST is handled automatically.
  timezone: Europe/Madrid
  server:
    # Public address at which the Tedee Bridge can reach this service.
    public-url: http://<host-lan-ip>:8080
  telegram:
    bot-token: <telegram-bot-token>
    # Operational notifications are always sent to this chat.
    chat-id: <telegram-chat-id>
    # Authorized administrator chat for inbound bot commands and operational alerts.
    admin-chat-id: <telegram-admin-chat-id>
  rest:
    tedee:
      base-url: http://<tedee-bridge-ip>/v1.0
      api-key: <your-api-key>
      callback-secret: <tedee-callback-secret>
```

#### Configuration reference

All properties can be set in `config/application.yml` or overridden through environment variables (either via the short aliases configured in `src/main/resources/application.yml` or via standard Spring Boot relaxed binding).

**Required properties** (validated at startup; the application refuses to start if any is missing or blank):

| Property | Environment variable | Description |
|----------|----------------------|-------------|
| `sanmibuh.server.public-url` | `PUBLIC_URL` | Base URL at which the Tedee Bridge can reach this service to deliver webhook callbacks (e.g. `http://192.168.1.20:8080`). |
| `sanmibuh.telegram.bot-token` | `TELEGRAM_BOT_TOKEN` | Telegram Bot API authentication token. |
| `sanmibuh.telegram.chat-id` | `TELEGRAM_CHAT_ID` | Destination chat ID for lock status, settings, battery, and scheduled summary notifications. |
| `sanmibuh.telegram.admin-chat-id` | `TELEGRAM_ADMIN_CHAT_ID` | Authorized administrator chat ID for inbound bot commands (`/schedule`, etc.), prolonged device-disconnection alerts, and forwarded `WARN`/`ERROR` log alerts. |
| `sanmibuh.rest.tedee.base-url` | `TEDEE_BASE_URL` (or `TEDEE_HOST`) | Complete Tedee Bridge API base URL (e.g. `http://192.168.1.10/v1.0`), supporting HTTPS and reverse-proxy paths. Alternatively, set `TEDEE_HOST` to target `http://<TEDEE_HOST>/v1.0`. |
| `sanmibuh.rest.tedee.api-key` | `TEDEE_API_KEY` | Tedee Bridge local API key used to generate encrypted `api_token` headers. |
| `sanmibuh.rest.tedee.callback-secret` | `TEDEE_CALLBACK_SECRET` | Shared secret verified against incoming Tedee Bridge webhook callbacks. |

**Optional properties** (pre-configured with sensible defaults in `src/main/resources/application.yml` and `@ConfigurationProperties` bindings):

| Property | Environment variable | Default | Description |
|----------|----------------------|---------|-------------|
| `spring.application.name` | `SPRING_APPLICATION_NAME` | `tedee-automation` | Application name included in structured logs and Spring Boot metadata. |
| `spring.web.locale` | `SPRING_WEB_LOCALE` | `en` | IETF language tag for localized notifications, bot prompts, and error messages (`en` and `es` catalogs included). |
| `sanmibuh.timezone` | `SANMIBUH_TIMEZONE` | `UTC` | Timezone ID used to evaluate lock and summary cron expressions and format log timestamps while keeping the JVM in UTC. |
| `spring.datasource.url` | `DB_PATH` (or `SPRING_DATASOURCE_URL`) | `jdbc:h2:file:/home/nonroot/data/tedee` | H2 file database JDBC URL. `DB_PATH` overrides the file path without the `.mv.db` suffix (default `/home/nonroot/data/tedee`). |
| `sanmibuh.telegram.base-url` | `TELEGRAM_BASE_URL` | `https://api.telegram.org` | Telegram Bot API base URL. |
| `sanmibuh.bot.telegram.poll-delay` | `TELEGRAM_POLL_DELAY` | `2000` | Delay in milliseconds between Telegram `getUpdates` long-polling cycles. |
| `sanmibuh.bot.telegram.retry.max-retries` | `SANMIBUH_BOT_TELEGRAM_RETRY_MAXRETRIES` | `2` | Maximum retry attempts after an initial transient Telegram Bot API failure. |
| `sanmibuh.bot.telegram.retry.initial-interval` | `SANMIBUH_BOT_TELEGRAM_RETRY_INITIALINTERVAL` | `500` | Initial backoff interval in milliseconds for Telegram Bot API retries. |
| `sanmibuh.bot.telegram.retry.multiplier` | `SANMIBUH_BOT_TELEGRAM_RETRY_MULTIPLIER` | `2.0` | Exponential backoff multiplier (`>= 1.0`) for Telegram Bot API retries. |
| `sanmibuh.bot.telegram.retry.max-interval` | `SANMIBUH_BOT_TELEGRAM_RETRY_MAXINTERVAL` | `5000` | Maximum backoff interval in milliseconds for Telegram Bot API retries. |
| `sanmibuh.notification.summary.cron` | `NOTIFICATION_SUMMARY_CRON` | `""` *(disabled)* | Spring 6-field cron expression (evaluated in `sanmibuh.timezone`) for sending a combined Bridge and lock status summary to `chat-id`. Disabled when blank. |
| `sanmibuh.notification.disconnection.threshold` | `SANMIBUH_NOTIFICATION_DISCONNECTION_THRESHOLD` | `5m` | Duration a Bridge or lock must remain disconnected before sending an escalation alert to `admin-chat-id`. |
| `sanmibuh.notification.telegram.retry.max-retries` | `SANMIBUH_NOTIFICATION_TELEGRAM_RETRY_MAXRETRIES` | `2` | Maximum retry attempts after an initial transient Telegram notification failure. |
| `sanmibuh.notification.telegram.retry.initial-interval` | `SANMIBUH_NOTIFICATION_TELEGRAM_RETRY_INITIALINTERVAL` | `500` | Initial backoff interval in milliseconds for Telegram notification retries. |
| `sanmibuh.notification.telegram.retry.multiplier` | `SANMIBUH_NOTIFICATION_TELEGRAM_RETRY_MULTIPLIER` | `2.0` | Exponential backoff multiplier (`>= 1.0`) for Telegram notification retries. |
| `sanmibuh.notification.telegram.retry.max-interval` | `SANMIBUH_NOTIFICATION_TELEGRAM_RETRY_MAXINTERVAL` | `5000` | Maximum backoff interval in milliseconds for Telegram notification retries. |
| `sanmibuh.logging.telegram.min-level` | `TELEGRAM_LOG_MIN_LEVEL` | `WARN` | Minimum log level forwarded to `admin-chat-id`. |
| `sanmibuh.logging.telegram.cooldown` | `TELEGRAM_LOG_COOLDOWN` | `60s` | Cooldown window for deduplicating identical log alerts sent to `admin-chat-id`. |
| `sanmibuh.rest.tedee.retry.max-retries` | `SANMIBUH_REST_TEDEE_RETRY_MAXRETRIES` | `3` | Maximum retry attempts after an initial transient Tedee Bridge API failure. |
| `sanmibuh.rest.tedee.retry.initial-interval` | `SANMIBUH_REST_TEDEE_RETRY_INITIALINTERVAL` | `500` | Initial backoff interval in milliseconds for Tedee Bridge API retries. |
| `sanmibuh.rest.tedee.retry.multiplier` | `SANMIBUH_REST_TEDEE_RETRY_MULTIPLIER` | `2.0` | Exponential backoff multiplier (`>= 1.0`) for Tedee Bridge API retries. |
| `sanmibuh.rest.tedee.retry.max-interval` | `SANMIBUH_REST_TEDEE_RETRY_MAXINTERVAL` | `5000` | Maximum backoff interval in milliseconds for Tedee Bridge API retries. |

### 3. `docker-compose.yml`

```yaml
services:
  tedee-migrations:
    image: ghcr.io/sanmibuh/tedee-auto/tedee-automation-migrations:${TEDEE_VERSION:-latest}
    container_name: tedee-migrations
    restart: "no"
    volumes:
      - /srv/tedee-auto/data:/home/nonroot/data

  tedee-automation:
    image: ghcr.io/sanmibuh/tedee-auto/tedee-automation:${TEDEE_VERSION:-latest}
    container_name: tedee-automation
    restart: unless-stopped
    depends_on:
      tedee-migrations:
        condition: service_completed_successfully
    volumes:
      - /srv/tedee-auto/config:/home/nonroot/config:ro
      - /srv/tedee-auto/logs:/var/log/tedee
      - /srv/tedee-auto/data:/home/nonroot/data
    logging:
      driver: json-file
      options:
        max-size: "10m"
        max-file: "3"
```

> Both images share the `TEDEE_VERSION` variable so they always use the same tag. It defaults to `latest`; for reproducible deployments pin a specific version (e.g. `TEDEE_VERSION=0.1.1`) in the shell or in a `.env` file next to the Compose file. Available tags are listed on the [package page](https://github.com/sanmibuh/tedee-auto/pkgs/container/tedee-auto%2Ftedee-automation) and [releases](https://github.com/sanmibuh/tedee-auto/releases).

### 4. Run

```bash
docker compose up -d
```

Follow the logs (each command runs in the foreground, so use a separate terminal for each):

```bash
docker compose logs -f                               # container stdout
tail -f /srv/tedee-auto/logs/tedee-automation.log    # rolling file log
```

### 5. Health checks and monitoring probes

Spring Boot Actuator exposes liveness and readiness health groups on the application port (`8080` inside the container):

| Endpoint | Included indicators | Purpose |
|----------|---------------------|---------|
| `GET /actuator/health/liveness` | `livenessState` | Process liveness only, independent of external dependencies. Remains `200 UP` during Tedee Bridge or Telegram outages so orchestrators do not restart a healthy process. |
| `GET /actuator/health/readiness` | `readinessState`, `db`, `tedeeBridge`, `telegram` | Full dependency readiness. Returns `200 UP` when all dependencies are reachable and healthy (including the Bridge reporting `isConnected: 1`), or `503` with `OUT_OF_SERVICE` for transient failures / disconnected Bridge and `DOWN` for permanent failures (such as invalid credentials). |
| `GET /actuator/health` | All registered indicators | Aggregate health summary across all Spring Boot indicators (including `diskSpace` and `ping`). |

Because the runtime container uses a minimal distroless image without `curl` or `wget`, configure HTTP probes from the host, a monitoring tool (such as Uptime Kuma or Prometheus Blackbox Exporter), or your orchestrator rather than an in-container shell `HEALTHCHECK`:

```bash
# Liveness probe (process health; safe for automated restarts)
curl -fsS http://<host-lan-ip>:8080/actuator/health/liveness

# Readiness probe (dependency health; recommended for alerting/monitoring)
curl -fsS http://<host-lan-ip>:8080/actuator/health/readiness
```

### 6. Integration metrics and suggested alerts

Spring Boot Actuator exposes integration reliability counters under `/actuator/metrics`. Every outbound Tedee Bridge and Telegram call is instrumented with five counters:

| Metric | Description |
|--------|-------------|
| `sanmibuh.integration.attempts` | Total outbound HTTP execution attempts (initial call plus any retries). |
| `sanmibuh.integration.retries` | Number of retry executions triggered after a transient failure. |
| `sanmibuh.integration.success` | Number of attempts that completed successfully. |
| `sanmibuh.integration.failures.transient` | Number of attempts that failed with a transient error (`TransientIntegrationException`, such as network timeouts, HTTP 429/502/503/504, or Tedee Bridge BLE busy/disconnected states). |
| `sanmibuh.integration.failures.permanent` | Number of attempts that failed with a non-retryable error (such as invalid credentials, bad requests, or unknown lock IDs). |

All five counters use bounded tags (`integration` and `operation` only; secrets, URLs, device identifiers, and message bodies are never included):

| `integration` tag | `operation` tag values |
|-------------------|------------------------|
| `tedee` | `lock`, `get`, `findAll`, `getDetails`, `getCallbacks`, `createCallback` |
| `telegram` | `notify`, `getUpdates`, `sendMessage`, `answerCallbackQuery`, `setMyCommands`, `getMe` |

Query a metric and filter by tag through the Actuator endpoint:

```bash
# List all registered metrics
curl -fsS http://<host-lan-ip>:8080/actuator/metrics

# Inspect Tedee lock attempts
curl -fsS "http://<host-lan-ip>:8080/actuator/metrics/sanmibuh.integration.attempts?tag=integration:tedee&tag=operation:lock"
```

Suggested operational alerts:

- **Permanent integration failure (`sanmibuh.integration.failures.permanent` increase > 0):** Alert immediately. Indicates a configuration or authentication problem (e.g. invalid `TEDEE_API_KEY`, invalid `TELEGRAM_BOT_TOKEN`, or an unknown lock ID) that retries will not resolve.
- **Sustained transient failures (`sanmibuh.integration.failures.transient` increasing without matching `sanmibuh.integration.success`):** Warn when transient failures persist across multiple polling/retry cycles, indicating a prolonged Tedee Bridge, BLE, or Telegram outage.
- **Elevated retry ratio (`sanmibuh.integration.retries` / `sanmibuh.integration.attempts`):** Warn when a high fraction of attempts require retries, signaling degraded local network or Bridge BLE link quality even if calls eventually succeed.

## Architecture

See [ARCHITECTURE.md](ARCHITECTURE.md) for module design, data flow and key decisions.

## License

[MIT](LICENSE)
