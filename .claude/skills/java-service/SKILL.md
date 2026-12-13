---
name: java-service
description: >
  Use this skill when adding a new backend module to the HR CRM modular monolith.
  Triggers: "add a new service", "create a microservice", "new module",
  "scaffold a service". The project is one Spring Boot app: a "new service" is built as a new Maven module.
---

## What this skill does
Adds a Maven module to the single HR CRM app (modular monolith, like FundDash). Never create a
second Spring Boot application, a port, or HTTP calls between modules. Background: `MODULE_STRUCTURE.md`.

## Steps, in this order

1. Create `<name>/pom.xml` with parent `com.fms:hr-crm-parent:0.0.1-SNAPSHOT` (relativePath `../pom.xml`),
   artifactId `<name>`, and a dependency on `com.fms:common`. No spring-boot-maven-plugin.
2. In the parent `pom.xml`: add `<module><name></module>` before `app`, and add the artifact to
   `dependencyManagement`. Add it as a dependency in `app/pom.xml`.
3. Code goes under `com.fms.hr_crm.<name>` (`controller/`, `service/`, `repository/`, `model/entity/`,
   `model/dto/`, `config/`, `exception/`). No `*Application` class: `app` scans `com.fms.hr_crm`.
4. Database: add `<Name>Schema` (NAME, CHANGELOG), `config/LiquibaseConfig` with a bean named
   `<name>Liquibase` calling `SchemaAwareLiquibaseFactory.create(...)`, and changelogs in
   `src/main/resources/db/changelog/<name>/` (`db.changelog-master.xml` + `changes/NNN-*.xml`).
   Entities use `@Table(schema = <Name>Schema.NAME, name = "...")` and a unique `@Entity` name.
5. Security: `config/SecurityConfig` with a `securityMatcher` for the module's URL prefix, a new
   constant in `common.security.SecurityChainOrder`, `cors(Customizer.withDefaults())`, and a disabled
   `FilterRegistrationBean` for any filter bean so it runs only in this chain.
6. Errors: `exception/GlobalExceptionHandler` with `@RestControllerAdvice(basePackages = "com.fms.hr_crm.<name>")`.
7. Config values go in `app/src/main/resources/application*.yaml`.
8. If other modules need it, add an interface in `common.api.<name>` and implement it in
   `<name>/.../api/*Adapter`. Consumers depend only on the interface.
9. Unit tests in the module; `@SpringBootTest` tests in `app/src/test/java/com/fms/hr_crm/<name>/`.
10. Run `sh ./mvnw test`.
