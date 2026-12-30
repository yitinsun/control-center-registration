# Tech stack: backend v1

Module root: `backend/`. React is specified only under `specs/frontend/` and is not a backend dependency.

## Language and framework

| Item | Choice |
| --- | --- |
| Java | 21 |
| Spring Boot | 4.2.1 parent |
| Spring Security | 7.2.1, from the Boot parent |
| Maven | 3.6.3 or later |
| JSON | Jackson 3 (`tools.jackson.databind.json.JsonMapper`), customized with `JsonMapperBuilderCustomizer` |
| Packaging | Jar started from `backend/` |
| Package | `com.yitinsun.registration` |

## Dependencies allowed in `backend/pom.xml`

* `spring-boot-starter-webmvc`
* `spring-boot-starter-security`
* `spring-boot-starter-security-oauth2-resource-server`
* `spring-boot-starter-data-jpa`
* `spring-boot-starter-actuator`
* `spring-boot-starter-validation`
* `spring-boot-starter-flyway`
* `org.postgresql:postgresql`
* `org.flywaydb:flyway-database-postgresql`
* `org.bouncycastle:bcprov-jdk18on` (pin 1.87)
* `com.bucket4j:bucket4j_jdk17-core` (pin 8.24.0)
* `spring-boot-starter-test` (test scope)
* `com.h2database:h2` (test scope)
* JaCoCo Maven plugin 0.8.16, line coverage minimum **0.80**

Maven coordinates: `groupId` `com.yitinsun`, `artifactId` `registration`, `version` `0.1.0`. Compiler release 21.

JWT issue and verify uses Nimbus from the resource-server starter. Do not add JJWT.

Pin Boot 4.2.1 at Gate 2. Do not float a library later without a signature.

## Explicitly not in v1

springdoc, Lombok, JJWT, Redis, Kafka, Cloud Pub/Sub, Firestore, a checked-in service-account key, BCrypt as the password encoder, JWT or refresh tokens in `localStorage`, and CSRF disabled.

## Runtime flags

* `spring.threads.virtual.enabled=true`
* `spring.main.keep-alive=true`
* `server.shutdown=graceful`
* `spring.lifecycle.timeout-per-shutdown-phase=30s`
* Structured JSON logs on the console (`logging.structured.format.console=ecs`)
* Flyway enabled

## Tests

JUnit 5 via `spring-boot-starter-test`. Gate 4 uses H2 in PostgreSQL compatibility mode. Tests must not call Cloud SQL, Secret Manager, or any live Google Cloud API. Docker, Testcontainers, and a Cloud SQL Auth Proxy are not v1 test dependencies.

`backend/src/test/resources/application.yml` sets:

* JDBC URL `jdbc:h2:mem:registration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1`
* `spring.flyway.locations=classpath:db/migration-h2`
* a non-production test signing key of at least 32 bytes, used only by tests
* `app.auth.cookie-secure: false`

That test key is not `JWT_SIGNING_KEY` from Secret Manager and must not be copied into `application.yml`.

## Local process

The default profile reads `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `JWT_SIGNING_KEY` from the environment.

Profile `local` reads the same names from the environment. `application-local.yml` may set non-secret defaults such as `jdbc:postgresql://localhost:5432/registration` and `DB_USER`. The local JWT signing key and database password stay in the environment. Do not put a production secret in the repository.
