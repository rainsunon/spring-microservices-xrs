# Parking Financial Reporting

> **Java 21 • Spring Boot 3.5.x • Gradle 8.x (Version Catalogs) • AWS S3/SQS • Snowflake • Spring Batch 5 • Micrometer/Actuator**

A production‑grade, multi‑tenant **Financial Reporting** system for US parking operations. The platform exposes an **asynchronous API** to request reports, processes historical transactions from **Snowflake**, generates **CSV (optionally GZIP)**, stores results in **Amazon S3**, and returns a **short‑lived presigned URL** for secure download. Work is fan‑out via **SQS** and executed by a horizontally scalable **Worker** service.

---

## Table of Contents

- [Parking Financial Reporting](#parking-financial-reporting)
  - [Table of Contents](#table-of-contents)
  - [Architecture Overview](#architecture-overview)
  - [Modules \& Repository Layout](#modules--repository-layout)
  - [Key Features](#key-features)
  - [API Contracts](#api-contracts)
    - [Create report](#create-report)
    - [Get job status \& download link](#get-job-status--download-link)
    - [List jobs](#list-jobs)
    - [Webhook (optional)](#webhook-optional)
  - [Data Model (Job State)](#data-model-job-state)
  - [Security Model](#security-model)
  - [Local Development](#local-development)
    - [Prerequisites](#prerequisites)
    - [Quick start](#quick-start)
    - [Local AWS via LocalStack](#local-aws-via-localstack)
  - [Configuration](#configuration)
    - [API (reporting-api)](#api-reporting-api)
    - [Worker (reporting-worker)](#worker-reporting-worker)
  - [Build \& Run](#build--run)
    - [Build all modules](#build-all-modules)
    - [Run API \& Worker](#run-api--worker)
    - [Packaging](#packaging)
  - [Observability](#observability)
  - [Operational Playbook](#operational-playbook)
    - [Failure \& retries](#failure--retries)
    - [Scaling](#scaling)
    - [Cost controls](#cost-controls)
  - [Testing Strategy](#testing-strategy)
  - [Roadmap](#roadmap)
  - [License](#license)
  - [Contact](#contact)

---

## Architecture Overview

```
Client (Operator) ──► Reporting API (POST /v1/reports)
                         │  creates job (QUEUED), idempotent
                         └─► SQS (reporting-jobs [.fifo])
                                  │
                                  ▼
                          Reporting Worker (Spring Batch)
                           ├─► Snowflake: stream historical data
                           ├─► CSV/GZIP export + SHA-256
                           ├─► S3 multipart upload (SSE‑KMS)
                           └─► Update job: COMPLETED / FAILED

Client (Operator) ──► GET /v1/reports/{jobId} ─► presigned S3 URL
(Optional) Webhook: report.completed / report.failed (HMAC‑SHA256)
```

**Async** decouples UI from heavy exports. **FIFO** queue guarantees per‑tenant ordering with `MessageGroupId=tenantId` and idempotent `MessageDeduplicationId=jobId`.

---

## Modules & Repository Layout

```
parking-financial-reporting-api/
├─ settings.gradle
├─ build.gradle (root, version catalogs)
├─ gradle/libs.versions.toml (no io.spring.dependency-management)
├─ modules/
│  ├─ reporting-api/                      # public API service
│  │  ├─ src/main/java/com/.../reporting/api/
│  │  │  ├─ ReportingApiApplication.java  # @SpringBootApplication
│  │  │  ├─ controller/ (ReportJobController, WebhookController, AppApi)
│  │  │  ├─ service/ (ReportJobService, IdempotencyService, PresignedUrlService, JobEnqueuePublisher ...)
│  │  │  ├─ config/ (SecurityConfig, OpenApiConfig, JacksonConfig, AwsConfig, PersistenceConfig)
│  │  │  ├─ dto/ (ReportCreateRequest, ReportJobResponse, ProblemJson)
│  │  │  ├─ model/ (ReportJob, ReportStatus)
│  │  │  └─ repository/ (ReportJobRepository, WebhookRepository)
│  │  └─ resources/application.yml
│  └─ reporting-worker/                   # batch worker
│     ├─ src/main/java/com/.../reporting/worker/
│     │  ├─ AppWorker.java                # @SpringBootApplication + @EnableScheduling
│     │  ├─ config/ (AwsConfig, SnowflakeConfig, BatchConfig, MetricsConfig)
│     │  ├─ job/ (ReportExportJob)
│     │  ├─ messaging/ (JobMessage, JobMessageListener)
│     │  ├─ repository/ (ReportJobRepository)
│     │  ├─ service/ (JobStatusUpdater, CompletionNotifier, CheckpointService,
│     │  │             CompressionService, MaskingPolicyService, QueryBuilderService)
│     │  ├─ io/ (CsvWriter, CsvEscaper, ProgressListener)
│     │  ├─ s3/ (S3MultipartUploader)
│     │  ├─ snowflake/ (SnowflakeReader)
│     │  ├─ time/ (TimeWindowPartitioner)
│     │  └─ crypto/ (Sha256Checksum)
│     └─ resources/application.yml
└─ .github/workflows/ (ci.yml)
```

---

## Key Features

* **Asynchronous report generation** via SQS; API stays responsive.
* **Idempotent** job creation using `Idempotency-Key` header and DB unique constraint on `(tenant_id, idempotency_key)`.
* **Streaming export** from Snowflake (no large in‑memory buffers).
* **CSV (RFC‑4180) with optional GZIP**, deterministic **SHA‑256** checksum.
* **S3 storage** using Transfer Manager (multipart), **SSE‑KMS**, and lifecycle policies.
* **Short‑lived presigned URLs** for secure download.
* **Webhook callbacks** with **HMAC‑SHA256** signatures.
* **Tenant isolation** at all layers (auth, data access, S3 key prefixing, queue partitioning).
* **Masking policies** for PII columns (email partial, phone partial, last4, SHA‑256 hash).
* **Checkpoints & cancellation** for long exports.
* **Observability**: Micrometer metrics, health/info endpoints, structured logs.

---

## API Contracts

### Create report

`POST /v1/reports`

Request body:

```json
{
  "reportType": "transactions",
  "from": "2025-10-01T00:00:00Z",
  "to":   "2025-10-31T23:59:59Z",
  "format": "CSV",
  "compression": "NONE"   // or "GZIP"
}
```

Headers:

* `Authorization: Bearer <jwt>`
* `X-Tenant-Id: <tenant>` (or tenant in JWT claim)
* `Idempotency-Key: <token>` (recommended)

Response (201):

```json
{ "jobId": "01J0...", "status": "QUEUED" }
```

### Get job status & download link

`GET /v1/reports/{jobId}`

* `RUNNING` example:

```json
{ "jobId":"01J0...", "status":"RUNNING", "createdAt":"...", "updatedAt":"..." }
```

* `COMPLETED` example:

```json
{
  "jobId":"01J0...",
  "status":"COMPLETED",
  "checksumSha256":"...",
  "rows":123456,
  "sizeBytes":9876543,
  "downloadUrl":"https://s3... (presigned, short TTL)"
}
```

### List jobs

`GET /v1/reports?status=&type=&from=&to=&page=&size=` → returns page of jobs (no presigned URLs in lists).

### Webhook (optional)

* Event: `report.completed` or `report.failed`
* Header: `X-Signature: sha256=<hex>` (HMAC over raw JSON body)

---

## Data Model (Job State)

Table `report_job` (simplified):

```
job_id PK, tenant_id, status(QUEUED/RUNNING/COMPLETED/FAILED/CANCELLED),
created_at, started_at, finished_at, updated_at,
s3_key, s3_etag, s3_size_bytes, checksum_sha256, rows_exported,
error_code, error_detail,
idempotency_key UNIQUE (tenant_id, idempotency_key)
```

State transitions (guarded):

```
QUEUED  -> RUNNING | CANCELLED
RUNNING -> COMPLETED | FAILED | CANCELLED
(COMPLETED/FAILED/CANCELLED are terminal)
```

---

## Security Model

* **Auth:** OAuth2/JWT; audience + scopes (e.g., `reports:read`, `reports:create`).
* **Tenant:** extracted from JWT or `X-Tenant-Id`, enforced at DB and S3 key level.
* **Transport:** HTTPS only; presigned S3 URLs with short TTL and narrow permissions.
* **At rest:** S3 **SSE‑KMS**; Snowflake least-privilege role/warehouse.
* **PII:** column masking policies; optional hashing; access logs and audit IDs.

---

## Local Development

### Prerequisites

* **Java 21**, **Gradle 8.x**
* **Docker** (for LocalStack + Postgres if used for job metadata)
* **Snowflake** test account (or mock via integration tests)

### Quick start

```bash
# 1) Build all
./gradlew clean build

# 2) Run API (dev profile)
./gradlew :modules:reporting-api:bootRun --args='--spring.profiles.active=dev'

# 3) Run Worker (dev profile)
./gradlew :modules:reporting-worker:bootRun --args='--spring.profiles.active=dev'
```

### Local AWS via LocalStack

* Set `aws.s3.endpoint=http://localhost:4566` and same for SQS.
* Provide `AWS_ACCESS_KEY_ID=test`, `AWS_SECRET_ACCESS_KEY=test`.
* Create bucket and queue:

```bash
awslocal s3 mb s3://parking-reports
awslocal sqs create-queue --queue-name reporting-jobs.fifo --attributes FifoQueue=true,ContentBasedDeduplication=false
```

---

## Configuration

> All settings can be supplied via `application.yml`, env vars, or CLI.

### API (reporting-api)

| Property                                               | Example                              | Notes            |
| ------------------------------------------------------ | ------------------------------------ | ---------------- |
| `server.port`                                          | `8080`                               | —                |
| `aws.region`                                           | `us-east-1`                          | matches S3/SQS   |
| `aws.s3.bucket`                                        | `parking-reports`                    | target bucket    |
| `aws.sqs.queueUrl`                                     | `https://sqs.../reporting-jobs.fifo` | FIFO recommended |
| `presign.ttl-seconds`                                  | `900`                                | 15 minutes       |
| `export.maxRangeDays`                                  | `31`                                 | API guardrail    |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `https://.../issuer`                 | JWT auth         |

### Worker (reporting-worker)

| Property                       | Example                                          | Notes                        |
| ------------------------------ | ------------------------------------------------ | ---------------------------- |
| `aws.region`                   | `us-east-1`                                      | —                            |
| `aws.s3.endpoint`              | `http://localhost:4566`                          | LocalStack only              |
| `aws.s3.bucket`                | `parking-reports`                                | —                            |
| `aws.sqs.queueUrl`             | `.../reporting-jobs.fifo`                        | —                            |
| `sqs.visibilityTimeoutSeconds` | `600`                                            | extended while job runs      |
| `sqs.extendEverySeconds`       | `240`                                            | visibility extension cadence |
| `snowflake.url`                | `jdbc:snowflake://<acct>.snowflakecomputing.com` | —                            |
| `snowflake.user`               | `REPORT_ROBOT`                                   | read-only user               |
| `snowflake.password`           | `...`                                            | secret                       |
| `snowflake.role`               | `REPORTING_ROLE`                                 | minimal grants               |
| `snowflake.warehouse`          | `WH_XS`                                          | cost control                 |
| `snowflake.database`           | `ANALYTICS`                                      | —                            |
| `snowflake.schema`             | `PUBLIC`                                         | —                            |
| `export.basePrefix`            | `reports`                                        | S3 key prefix                |
| `export.bufferSize`            | `65536`                                          | I/O buffers                  |
| `masking.default`              | `NONE`                                           | masking default              |
| `masking.columns.email`        | `EMAIL_PARTIAL`                                  | example policy               |

---

## Build & Run

### Build all modules

```bash
./gradlew clean build -x test
```

### Run API & Worker

```bash
./gradlew :modules:reporting-api:bootRun
./gradlew :modules:reporting-worker:bootRun
```

### Packaging

```bash
./gradlew :modules:reporting-api:bootJar
./gradlew :modules:reporting-worker:bootJar
```

Artifacts in `modules/*/build/libs/*.jar`.

---

## Observability

* **Actuator**: `/actuator/health`, `/actuator/info`, `/actuator/metrics`.
* **App endpoints**: `/v1/app/ping`, `/v1/app/info`.
* **Micrometer**: JVM + process + custom timers; OTLP exporter pluggable.
* **Logs**: JSON layout recommended in container; include `tenantId`, `jobId` MDC.

---

## Operational Playbook

### Failure & retries

* **Queue receive** errors → logged; poller continues.
* **Export job** errors → job marked `FAILED`, SQS message left for redrive to DLQ after maxReceiveCount.
* **Webhook** failures → never fail the job; status recorded for diagnostics.

### Scaling

* Increase **worker replicas**. Each instance processes messages sequentially by design (safe). For higher intra‑node throughput, add limited parallelism per node after load testing.

### Cost controls

* Use **GZIP** for large CSVs.
* Apply **S3 lifecycle** (e.g., transition to Glacier after 30–90 days).
* Right‑size **Snowflake warehouse** (XS/S) and auto‑suspend.

---

## Testing Strategy

* **Unit tests**: services (idempotency, masking, query builder, CSV escaping).
* **Integration tests**:

    * **Worker** with Testcontainers: LocalStack (S3/SQS) + Postgres (if used for job table).
    * **API** slice tests for security and controllers.
* **Contract tests**: ensure webhook signature and payloads are stable.
* **Performance tests**: large window exports (10–100M rows) using sampled data and Snowflake temp tables.

---

## Roadmap

* Parquet export option for data‑lake consumers.
* Batched presign endpoint for bulk downloads.
* Operator‑level report profiles editable via admin UI.
* Throttling per tenant and fair scheduling across tenants.

---

## License

This project is licensed under the [MIT License](LICENSE).

---

## Contact

**Dimitry Ivaniuta** — [dzmitry.ivaniuta.services@gmail.com](mailto:xrs.services@gmail.com) — [GitHub](https://github.com)
