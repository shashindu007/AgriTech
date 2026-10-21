# AgriTech Connect - backend

Spring Boot 4.1 + Spring Modulith 2.1 modular monolith on Java 25.

| Command                         | What it does |
|---------------------------------|--------------|
| `./mvnw spring-boot:run`        | Starts the app against the local Docker Compose database (start it first, see [../infra/README.md](../infra/README.md#local-database-and-cache)) |
| `./mvnw spring-boot:test-run`   | Starts the app with throw-away PostGIS + Valkey containers instead (Docker required) |
| `./mvnw test`                   | Unit tests, Testcontainers tests (PostGIS, Valkey) and the module boundary check |
| `./mvnw verify`                 | Full build, as CI runs it |
| `docker build -t agritech-backend .` | Builds the Docker image ([Dockerfile](Dockerfile)). To run it with the database, see [../infra/README.md](../infra/README.md#run-the-whole-app-in-docker) |

## Database
- Schema changes only through Flyway files in `src/main/resources/db/migration`
  (`V<yyyyMMddHHmm>__<module>_<what>.sql`). Flyway runs them at startup as `agritech_migrator`.
- The application connects as `agritech_app`, which cannot create or change tables.
- `spring.jpa.hibernate.ddl-auto=validate`: Hibernate never changes the schema; the app refuses to
  start if an entity does not match its table. Fix it with a new migration.
- Settings: [application.properties](src/main/resources/application.properties). Passwords come from
  `infra/docker/.env` locally and from environment variables on servers.

After `./mvnw test`, module diagrams are in `target/spring-modulith-docs`.
Module rules: [../docs/architecture/module-map.md](../docs/architecture/module-map.md).

Empty folders contain a `.gitkeep` file so Git tracks them. Delete it when you add the first real file.
