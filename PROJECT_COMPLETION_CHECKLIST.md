# send-it / notification-service — Project Completion Checklist

> Audit date: 2026-11-26
> Repository: `E:\Dev Projects\notification-service`
> Scope: Java 21 / Spring Boot 3.5.7 backend, no frontend.
> No source files were modified during this audit. This checklist is the only file added.

**Effort legend:** **Small** = under ~2 hours · **Medium** = ~half a day to one day · **Large** = 1–3+ days.

---

## Current verified state (read this first)

- `mvn -q -DskipTests package` succeeds; the app boots on port 8080.
- `GET /notification-service/actuator/health` returns `UP`.
- `POST /notification-service/notifications/send` returns HTTP **200** with
  `{"data":{"id":"<uuid>","status":"FAILURE"},"error":null}`. The request binds, but no
  provider is configured, so nothing is sent.
- `GET /notification-service/notifications/user/1` returns HTTP **500**
  (`UserNotification` has no serializable properties).
- `GET /notification-service/notifications/status/1` returns HTTP **200**
  `{"data":{"status":"NOT_FOUND"},"error":null}`.
- `GET /notification-service/notifications/status/<uuid>` returns HTTP **500**
  (the path variable is a `Long`, the returned ID is a UUID).
- `config_entity` has **0 rows**; `notification_log` has **0 rows**.
- The live MySQL schema has legacy columns that no current entity maps:
  `notification_log.status`, `notification_log.error_message`, `user.email`,
  `user.phone`, `user.preferences_json`. This is schema drift from `ddl-auto=update`.
- `mvn test` passes only because a local MySQL instance with `notification_db` and
  `root/root` happens to be running. The only test has no assertions.

**Bottom line:** the project compiles and starts, but the core send flow cannot
succeed and two of the three public endpoints are broken.

---

## 1. Must-have — the project is not "working" without these

### M1. Load provider configuration at startup and seed the config table

- **Files:** `src/main/java/com/axd/notificationService/service/ConfigCacheService.java`,
  `src/main/java/com/axd/notificationService/repository/ConfigRepository.java`,
  `src/main/resources/data.sql` (new), `src/main/resources/schema.sql` (new)
- **Why:** `ConfigCacheService.refresh()` is never called, so the cache is always empty.
  `config_entity` is empty too. `ConfigCacheService.get(key, Class)` passes `null` to
  `ObjectMapper.readValue`, which throws `IllegalArgumentException: argument "content" is null`;
  `ProviderSelectionService` catches it and returns an empty provider list. Every channel
  therefore returns `FAILURE` with "provider not available".
- **What to do:** call `refresh()` in `@PostConstruct` (and after config changes); seed
  `notification.providers` rows for email, sms, and whatsapp; use the real
  `ProviderConfig` shape (`provider`, `enabled`, `rank`), not the README's `name`/`config`.
- **Effort:** **Medium**

### M2. Fix the provider factory mappings

- **Files:** `src/main/java/com/axd/notificationService/factory/ProviderFactory.java`
- **Why:** the SMS map puts `AWS_SES → AwsSmsProviderService` and
  `TWILIO_WHATSAPP → TwilioSmsProviderService`. `TWILIO_SMS` and `AWS_SNS` are never mapped,
  so SMS can never succeed. The factory also ignores each service's `getProviderType()`,
  so the mismatch is silent.
- **What to do:** map `AWS_SNS → AwsSmsProviderService`, `TWILIO_SMS → TwilioSmsProviderService`;
  either implement `POSTMARK` or remove it from the enum/docs; validate keys against
  `getProviderType()` at startup.
- **Effort:** **Small**

### M3. Fix Twilio property binding and sender numbers

- **Files:** `src/main/resources/application.properties`,
  `src/main/java/com/axd/notificationService/config/TwilioConfig.java`,
  `src/main/java/com/axd/notificationService/provider/smsProvider/TwilioSmsProviderService.java`,
  `src/main/java/com/axd/notificationService/provider/whatsAppProvider/TwilioWhatsAppProviderService.java`,
  `src/main/java/com/axd/notificationService/model/dto/WhatsappDto.java`
- **Why:** `application.properties:26` defines `twilio.phone-number=whatsapp:+14155238886`,
  but `TwilioConfig` expects `smsFromNumber` and `whatsappFromNumber`; both are unbound.
  WhatsApp therefore builds `new PhoneNumber(null)` and fails. SMS reads the
  WhatsApp-prefixed sandbox number as its sender, which is invalid for SMS.
- **What to do:** use `twilio.sms-from-number` and `twilio.whatsapp-from-number`; update
  both providers to use `TwilioConfig`; remove the hardcoded sandbox number from source;
  make the `WhatsappDto` constructor order explicit (the current double swap happens to
  produce the right to/from, but it is fragile and misleading).
- **Effort:** **Small**

### M4. Make the status endpoint use the ID returned by `POST /send`

- **Files:** `src/main/java/com/axd/notificationService/controller/NotificationController.java`,
  `src/main/java/com/axd/notificationService/service/NotificationService.java`,
  `src/main/java/com/axd/notificationService/repository/NotificationLogRepository.java`,
  `src/main/java/com/axd/notificationService/model/dto/response/NotificationResponse.java`
- **Why:** `POST /send` returns a UUID in `NotificationResponse.id`, but
  `GET /status/{notificationId}` accepts a `Long` and calls `findById` (the database PK).
  The returned ID cannot be used, and a UUID in the path returns HTTP 500.
  A missing record returns HTTP 200 with `"NOT_FOUND"` instead of 404.
- **What to do:** add `findByNotificationId(String)`; change the controller/service to
  accept the UUID; return 404 with a proper error body when absent; rename the response
  field to `notificationId` (or document `id` consistently).
- **Effort:** **Medium**

### M5. Fix user notification history

- **Files:** `src/main/java/com/axd/notificationService/model/dto/response/UserNotification.java`,
  `src/main/java/com/axd/notificationService/service/NotificationService.java`,
  `src/main/java/com/axd/notificationService/controller/NotificationController.java`,
  `src/main/java/com/axd/notificationService/repository/UserRepository.java`
- **Why:** `UserNotification` has only `@AllArgsConstructor` and no getters, so the endpoint
  returns HTTP 500 with `No serializer found for class UserNotification`.
  It also exposes the raw `NotificationLog` entity, and there is no user-existence check.
- **What to do:** return a dedicated response DTO with getters; map entity → DTO;
  return 404 for an unknown user; add pagination in S8.
- **Effort:** **Small**

### M6. Persist every notification attempt, including failures

- **Files:** `src/main/java/com/axd/notificationService/service/NotificationService.java`,
  `src/main/java/com/axd/notificationService/service/NotificationLogService.java`,
  `src/main/java/com/axd/notificationService/model/entity/NotificationLog.java`
- **Why:** `loggableEvent()` excludes `FAILURE`, so failed sends are never stored. There is
  no failure audit, deduplication only works for successes, and the status/history APIs
  cannot show failures. `NotificationLog` also lacks `errorMessage`, `recipient`,
  `subject`, and `body`, so history cannot show what was sent.
- **What to do:** log all attempts; add the missing fields; store the provider error;
  save the log even when the provider fails; keep the external send and the log save
  consistent (see M11).
- **Effort:** **Medium**

### M7. Add database constraints, indexes, and a repeatable schema

- **Files:** `src/main/java/com/axd/notificationService/model/entity/NotificationLog.java`,
  `src/main/java/com/axd/notificationService/model/entity/ConfigEntity.java`,
  `src/main/resources/schema.sql` (new), `src/main/resources/data.sql` (new)
- **Why:** there is no unique constraint on `requestId` or `notificationId`, so concurrent
  duplicate requests can both send. `findByRequestId` returns `Optional`, which can throw
  `IncorrectResultSizeDataAccessException` if duplicates already exist. `ConfigEntity` has
  no unique `(group, key)`, so duplicate provider config is possible. The live schema also
  contains stale columns from `ddl-auto=update`.
- **What to do:** add unique constraints and indexes (`userId`, `createdAt`, `state`);
  add `UNIQUE(group, key)`; provide `schema.sql`/`data.sql` for a fresh clone; move to
  Flyway/Liquibase later (N1).
- **Effort:** **Medium**

### M8. Validate requests at the boundary

- **Files:** `src/main/java/com/axd/notificationService/controller/NotificationController.java`,
  `src/main/java/com/axd/notificationService/model/dto/request/NotificationRequest.java`,
  `src/main/java/com/axd/notificationService/model/dto/EmailDto.java`,
  `src/main/java/com/axd/notificationService/model/dto/SmsDto.java`,
  `src/main/java/com/axd/notificationService/model/dto/WhatsappDto.java`
- **Why:** the controller has no `@Valid`; `NotificationRequest` has no constraints; the
  channel DTO validation annotations are never triggered. A missing `type` causes an NPE
  at `NotificationLogService.java:157` **after** a successful send, so the API returns
  `FAILURE` even though the message was delivered. `TEMPLATE_BASED` is accepted but not
  implemented.
- **What to do:** add `@Valid`; add `@NoArgsConstructor` (binding currently relies on
  Spring Boot's parameter-names module, so plain Jackson fails); require `requestId`,
  `userId`, `type`, `channel`, and non-empty `data`; validate per-channel required fields;
  enforce max lengths; reject `TEMPLATE_BASED` with 400 until templates are implemented.
- **Effort:** **Medium**

### M9. Fix the exception classes and global error handling

- **Files:** `src/main/java/com/axd/notificationService/exceptions/ValidationException.java`,
  `src/main/java/com/axd/notificationService/exceptions/ResourceNotFoundException.java`,
  `src/main/java/com/axd/notificationService/exceptions/handler/GlobalExceptionsHandler.java`,
  `src/main/java/com/axd/notificationService/service/NotificationService.java`
- **Why:** `ValidationException` shadows `Throwable.message` with its own field and never
  assigns it, so `getMessage()` returns `null`; `statusCode` is `null` for the single-arg
  constructor, and the handler unboxes it (`ex.getStatusCode() != 0`) → NPE.
  `ResourceNotFoundException` has the same null `statusCode` problem. The catch-all in
  `NotificationService` swallows every exception and returns HTTP 200 `FAILURE`, so custom
  exceptions never reach the handler. The handler also maps malformed JSON, type
  mismatches, and 405s to 500.
- **What to do:** remove the shadowed field; default status codes to 400/404; make the
  handler null-safe; add handlers for `MethodArgumentNotValidException`,
  `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`,
  `DataIntegrityViolationException`, and `HttpRequestMethodNotSupportedException`;
  stop catching `Exception` in `NotificationService`; map provider failures to 502/503.
- **Effort:** **Medium**

### M10. Add authentication and authorization

- **Files:** `pom.xml` (add `spring-boot-starter-security`), new security config/filter,
  `src/main/java/com/axd/notificationService/controller/NotificationController.java`
- **Why:** there is no Spring Security dependency and no API key/JWT. Every endpoint is
  public: anyone can send paid email/SMS/WhatsApp messages (open relay) and read any
  user's notification history by numeric ID.
- **What to do:** at minimum, require an `X-API-Key` for `/notifications/**`; restrict
  user history to the authenticated user (or an admin role); protect Actuator/Swagger in
  production; add CORS explicitly. A full JWT/OAuth2 setup is optional for a portfolio.
- **Effort:** **Large**

### M11. Fix deduplication and transactional semantics

- **Files:** `src/main/java/com/axd/notificationService/service/NotificationService.java`,
  `src/main/java/com/axd/notificationService/repository/NotificationLogRepository.java`,
  `src/main/java/com/axd/notificationService/model/entity/NotificationLog.java`
- **Why:** deduplication is check-then-act with no unique constraint, so two concurrent
  requests can both send. A `null` `requestId` bypasses deduplication entirely. The
  external send happens before the log save; if the save fails, the message is already
  delivered and the audit record is lost.
- **What to do:** require `requestId`; add a unique constraint; catch
  `DataIntegrityViolationException` and return the existing result; wrap the log write in
  a transaction; consider an outbox/status workflow for send + log.
- **Effort:** **Medium**

### M12. Make tests run without a local MySQL instance

- **Files:** `src/test/java/com/axd/notificationService/NotificationServiceApplicationTests.java`,
  `pom.xml`, `src/test/resources/application-test.properties` (new)
- **Why:** the only test is `contextLoads` with no assertions, and it passes only because
  MySQL is running locally with `notification_db` and `root/root`. On a clean machine or
  in CI it fails.
- **What to do:** add an H2 test profile (MySQL compatibility mode) or Testcontainers
  MySQL; use `@ActiveProfiles("test")`; add at least one MockMvc test for the send and
  status contracts.
- **Effort:** **Medium**

### M13. Fix logging hygiene

- **Files:** `EmailChannelService.java`, `SmsChannelService.java`,
  `WhatsAppChannelService.java`, all provider classes,
  `src/main/resources/application.properties`, `NotificationService.java`
- **Why:** MDC values are set but never cleared, so pooled request threads leak stale
  context. SMS/WhatsApp channels log the word "email". Three log statements pass two
  arguments to one `{}` placeholder, dropping the provider rank. `NotificationService`
  logs `ex.getMessage()` instead of the exception, losing the stack trace. `show-sql=true`
  prints SQL and data to the console.
- **What to do:** clear MDC in a `finally` block or a filter; fix labels and placeholders;
  log the exception object; set `spring.jpa.show-sql=false` and
  `spring.jpa.open-in-view=false`; add a correlation-ID filter in S5.
- **Effort:** **Small**

### M14. Remove or implement the dead stubs and unused dependencies

- **Files:** `config/MailConfig.java`, `config/KafkaConfig.java`,
  `config/NotificationChannelConfig.java`, `util/TemplateRenderer.java`,
  `util/CommonUtils.java`, `config/WebClientConfig.java`, `repository/UserRepository.java`,
  `repository/NotificationTemplateRepository.java`, `NotificationLogService.java`,
  `pom.xml`, `model/entity/User.java`
- **Why:** empty classes, unused repositories, ten unused query methods, an inverted
  `CommonUtils.isNotEmpty`, an unused WebClient, and unused `spring-boot-starter-webflux`
  / `spring-kafka` dependencies make the project look unfinished and add attack surface.
  `User.java:8` imports `org.antlr.v4.runtime.misc.NotNull` (wrong package, unused).
- **What to do:** delete what is not on the roadmap; implement Kafka/templates only if
  they are part of the resume story; remove unused dependencies; fix the import and the
  misleading "enqueue to Kafka" Javadoc at `NotificationService.java:37-40`.
- **Effort:** **Small**

### M15. Align the API response contract and documentation names

- **Files:** `NotificationResponse.java`, `GenericResponse.java`,
  `GlobalExceptionsHandler.java`, `README.md`
- **Why:** the code returns `id`, while the README documents `notificationId`. The README
  shows a `success` field and string error codes; `GenericResponse` has only `data` and
  `error`, and `error.code` is an HTTP integer. Clients cannot rely on the documented
  contract.
- **What to do:** choose one response shape (`notificationId`, `success`, stable error
  codes), update the code and docs together; add examples in Swagger.
- **Effort:** **Small**

### M16. Decide the scope of User / Config / Template CRUD

- **Files:** `model/entity/User.java`, `model/entity/ConfigEntity.java`,
  `model/entity/NotificationTemplate.java`, the three repositories
- **Why:** these entities exist but have no CRUD endpoints. `UserRepository` and
  `NotificationTemplateRepository` are unused; provider config can only be changed
  directly in MySQL. A reviewer will ask why they are there.
- **What to do:** either add minimal admin CRUD (or a config refresh endpoint) or remove
  the unused entities and document that users/config are managed externally. Keep
  `NotificationTemplate` only if template-based notifications are on the roadmap.
- **Effort:** **Small** (decision/removal) / **Medium** (admin API)

---

## 2. Should-have — what recruiters and interviewers look for

### S1. Unit tests for the core logic

- **Files:** new `src/test/java/.../service/*Test.java`, `factory/*Test.java`,
  `channel/*Test.java`, `provider/*Test.java`
- **Why:** there is currently no behavioral test. Unit tests document the provider
  selection, fallback, deduplication, and validation rules.
- **What to do:** Mockito tests for `NotificationService`, `ProviderSelectionService`,
  `ChannelFactory`, `ProviderFactory`, and each channel/provider; cover success, failure,
  no providers, duplicate request, and missing fields.
- **Effort:** **Large**

### S2. Integration tests with MockMvc and Testcontainers

- **Files:** new `src/test/java/.../controller/NotificationControllerIT.java`,
  `pom.xml` (Testcontainers), `src/test/resources/application-test.properties`
- **Why:** unit tests do not prove the HTTP contract, JSON binding, status codes, or
  database constraints. Integration tests catch the exact failures found in this audit.
- **What to do:** Testcontainers MySQL; test send success/failure/dedupe, status 200/404,
  history 200/404, validation 400, and auth 401/403.
- **Effort:** **Large**

### S3. Repository tests

- **Files:** new `src/test/java/.../repository/*Test.java`
- **Why:** unique constraints and query methods are untested; the dedupe race depends on
  the database, not just Java code.
- **What to do:** `@DataJpaTest` with Testcontainers/H2; assert unique `requestId`,
  `notificationId`, and `(group, key)`; test `findByUserId` and `findByNotificationId`.
- **Effort:** **Medium**

### S4. Swagger/OpenAPI annotations and examples

- **Files:** `NotificationController.java`, request/response DTOs, new `OpenApiConfig.java`
- **Why:** springdoc is on the classpath, but the generated docs have no descriptions,
  examples, error schemas, or security scheme. Interviewers often open Swagger first.
- **What to do:** add `@Operation`, `@ApiResponse`, `@Schema` examples; document 400/404/502;
  add the API-key security scheme; verify `/swagger-ui.html` and `/v3/api-docs`.
- **Effort:** **Medium**

### S5. Logging configuration and correlation IDs

- **Files:** new `src/main/resources/logback-spring.xml`, new MDC/correlation filter
- **Why:** default Spring logging is noisy and unstructured; MDC is currently leaked;
  production logs need request IDs and no PII.
- **What to do:** pattern or JSON logs, request/correlation ID, clear MDC, separate
  dev/prod levels, never log full message bodies or phone numbers.
- **Effort:** **Medium**

### S6. Environment profiles and externalized secrets

- **Files:** `application.properties`, new `application-dev.properties`,
  `application-prod.properties`, `.env.example` (new)
- **Why:** the committed file contains default DB `root/root`, placeholder AWS/Twilio
  credentials, a sandbox number, `ddl-auto=update`, and `show-sql=true`. There are no
  profiles.
- **What to do:** move secrets to environment variables/secrets manager; remove insecure
  defaults; add profiles; document every variable in `.env.example`; use
  `ddl-auto=validate` in prod.
- **Effort:** **Small**

### S7. Separate response DTOs from entities

- **Files:** new `NotificationLogResponse.java`, `UserNotificationResponse.java`;
  `NotificationService.java`, `UserNotification.java`
- **Why:** `UserNotification` exposes the raw `NotificationLog` entity; adding getters
  would leak every column. DTOs also let the API evolve without changing the schema.
- **What to do:** map entities to response records/classes; never serialize entities.
- **Effort:** **Small**

### S8. Pagination and filtering for notification history

- **Files:** `NotificationLogRepository.java`, `NotificationService.java`,
  `NotificationController.java`, `UserNotification.java`
- **Why:** `findByUserId` returns every row. A user with thousands of notifications gets
  an unbounded response, and there is no way to filter by channel, state, or date.
- **What to do:** accept `Pageable` (page, size, sort) with a max size; add optional
  `channel`, `state`, `from`, `to` filters; return a page envelope.
- **Effort:** **Medium**

### S9. Dockerfile and docker-compose

- **Files:** new `Dockerfile`, new `docker-compose.yml`, `.dockerignore` (new)
- **Why:** a recruiter cannot run the project without installing MySQL, Java, and Maven.
  Compose should start the app and MySQL together with seed data.
- **What to do:** multi-stage build (Maven → JRE 21); compose with MySQL healthcheck,
  environment variables, and `schema.sql`/`data.sql`; document one-command startup.
- **Effort:** **Medium**

### S10. Provider resilience: timeouts, retries, circuit breaker

- **Files:** `AwsSesConfig.java`, `AwsSnsConfig.java`, `TwilioConfig.java`, provider
  classes, new `Resilience4j` config
- **Why:** `isAvailable()` makes a network call on every send (`getSendQuota`,
  `getSMSAttributes`, Twilio account fetch). This adds latency, can rate-limit, and makes
  a working provider look unavailable when the IAM key lacks read permission. There are
  no timeouts or retries.
- **What to do:** configure SDK timeouts; cache provider health for a short TTL; add
  retry with backoff for transient errors; use a circuit breaker; do not call the
  provider's account API on every send.
- **Effort:** **Medium**

### S11. Fail-fast provider configuration and an admin refresh endpoint

- **Files:** `ConfigCacheService.java`, new `AdminConfigController.java`,
  `ProviderSelectionService.java`
- **Why:** a bad provider JSON currently fails silently as "no providers". Startup should
  validate every configured provider and fail loudly (or log a clear error).
- **What to do:** validate `ProviderConfig` on refresh; verify the enum and factory
  mapping; expose `POST /admin/config/refresh` (protected) or a scheduled refresh.
- **Effort:** **Small** / **Medium**

### S12. Postman collection or sample HTTP requests

- **Files:** new `postman/send-it.postman_collection.json`, `postman/README.md`
- **Why:** makes the API demonstrable in seconds and pairs with the README examples.
- **What to do:** requests for send (each channel), status, history, validation error,
  404, and auth failure; environment variables for base URL and API key.
- **Effort:** **Small**

### S13. Remove unused dependencies and upgrade pinned versions

- **Files:** `pom.xml`
- **Why:** `spring-boot-starter-webflux` and `spring-kafka` are unused; AWS SDK 2.20.0
  and Lombok 1.18.30 are old. Unused dependencies increase the jar size and CVE surface.
- **What to do:** remove webflux/kafka unless implemented; let Spring Boot manage
  versions where possible; run `mvn dependency:tree` and `mvn versions:display-dependency-updates`.
- **Effort:** **Small**

### S14. Improve provider results and error details

- **Files:** provider classes, `NotificationSendResult.java`, channel classes
- **Why:** failures return a generic status with no provider, error code, or external ID.
  `AwsEmailProviderService` sets `fromName` in the DTO but never uses it in the SES request.
- **What to do:** include provider, error code/message, retryable flag, and external ID in
  the result; persist the error (M6); use `fromName` in the SES source or remove it.
- **Effort:** **Small**

### S15. Document idempotency semantics

- **Files:** `NotificationService.java`, `NotificationController.java`, `README.md`
- **Why:** duplicate `requestId` currently returns the old result, but this is not
  documented or tested; a client cannot tell whether a request was newly sent or replayed.
- **What to do:** document the behavior; optionally include `duplicate: true` in the
  response; test concurrent duplicates.
- **Effort:** **Small**

---

## 3. Nice-to-have — differentiators, not required for "working"

### N1. Database migrations with Flyway or Liquibase

- **Files:** `pom.xml`, new `src/main/resources/db/migration/*.sql`
- **Why:** `ddl-auto=update` created the current schema drift and cannot evolve safely.
  Migrations make the schema reproducible and reviewable.
- **What to do:** baseline the current schema; replace `ddl-auto=update` with `validate`;
  add migrations for constraints/indexes and future changes.
- **Effort:** **Medium**

### N2. GitHub Actions CI

- **Files:** new `.github/workflows/ci.yml`
- **Why:** proves the project builds and tests on a clean machine, not just on yours.
- **What to do:** Java 21, Maven cache, `mvn verify`, Testcontainers or H2 profile,
  optional Docker image build.
- **Effort:** **Small**

### N3. Deployment

- **Files:** new deployment config (Render/Railway/Fly.io/AWS), README
- **Why:** a live demo URL is a strong resume signal. A notification service with real
  provider sandbox credentials can be demonstrated safely.
- **What to do:** deploy the app + managed MySQL; use environment secrets; restrict
  providers to sandbox/test recipients; document the URL and limits.
- **Effort:** **Medium**

### N4. Rate limiting

- **Files:** new filter/interceptor (Bucket4j or Redis), `pom.xml`
- **Why:** the send endpoint triggers paid provider calls; without limits, one client can
  exhaust quota or run up a bill.
- **What to do:** per-API-key and per-IP limits; 429 responses with `Retry-After`; metrics.
- **Effort:** **Medium**

### N5. Caching for config and provider health

- **Files:** `ConfigCacheService.java`, provider classes
- **Why:** the custom map cache is a start, but it has no TTL, invalidation, or metrics.
  Provider health is checked over the network on every send.
- **What to do:** Caffeine (or Redis) with TTL and refresh; cache provider health briefly;
  expose cache hit/miss metrics.
- **Effort:** **Medium**

### N6. Kafka-based asynchronous processing

- **Files:** `KafkaConfig.java`, new producer/consumer, `NotificationService.java`
- **Why:** the README mentions Kafka, and async processing is a realistic production
  pattern for notifications (retry, DLQ, backpressure). Only do this if you will explain
  it in an interview.
- **What to do:** publish a send event, consume with retry/DLQ, update log state; keep a
  synchronous fallback or feature flag.
- **Effort:** **Large**

### N7. Delivery webhooks / callbacks

- **Files:** new callback controller/service, provider event handling
- **Why:** SES/Twilio delivery receipts (bounce, delivered, read) are a natural extension
  and show event-driven design.
- **What to do:** verify provider signatures, update `NotificationLog.state`, expose a
  status history.
- **Effort:** **Large**

### N8. Notification preferences and opt-out

- **Files:** new preference entity/repository/API, send flow
- **Why:** real notification systems must respect user channel preferences and opt-outs;
  this is a strong product-thinking signal.
- **What to do:** per-user channel preferences, unsubscribe links, suppression list.
- **Effort:** **Medium**

### N9. Scheduling and batch notifications

- **Files:** new scheduler, send flow
- **Why:** scheduled/digest notifications are common; it also demonstrates `@Scheduled`
  or Quartz.
- **What to do:** schedule at a timestamp, batch by user, idempotent execution.
- **Effort:** **Medium**

### N10. Template-based notifications

- **Files:** `NotificationTemplate.java`, `NotificationTemplateRepository.java`,
  `TemplateRenderer.java`, `NotificationService.java`
- **Why:** the enum and entity exist but the feature is unimplemented; the API currently
  accepts `TEMPLATE_BASED` and silently treats it as direct content.
- **What to do:** render templates with variables, validate required variables, store the
  rendered body, add CRUD/admin endpoints.
- **Effort:** **Large**

### N11. Observability: Prometheus, Grafana, tracing

- **Files:** `pom.xml` (Micrometer registry), `application.properties`, dashboards
- **Why:** shows production thinking: send rate, success rate by provider, latency,
  failure reasons, queue depth.
- **What to do:** custom counters/timers, actuator metrics, Prometheus scrape, basic
  dashboard, optional OpenTelemetry tracing.
- **Effort:** **Medium**

### N12. A/B provider comparison

- **Files:** provider selection service, metrics
- **Why:** provider ranking already exists; measuring cost/latency/success per provider is
  a sophisticated extension.
- **What to do:** weighted routing, per-provider metrics, admin report.
- **Effort:** **Large**

---

## 4. Documentation

### D1. Rewrite the README so it matches the code

- **Files:** `README.md`
- **Why:** the current README claims Postmark, templates, a `success` field, string error
  codes, `ProviderException`, and entity fields that do not exist. It says
  "production-ready" while the send flow cannot succeed. Reviewers will test these claims.
- **What to do:** accurate 3–4 sentence description, tech stack, architecture diagram,
  prerequisites, setup, environment variables, API examples with real responses, provider
  sandbox setup, limitations/roadmap, and a "what I would do next" section. Fix the
  unclosed code fence at line 93 and the corrupted emoji at lines 416 and 898.
- **Effort:** **Medium**

### D2. Fix ARCHITECTURE.md

- **Files:** `ARCHITECTURE.md`
- **Why:** the ERD shows relationships that do not exist and the schema sections list
  fields (`config_key`, `config_value`, `recipient`, `subject`, `body`, `error_message`,
  `email`, `phone`, `active`) that are not in the entities. The relationship direction
  around lines 691–693/706–707 is backwards.
- **What to do:** redraw the ERD from the actual entities; document the real request flow,
  provider selection, cache, and failure paths; label aspirational features as roadmap.
- **Effort:** **Medium**

### D3. API examples and Postman collection

- **Files:** `README.md`, new `postman/` files
- **Why:** the fastest way for a reviewer to try the project. Include real curl commands
  and expected JSON for success, validation error, 404, and provider failure.
- **What to do:** one example per channel, status, history, auth failure; use environment
  variables; keep responses in sync with M15.
- **Effort:** **Small**

### D4. `.env.example` and a configuration table

- **Files:** new `.env.example`, `README.md`
- **Why:** makes setup reproducible and keeps secrets out of Git.
- **What to do:** list every variable (`DB_*`, `AWS_*`, `TWILIO_*`, `API_KEY`), defaults,
  and whether it is required; explain dev vs prod.
- **Effort:** **Small**

### D5. Add a LICENSE

- **Files:** new `LICENSE`
- **Why:** the README has a license section but no license file; a portfolio repo should
  state usage terms.
- **What to do:** MIT or Apache-2.0, with the year and name.
- **Effort:** **Small**

### D6. Provider setup guide

- **Files:** `README.md` or new `docs/providers.md`
- **Why:** AWS SES sandbox and Twilio WhatsApp sandbox have non-obvious verification
  steps. A reviewer cannot reproduce a send without them.
- **What to do:** verified sender/recipient, sandbox join instructions, IAM permissions
  (`ses:SendEmail`, `sns:Publish`), Twilio sender numbers, test limits.
- **Effort:** **Medium**

### D7. Screenshots or a short demo

- **Files:** `docs/` images, README
- **Why:** a Swagger screenshot, a successful send response, and a database row make the
  project tangible on a resume/GitHub.
- **What to do:** capture Swagger, a success response, a failure response, and the
  `notification_log` row; blur any real numbers/keys.
- **Effort:** **Small**

---

## 5. Suggested order (earliest runnable project first)

### Phase 1 — First successful send (highest priority)

1. **M1** load/seed provider config
2. **M2** fix provider factory mappings
3. **M3** fix Twilio property binding and sender numbers
4. Verify with a real sandbox: `POST /send` → `SUCCESS`, one row in `notification_log`

Use Twilio WhatsApp sandbox first if you want the fastest demo; use SES only after a
verified sender/recipient is set up.

### Phase 2 — Make the APIs correct

5. **M4** status by returned UUID + 404
6. **M5** history DTO + 404
7. **M6** persist failures and useful fields
8. **M7** constraints/indexes/schema
9. **M8** validation
10. **M9** exception classes + global handler
11. **M15** align response contract

At the end of Phase 2, all three endpoints behave correctly for success, failure, and
not-found cases.

### Phase 3 — Make it safe and clean

12. **M10** authentication/authorization (minimum API key)
13. **M11** dedupe + transactions
14. **M12** test profile (H2/Testcontainers)
15. **M13** logging hygiene
16. **M14** remove/implement dead code
17. **M16** decide User/Config/Template scope

Do not deploy publicly before M10 and M11.

### Phase 4 — Recruiter-ready

18. **S1–S3** unit/integration/repository tests
19. **S9** Dockerfile + docker-compose
20. **S4** Swagger annotations
21. **S6** profiles + `.env.example`
22. **S7** DTO separation
23. **S8** pagination/filtering
24. **D1–D6** README, architecture, Postman, setup guide, license
25. **S5, S10–S15** logging, resilience, admin refresh, cleanup

### Phase 5 — Standout (optional)

26. **N1** Flyway, **N2** CI, **N3** deployment
27. **N4** rate limiting, **N5** caching, **N11** metrics
28. **N6** Kafka, **N7** webhooks, **N8** preferences, **N10** templates

---

## 6. Resume bullets (after the checklist is complete)

Use these only once the corresponding work is actually done.

- Built a **Spring Boot 3 / Java 21** notification service with REST APIs for **email
  (AWS SES)**, **SMS (AWS SNS/Twilio)**, and **WhatsApp (Twilio)**, including provider
  fallback, request deduplication, and delivery-status tracking.
- Designed a **channel/provider strategy + factory architecture** with database-backed
  provider ranking, enabling providers to be enabled, disabled, or reordered without
  changing controller or service code.
- Implemented **MySQL/Spring Data JPA** persistence for notification audit and history,
  with request validation, DTO-based API contracts, and centralized exception handling
  that returns correct 400/404/502 HTTP status codes.
- Added **JUnit 5/Mockito/Testcontainers** tests, **OpenAPI/Swagger** documentation,
  **Docker Compose**, and a **GitHub Actions** CI pipeline for reproducible builds and
  one-command local setup.

---

## 7. Definition of done

The project is resume-ready when:

- [ ] A fresh clone can start the app and MySQL with one documented command.
- [ ] At least one channel sends successfully end to end (sandbox is fine).
- [ ] `POST /send`, `GET /status/{notificationId}`, and `GET /user/{userId}` all work
      for success, validation error, and not-found cases.
- [ ] Failed sends are persisted with an error reason and can be queried.
- [ ] Duplicate `requestId` cannot send twice.
- [ ] Every endpoint is authenticated (or explicitly documented as public).
- [ ] `mvn test` passes on a clean machine with no local MySQL.
- [ ] README, ARCHITECTURE, Swagger, and Postman all describe the same API.
- [ ] No secrets or real credentials are committed.
- [ ] Docker Compose starts the full stack.
- [ ] CI is green.
