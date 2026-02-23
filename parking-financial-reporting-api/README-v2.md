# Parking Financial Reporting

> **Java 21 · Spring Boot 3.5.x · Gradle 8.x (Version Catalogs) · AWS S3/SQS (SDK v2 + Transfer Manager) · Snowflake JDBC · Spring Batch 5 · PostgreSQL · Micrometer/Actuator · OpenAPI 3**

Production‑grade, multi‑tenant **Financial Reporting** platform for US parking operations. The API accepts report requests, the Worker streams historical data from **Snowflake** to **CSV (optionally GZIP)**, uploads to **Amazon S3** with **SSE‑KMS**, and returns a **presigned URL**.

---

## Table of Contents

- [Parking Financial Reporting](#parking-financial-reporting)
  - [Table of Contents](#table-of-contents)
  - [Architecture Overview](#architecture-overview)
  - [Repository Layout](#repository-layout)
  - [Data Flow](#data-flow)
    - [End‑to‑End](#endtoend)
    - [Chunking \& Checkpoints (large ranges)](#chunking--checkpoints-large-ranges)
  - [Domain \& Tables](#domain--tables)
    - [PostgreSQL (managed via Flyway)](#postgresql-managed-via-flyway)
    - [Snowflake](#snowflake)
  - [API Surface](#api-surface)
    - [POST /v1/reports](#post-v1reports)
    - [GET /v1/reports/{jobId}](#get-v1reportsjobid)
    - [Webhook](#webhook)
  - [Worker Pipeline](#worker-pipeline)
  - [Security](#security)
  - [Configuration](#configuration)
  - [Local Development](#local-development)
    - [With Docker Compose](#with-docker-compose)
    - [Quick Smoke](#quick-smoke)
  - [Build \& Run](#build--run)
  - [Observability](#observability)
  - [Failure Handling](#failure-handling)
  - [Infrastructure as Code](#infrastructure-as-code)
  - [Testing Strategy](#testing-strategy)
  - [Roadmap](#roadmap)
  - [License](#license)
  - [Contact](#contact)

---

## Architecture Overview

```mermaid
flowchart LR
  subgraph Client
    OPR[Operator Portal / Client]
  end

  subgraph API[Reporting API]
    RC[POST /v1/reports]
    RS[GET /v1/reports/{id}]
    WEB[Webhook Mgmt]
  end

  SQS[(SQS reporting-jobs.fifo)]
  subgraph WRK[Reporting Worker]
    JL[JobMessageListener]
    EX[ReportExportJob]
    SF[SnowflakeReader]
    CSV[CsvWriter + Masking]
    S3U[S3MultipartUploader]
  end

  S3[(S3 Bucket\nSSE-KMS)]
  PG[(PostgreSQL\nreport_job + checkpoint + webhook)]
  SNF[(Snowflake\nANALYTICS.TRANSACTIONS_VIEW)]

  OPR --> RC --> PG
  RC --> SQS
  RS --> PG
  JL --> PG
  JL --> EX
  EX --> SF --> SNF
  EX --> CSV --> S3U --> S3
  EX --> PG
```

**Async by design:** API enqueues jobs; Worker scales horizontally to process jobs.

---

## Repository Layout

```
parking-financial-reporting-api/
├─ settings.gradle
├─ build.gradle (root; Version Catalogs; no io.spring.dependency-management)
├─ gradle/libs.versions.toml
├─ modules/
│  ├─ reporting-api/
│  │  ├─ src/main/java/com/.../reporting/api/
│  │  │  ├─ ReportingApiApplication.java (@SpringBootApplication)
│  │  │  ├─ controller/ ReportJobController, WebhookController, AppApi
│  │  │  ├─ service/ IdempotencyService, PresignedUrlService, ReportJobService, JobEnqueuePublisher
│  │  │  ├─ config/ SecurityConfig, OpenApiConfig, JacksonConfig, AwsConfig, PersistenceConfig
│  │  │  ├─ dto/ ReportCreateRequest, ReportJobResponse, ProblemJson
│  │  │  ├─ model/ ReportJob, ReportStatus
│  │  │  └─ repository/ ReportJobRepository, WebhookRepository
│  │  └─ resources/application.yml
│  └─ reporting-worker/
│     ├─ src/main/java/com/.../reporting/worker/
│     │  ├─ AppWorker.java (@SpringBootApplication + @EnableScheduling)
│     │  ├─ config/ AwsConfig, SnowflakeConfig, BatchConfig, MetricsConfig
│     │  ├─ messaging/ JobMessage, JobMessageListener
│     │  ├─ job/ ReportExportJob
│     │  ├─ repository/ ReportJobRepository (worker)
│     │  ├─ service/ JobStatusUpdater, CompletionNotifier, CheckpointService,
│     │  │            CompressionService, MaskingPolicyService, QueryBuilderService
│     │  ├─ io/ CsvWriter, CsvEscaper, ProgressListener
│     │  ├─ s3/ S3MultipartUploader
│     │  ├─ snowflake/ SnowflakeReader
│     │  ├─ time/ TimeWindowPartitioner
│     │  └─ crypto/ Sha256Checksum
│     └─ resources/application.yml
└─ infra/ (Terraform modules: s3, sqs, iam, cloudfront*)
```

* CloudFront is optional; presigned S3 URLs are the default.

---

## Data Flow

### End‑to‑End

1. **Create Report** – API validates request, saves job as **QUEUED**, publishes SQS message (`MessageGroupId=tenantId`, `MessageDeduplicationId=jobId`).
2. **Pick Up** – Worker receives message, marks job **RUNNING** (idempotent transition).
3. **Export** – Worker streams Snowflake rows → CSV (RFC‑4180, optional GZIP), computes SHA‑256.
4. **Upload** – Multipart upload to S3 (SSE‑KMS). Store `s3_key`, `etag`, `size`, `checksum`, `rows`.
5. **Complete** – Job marked **COMPLETED**. API returns a **presigned URL**.
6. **Webhook (optional)** – Signed callback `report.completed` to tenant URL.

### Chunking & Checkpoints (large ranges)

* Split `[from,to)` into **daily slices**; after each slice/flush, save **checkpoint** (`last_offset_ts`, `last_row_num`).
* If a retry occurs, resume from the last saved slice.

---

## Domain & Tables

### PostgreSQL (managed via Flyway)

* `report_job(tenant_id, job_id, status, type, from, to, format, compression, s3_key, etag, size, checksum, rows, error*)`
* `report_job_checkpoint(tenant_id, job_id, last_offset_ts, last_row_num, cancel_requested)`
* `report_webhook(tenant_id, url, secret, active, last_test_*)`

> Status is a **string** (no DB enum). Transitions enforced in code.

### Snowflake

* `ANALYTICS.PUBLIC.TRANSACTIONS_VIEW` – canonical view consumed by the worker.

---

## API Surface

### POST /v1/reports

**Headers:** `Authorization: Bearer <jwt>`, `X‑Tenant‑Id`, `Idempotency‑Key` (optional, recommended)

**Body**

```json
{
  "reportType": "transactions",
  "from": "2025-10-01T00:00:00Z",
  "to":   "2025-10-31T23:59:59Z",
  "format": "CSV",
  "compression": "NONE"  // or "GZIP"
}
```

**201 Response**: `{ "jobId": "01J...", "status": "QUEUED" }`

### GET /v1/reports/{jobId}

* While running: `{ jobId, status, createdAt, updatedAt }`
* When done: `{ jobId, status: "COMPLETED", checksumSha256, rows, sizeBytes, downloadUrl }`

### Webhook

* Event: `report.completed` or `report.failed`.
* Security: `X-Signature: sha256=<hmac>` over raw body using tenant secret.

---

## Worker Pipeline

```mermaid
sequenceDiagram
  participant L as JobMessageListener
  participant U as JobStatusUpdater
  participant R as SnowflakeReader
  participant W as CsvWriter
  participant S as S3MultipartUploader
  participant P as Postgres

  L->>U: mark RUNNING
  L->>R: stream query (prepared, fetchSize)
  R-->>W: ResultSet rows
  W-->>S: write tmp.csv[.gz] (SHA-256 on-the-fly)
  S-->>P: update job COMPLETED (s3 key, etag, size, checksum, rows)
```

**Key classes**

* `SnowflakeReader` – prepared statement, fetch size, query timeout.
* `CsvWriter` – RFC‑4180, BOM option, buffered, gzip, progress callbacks.
* `MaskingPolicyService` – email/phone/last4/SHA‑256 strategies per column.
* `S3MultipartUploader` – Transfer Manager, KMS, tags, metadata, ACL (bucket-owner-full-control for cross‑account).
* `Sha256Checksum` – streaming digest wrapper.
* `TimeWindowPartitioner` – fixed/day boundaries.

---

## Security

* **AuthN/AuthZ:** OAuth2/JWT (scopes like `reports:create`, `reports:read`).
* **Tenant isolation:** header or JWT claim; enforced in DB and S3 key prefix.
* **Transport:** HTTPS; verify JWT; webhook signed with HMAC.
* **Data at rest:** S3 **SSE‑KMS**; Snowflake role grants (read‑only).
* **PII:** `MaskingPolicyService` + exclude rules per tenant.

---

## Configuration

Common properties (env or `application.yml`):

**API**

```
server.port=8080
aws.region=us-east-1
aws.s3.bucket=parking-reports
aws.sqs.queue-url=https://sqs.../reporting-jobs.fifo
presign.ttl-seconds=900
export.max-range-days=31
spring.security.oauth2.resourceserver.jwt.issuer-uri=https://.../issuer
spring.datasource.url=jdbc:postgresql://db:5432/reporting
spring.datasource.username=reporting
spring.datasource.password=reporting
```

**Worker**

```
aws.region=us-east-1
aws.s3.bucket=parking-reports
aws.s3.endpoint= (LocalStack only)
aws.sqs.queue-url=...
sqs.visibility-timeout-seconds=600
sqs.extend-every-seconds=240
snowflake.url=jdbc:snowflake://<acct>.snowflakecomputing.com
snowflake.user=REPORT_ROBOT
snowflake.password=...
snowflake.role=REPORTING_ROLE
snowflake.warehouse=WH_REPORTING_XS
snowflake.database=ANALYTICS
snowflake.schema=PUBLIC
export.base-prefix=reports
export.buffer-size=65536
masking.default=NONE
masking.columns.email=EMAIL_PARTIAL
```

---

## Local Development

### With Docker Compose

```bash
# Build app jars
./gradlew :modules:reporting-api:bootJar :modules:reporting-worker:bootJar

# Start dependencies + services
docker compose up -d

# LocalStack init creates: s3://parking-reports and reporting-jobs.fifo
# API -> http://localhost:8080
```

Files provided:

* `docker-compose.yml` – LocalStack (S3,SQS) + Postgres + API + Worker
* `localstack-init.sh` – creates bucket and FIFO queue

### Quick Smoke

```bash
curl -X POST http://localhost:8080/v1/reports \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: t_demo' \
  -d '{"reportType":"transactions","from":"2025-10-01T00:00:00Z","to":"2025-10-31T23:59:59Z","format":"CSV","compression":"NONE"}'

# then poll GET /v1/reports/{jobId}
```

---

## Build & Run

```bash
# Build all modules
./gradlew clean build

# Run API only (dev)
./gradlew :modules:reporting-api:bootRun --args='--spring.profiles.active=dev'

# Run Worker only (dev)
./gradlew :modules:reporting-worker:bootRun --args='--spring.profiles.active=dev'
```

---

## Observability

* **Actuator**: `/actuator/health`, `/actuator/info`, `/actuator/metrics`.
* **Metrics**: `job.create.count`, `job.status.*`, `export.duration`, `csv.rows`, `s3.upload.bytes`, `sqs.*`.
* **Logs**: JSON with MDC (`tenantId`, `jobId`, `messageId`). No secrets.
* **Tracing**: OpenTelemetry spans around Snowflake query, CSV write, S3 upload, DB update; propagate context via SQS attributes.

---

## Failure Handling

* **Idempotency**: API unique `(tenant_id,idempotency_key)`; replays return same jobId.
* **SQS retries**: visibility timeout + reprocessing; **DLQ** after `maxReceiveCount`.
* **Checkpoints**: resume from last slice (`report_job_checkpoint`).
* **Cancellation**: set `cancel_requested=true`; worker stops after current slice.
* **Error policy**: mark **FAILED** with `error_code` + `error_detail`; message redriven or routed to DLQ.

---

## Infrastructure as Code

Terraform modules under `infra/`:

* **s3** – bucket (SSE-KMS, versioning, lifecycle, SSL-only)
* **sqs** – FIFO + DLQ, redrive, long-poll, SSE
* **iam** – API & Worker roles/policies (least privilege)
* **cloudfront** (optional) – OAC distribution if CDN is desired

Example env at `envs/dev` wires modules together and outputs bucket/queue/role ARNs.

---

## Testing Strategy

* **Unit**: DTO validation, masking, CSV escaping, checksum, query builder.
* **Integration**: LocalStack S3/SQS + Postgres via Testcontainers; worker happy-path and failure-path.
* **Contract**: OpenAPI schema validation; signed webhook payload tests.
* **Performance**: large-range exports with sample Snowflake data; measure `export.duration` & S3 throughput.

---

## Roadmap

* Parquet export option; parallel slice processing with merge.
* Throttle & fair scheduling per tenant; admin UI for profiles/masking.
* Rotate KMS & webhook secrets automatically; presign via CloudFront (optional).

---

## License

This project is licensed under the [MIT License](LICENSE).

---

## Contact

**Dimitry Ivaniuta** — [dzmitry.ivaniuta.services@gmail.com](mailto:xrs.services@gmail.com) — [GitHub](https://github.com/)
