# Third-party notices

The Found Desk — University Lost & Found Management System is built with the open-source software,
fonts, images, container images, and tools listed below. Version ranges are declared in
`frontend/package.json` and `backend/pom.xml`; dependencies also bring their own transitive
packages, each under its upstream licence. This file is an informational summary, not a replacement
for the upstream licence texts. **For exact terms and copyright notices, see the upstream licence
and NOTICE files shipped with each component** (repository links and package registries). No
third-party code is claimed as original work of the project team.

## Frontend (JavaScript / TypeScript)

| Component | Role | Licence (see upstream) |
|---|---|---|
| [Vue 3](https://github.com/vuejs/core) | SPA framework | MIT — https://github.com/vuejs/core/blob/main/LICENSE |
| [Vue Router](https://github.com/vuejs/router) | Client-side routing | MIT — https://github.com/vuejs/router/blob/main/LICENSE |
| [Pinia](https://github.com/vuejs/pinia) | State management | MIT — https://github.com/vuejs/pinia/blob/main/LICENSE |
| [Axios](https://github.com/axios/axios) | HTTP client with XSRF cookie/header support | MIT — https://github.com/axios/axios/blob/main/LICENSE |
| [Chart.js](https://github.com/chartjs/Chart.js) | Analytics charts | MIT — https://github.com/chartjs/Chart.js/blob/master/LICENSE.md |
| [@stomp/stompjs](https://github.com/stomp-js/stompjs) | STOMP client for live notifications | Apache-2.0 — https://github.com/stomp-js/stompjs/blob/develop/LICENSE |
| [@lucide/vue](https://github.com/lucide-icons/lucide) / Lucide icons | Icon set | ISC — https://github.com/lucide-icons/lucide/blob/main/LICENSE (icons derived from Feather are MIT) |
| [Vite](https://github.com/vitejs/vite) | Dev server and production bundler | MIT — https://github.com/vitejs/vite/blob/main/LICENSE |
| [TypeScript](https://github.com/microsoft/TypeScript) | Typed JavaScript language | Apache-2.0 — https://github.com/microsoft/TypeScript/blob/main/LICENSE.txt |
| [vue-tsc](https://github.com/vuejs/language-tools) | Vue TypeScript type checker | MIT — https://github.com/vuejs/language-tools/blob/master/LICENSE |
| [Vitest](https://github.com/vitest-dev/vitest) (dev/test) | Frontend unit/component test runner | MIT — https://github.com/vitest-dev/vitest/blob/main/LICENSE |
| [@vue/test-utils](https://github.com/vuejs/test-utils) (dev/test) | Vue component testing utilities | MIT — https://github.com/vuejs/test-utils/blob/main/LICENSE |
| [jsdom](https://github.com/jsdom/jsdom) (dev/test) | Browser environment for tests | MIT — https://github.com/jsdom/jsdom/blob/main/LICENSE.txt |
| [@vitejs/plugin-vue](https://github.com/vitejs/vite-plugin-vue) (dev) | Vue plugin for Vite | MIT |

## Backend (Java / Spring)

| Component | Role | Licence (see upstream) |
|---|---|---|
| [Spring Boot 4.2](https://spring.io/projects/spring-boot) | Application framework, auto-configuration, starters | Apache-2.0 - https://github.com/spring-projects/spring-boot/blob/main/LICENSE.txt |
| [springdoc-openapi 3.3.0](https://springdoc.org/) (`springdoc-openapi-starter-webmvc-ui`) | Generated OpenAPI 3.1 document (`/v3/api-docs`) and Swagger UI (`/swagger-ui/index.html`) | Apache-2.0 - https://github.com/springdoc/springdoc-openapi/blob/main/LICENSE |
| [Swagger UI](https://swagger.io/tools/swagger-ui/) (bundled by springdoc via swagger-core / swagger-ui webjar) | Interactive API documentation page | Apache-2.0 - https://github.com/swagger-api/swagger-ui/blob/master/LICENSE |
| [Spring Security](https://spring.io/projects/spring-security) | Authentication, authorization, CSRF, OAuth2 resource server/JWT | Apache-2.0 |
| [Spring Web MVC](https://spring.io/projects/spring-framework) | REST controllers and static resource serving | Apache-2.0 |
| [Spring WebSocket](https://spring.io/projects/spring-websocket) / STOMP | Live notification endpoint `/api/v1/ws` | Apache-2.0 |
| [Spring JDBC](https://docs.spring.io/spring-framework/reference/data-access/jdbc.html) (`JdbcTemplate`, part of Spring Framework) | Data access (no JPA/MyBatis) | Apache-2.0 |
| [Spring Validation](https://spring.io/projects/spring-framework) (Jakarta Bean Validation / Hibernate Validator) | Request validation | Apache-2.0 (Hibernate Validator: Apache-2.0) |
| [Flyway](https://flywaydb.org/) (`flyway-mysql`) | Database migrations V1–V12 | Apache-2.0 for Flyway Community; see upstream editions/licensing (https://github.com/flyway/flyway/blob/main/LICENSE) |
| [MySQL Connector/J](https://github.com/mysql/mysql-connector-j) | JDBC driver for MySQL | GPL-2.0 with the Universal FOSS Exception — see upstream `LICENSE` |
| [TwelveMonkeys ImageIO WebP](https://github.com/haraldk/TwelveMonkeys) (`imageio-webp` 3.12.0) | Pure-Java WebP decoding for photo comparison | BSD-3-Clause — https://github.com/haraldk/TwelveMonkeys/blob/master/LICENSE.txt |
| [HikariCP](https://github.com/brettwooldridge/HikariCP) | JDBC connection pool (via Spring Boot) | Apache-2.0 |
| [Nimbus JOSE + JWT](https://connect2id.com/products/nimbus-jose-jwt) (via Spring Security) | JWT signing/validation | Apache-2.0 |
| [Jackson](https://github.com/FasterXML/jackson) (via Spring Boot) | JSON serialization | Apache-2.0 |
| [SLF4J](https://www.slf4j.org/) / Logback (via Spring Boot) | Logging | MIT (SLF4J) / EPL-1.0 or LGPL-2.1 (Logback) |
| [JUnit](https://junit.org/) (test) | Test framework | Eclipse Public License 2.0 — https://github.com/junit-team/junit-framework/blob/main/LICENSE.md |
| [Mockito](https://site.mockito.org/) (test) | Test mocking | MIT — https://github.com/mockito/mockito/blob/main/LICENSE |
| [AssertJ](https://assertj.github.io/doc/) / Spring Boot Test (test) | Test assertions and support | Apache-2.0 |

## Database and container images

| Component | Role | Licence (see upstream) |
|---|---|---|
| [MySQL 8.4](https://www.mysql.com/) (`mysql:8.4`) | Relational database (InnoDB, utf8mb4) | GPL-2.0 with the Universal FOSS Exception — see https://www.mysql.com/about/legal/licensing/foss-exception/ |
| [`node:24-alpine`](https://hub.docker.com/_/node) | SPA build stage | Node.js is MIT; image also contains Alpine Linux and other packages under their own licences |
| [`maven:3.9.12-eclipse-temurin-21`](https://hub.docker.com/_/maven) | Backend build stage | Apache Maven: Apache-2.0; Eclipse Temurin (OpenJDK): GPL-2.0 with Classpath Exception |
| [`eclipse-temurin:21-jre`](https://hub.docker.com/_/eclipse-temurin) | Runtime JRE | GPL-2.0 with Classpath Exception — see https://adoptium.net/ |
| [`caddy:2.10-alpine`](https://hub.docker.com/_/caddy) | Automatic HTTPS reverse proxy (optional `https` profile) | Apache-2.0 — https://github.com/caddyserver/caddy/blob/master/LICENSE |
| [`flyway/flyway:11`](https://hub.docker.com/_/flyway) | Migration container (local development profile) | Apache-2.0 for Flyway Community; see upstream |

## Fonts and photographs

- **Typefaces:** Bricolage Grotesque, DM Sans, and Instrument Serif are distributed under the SIL
  Open Font License (OFL) via Google Fonts and are bundled locally in
  `frontend/src/assets/fonts/`. See the OFL text at https://openfontlicense.org/ and the individual
  font metadata.
- **Photographs and fallback item illustrations:** the locally stored documentary photography and
  category/item photos in `frontend/src/assets/photos/` come from Unsplash and Pexels contributors
  under the [Unsplash License](https://unsplash.com/license) and
  [Pexels License](https://www.pexels.com/license/). They are used as editorial/illustrative imagery
  only, not as evidence of real item reports or official university procedures. Per-file
  photographers, source URLs, and licence notes are listed in
  [`PHOTO_CREDITS.md`](PHOTO_CREDITS.md). No AI-generated imagery is used.

## Tools used for development and verification (not redistributed)

Node.js (MIT), npm (Artistic License 2.0), Maven 3.9.12 (Apache-2.0), Java 21 / Eclipse Temurin
(GPL-2.0 with Classpath Exception), Python 3 (Python Software Foundation License), Docker
Engine/Compose (Apache-2.0), Git (GPL-2.0), and OpenCode (see its upstream licence). These tools
are used to build, test, and document the project and are not bundled into the application image
except as noted above.

## AI assistance disclosure

AI coding assistance (OpenCode) was used during final debugging, testing, documentation, and
deployment preparation on 21 December 2026. Every AI-assisted change was reviewed by the team and
verified with executed tests (backend, database checks, frontend tests/type-check/build, E2E, and
local production-bundle smoke checks) before being included. AI tools are not runtime dependencies
of the deployed application.

## Reporting attribution issues

If you believe a component, font, photograph, or licence notice is missing or inaccurate, please
open an issue in the repository so the attribution can be corrected. Do not remove upstream licence
files from third-party packages or images.
