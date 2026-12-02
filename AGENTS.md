# AGENTS.md — notification-template-publisher

> Global code style, Javadoc rules, environment config policy, and Git conventions
> are defined in the Global CLAUDE.md. This file covers only what
> is specific to this service.

## Build & Test Commands

```shell
# Full build: compile + unit tests
mvn verify

# Build without tests
mvn package -DskipTests

# Unit tests only
mvn test

# Run a single test class
mvn test -Dtest=NotificationTemplatePublisherApplicationTests

# Run a single test method
mvn test -Dtest=EmailNotificationLoaderTest#shouldProcessEmailTemplates

# Run the application locally as CLI tool
java -jar target/notification-template-publisher-2.0.0.jar --notification_templates

# Clean up templates (remove all templates from notification service)
java -jar target/notification-template-publisher-2.0.0.jar --cleanup
```

> **No integration tests configured** — test suite includes unit tests only.
> Tests use JUnit 5 + Mockito. No Checkstyle plugin is configured — style is followed by
> convention, not enforced by a build gate.

## Architecture

Single-module Spring Boot **4.1.x** application (Java **21**), packaged as a runnable jar.
It is a **CLI tool** for publishing notification templates to a notification service (via Feign client).
The tool reads YAML template definitions from a local directory structure, parses them by channel
(email, inbox, diia), validates templates, and publishes them via REST API. The application supports
three notification channels and performs synchronous batch processing.

Single request path:

```
# CLI application entry point (@SpringBootApplication + @ApplicationRunner)
NotificationTemplatePublisherApplication.run()
  → NotificationDirectoryLoader (per channel)
    → AbstractGenericNotificationLoader (base class for channel-specific logic)
      → EmailNotificationLoader / InboxNotificationLoader / DiiaNotificationLoader
        → NotificationTemplateRestClient (Feign) → Notification Service REST API
```

### Package structure

```
com.epam.digital.data.platform.notification
├── NotificationTemplatePublisherApplication  # @SpringBootApplication, @ApplicationRunner, CLI entry point
├── config/
│   └── TemplateLoaderConfig                  # @Configuration + @EnableFeignClients
│                                             #   Feign client & Jackson YAMLMapper beans
├── dto/
│   └── NotificationDto                       # DTO for template content/metadata
├── exceptions/
│   └── NotificationBuildingException         # RuntimeException for template processing failures
├── feign/
│   └── FeignRequestInterceptor               # Adds custom headers (auth token) to Feign requests
├── mapper/
│   └── NotificationMetadataMapper            # Maps YAML metadata to API request objects
├── model/
│   └── NotificationYamlObject                # POJO for deserializing YAML template files
├── properties/
│   └── AppProperties                         # @ConfigurationProperties("app") for channel + directory config
└── service/
    ├── NotificationChannel                   # Enum: EMAIL, INBOX, DIIA (channel names)
    ├── NotificationDirectoryLoader           # Interface for per-channel directory processing
    ├── AbstractGenericNotificationLoader     # Base class with common template loading logic
    ├── EmailNotificationLoader                # Loads & publishes email templates
    ├── InboxNotificationLoader                # Loads & publishes inbox templates
    └── DiiaNotificationLoader                 # Loads & publishes diia mobile app templates
```

### Key patterns

- **Feign client**: `NotificationTemplateRestClient` (from external library `ddm-notification-service-client`)
  is enabled via `@EnableFeignClients` in `TemplateLoaderConfig`. The client is injected into each
  loader. Custom request interceptor (`FeignRequestInterceptor`) adds auth headers.
- **Strategy pattern**: Three channel-specific loaders (`EmailNotificationLoader`, `InboxNotificationLoader`,
  `DiiaNotificationLoader`) extend `AbstractGenericNotificationLoader`. Each loader is registered in a
  `Map<String, NotificationDirectoryLoader>` keyed by channel name and injected into the main application.
- **Template discovery**: Application scans the local directory (configured via `app.notifications-directory-name`)
  by channel name (e.g., `notifications/email/`, `notifications/inbox/`, `notifications/diia/`).
  Each subdirectory under a channel is treated as a separate template.
- **YAML parsing**: Templates are stored as YAML files. Jackson `YAMLMapper` (with `tools.jackson.*` APIs
  under Spring Boot 4) deserializes them into `NotificationYamlObject` POJOs. Metadata is then mapped
  to API request objects via `NotificationMetadataMapper`.
- **Configuration properties**: `AppProperties` (using `@ConfigurationProperties` with Lombok `@Getter`/`@Setter`)
  provides `notificationsDirectoryName` (root template directory) and `channelsAvailable` (filter which
  channels to process). Set via `application.yaml` or environment variables.
- **Error handling**: `NotificationBuildingException` wraps template processing failures; the main application
  logs and continues processing other templates on error.

## Spring Boot 4 notes (read before editing)

This service uses Spring Boot 4.1.x. When touching code, respect the SB4 realities:

- **Jackson 3 APIs**: Jackson databind and dataformat libraries use `tools.jackson.*` group IDs
  (not `com.fasterxml.jackson.*`). Jackson annotations continue to use the old namespace
  (`com.fasterxml.jackson.annotation.*`). The application uses both `JsonMapper` and `YAMLMapper`
  to parse template files.
- **Lombok processor path**: SB4's parent POM defines `annotationProcessorPaths` explicitly, so
  Lombok must be listed there (see `pom.xml` → `maven-compiler-plugin`). Removing it silently
  disables `@Slf4j`/`@RequiredArgsConstructor` code generation. (This also matters because the
  build toolchain here runs on a newer JDK where classpath annotation processing is off by default.)
- **Feign in SB4**: `org.springframework.cloud.openfeign.EnableFeignClients` still works; Feign
  supports the Feign 12+ line compatible with Spring Boot 4.
- **No Spring Cloud bootstrap**: `bootstrap.yml` is not used. Config is loaded from `application.yaml`
  or environment variables (e.g., `NOTIFICATION_SERVICE_URL`, `ACCESS_TOKEN`).
- **No logging migration needed**: The application uses Log4j 2 directly (via `spring-boot-starter-log4j2`);
  SLF4J is not a default in SB4 but is compatible.

## Configuration Properties

Configured via `src/main/resources/application.yaml`:

```yaml
app:
  notifications-directory-name: notifications       # Root directory containing template subdirs
  channels-available: email, inbox, diia            # Comma-separated channels to process

notification-service:
  url: ${NOTIFICATION_SERVICE_URL}                  # Notification service base URL (env var)

thirdPartySystems:
  accessToken: ${ACCESS_TOKEN}                      # Auth token for API requests (env var)
```

Template directory structure (relative to `notifications-directory-name`):

```
notifications/
├── email/
│   ├── template_1/
│   │   ├── metadata.yaml                           # Channel-specific metadata
│   │   ├── template.html                           # Email body template
│   │   └── subject.txt                             # Email subject template
│   └── template_2/
│       └── ...
├── inbox/
│   └── template_1/
│       └── ...
└── diia/
    └── template_1/
        └── ...
```

> **Never** add default values for environment-specific properties in production code.
> Use `${ENV_VAR}` without a `:default` fallback. Secrets are passed as environment variables.

## Code Style

### Language & toolchain
- Java 21, Spring Boot 4.1.x
- **Lombok is used** — prefer `@RequiredArgsConstructor` and `@Slf4j` over hand-written
  constructors and loggers (this is the opposite of the ddm library starters)
- Use `var` for local variables where the type is obvious from context

### Dependency injection
- **Constructor injection only** — never `@Autowired` field injection
- Prefer `@RequiredArgsConstructor` on `final` fields; write an explicit constructor only when
  the bean is wired by interface type (see `WebConfig`)
- Annotate beans with `@Service`/`@Component`/`@RestController`; use `@Configuration` + `@Bean`
  for infrastructure beans

### Logging
- Use Lombok `@Slf4j`, then log through `log` (lowercase)
- Do not declare loggers manually unless the class cannot use Lombok

### Imports & naming
- **Never** use fully qualified class names inline — always add an import
- Classes: `PascalCase`; methods/variables: `camelCase`; constants: `UPPER_SNAKE_CASE`; packages: `lowercase`
- Group related string constants as `private static final` fields at the top of the class

### Formatting
- Max line length: 120 characters
- Indentation: 2 spaces (no tabs)
- Follow the Google Java Style Guide

### Javadoc
- Add Javadoc (`/** */`) to public classes and public/package-private methods where behavior
  is non-trivial
- Include `@param`, `@return`, `@throws` tags where applicable; use `{@link}`/`{@code}` for references
- Use `//` only for short clarifying comments inside method bodies

### Copyright header
Every new file must carry the Apache 2.0 license header:
```java
/*
 * Copyright 2026 EPAM Systems.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
```

## Testing Conventions

- **Location**: `src/test/java/` — mirrors the main source package structure
- **Naming**: `*Test.java` for unit/web tests, `*IT.java` for integration tests; methods use
  descriptive `shouldXxx` / `testXxx` names
- **Framework**: JUnit 5 + Spring Test + Mockito
- **Context**: web-layer tests use `@SpringBootTest` + `@AutoConfigureMockMvc` with `MockMvc`,
  run under `@ActiveProfiles("test")`; `@DirtiesContext` is used where cache state must be reset
  between methods
- **Mocks**: use `@MockitoBean` to replace beans in the context (e.g. the `HttpClient`);
  plain `@Mock`/Mockito for pure unit tests
- **Assertions**: AssertJ (`assertThat(...)`) for values; `MockMvc` matchers
  (`status()`, `content()`) for web responses
- **Property overrides**: use `@TestPropertySource` / profile YAML
  (`application-test.yaml`, `application-warmup-it.yaml`) rather than editing production config
- **Lifecycle**: `@BeforeEach` for shared setup; no `@AfterEach` teardown needed

### Coverage exclusions (Sonar)
Excluded from coverage enforcement (see `sonar.coverage.exclusions` in `pom.xml`):
- Everything under `model/`
- Everything under `config/`
- Everything under `feign/`

## Git Conventions

- Commit message format: `[TICKET-ID] Short description` (imperative, under 72 chars)
- Run `mvn verify` before committing
- Never create git worktrees
